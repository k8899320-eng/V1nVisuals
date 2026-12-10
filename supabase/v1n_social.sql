alter table public.v1n_profiles add column if not exists last_seen timestamptz;

create table if not exists public.v1n_friends (
  a text not null,
  b text not null,
  requester text not null,
  status text not null default 'pending' check (status in ('pending','accepted')),
  created_at timestamptz not null default now(),
  primary key (a, b),
  check (a < b)
);
create index if not exists v1n_friends_b on public.v1n_friends (b);

create table if not exists public.v1n_blocks (
  blocker text not null,
  blocked text not null,
  created_at timestamptz not null default now(),
  primary key (blocker, blocked)
);

create table if not exists public.v1n_messages (
  id bigint generated always as identity primary key,
  sender text not null,
  receiver text not null,
  body text not null check (char_length(body) between 1 and 300),
  created_at timestamptz not null default now()
);
create index if not exists v1n_messages_receiver on public.v1n_messages (receiver, id);
create index if not exists v1n_messages_sender on public.v1n_messages (sender, id);
create index if not exists v1n_messages_created on public.v1n_messages (created_at);

create table if not exists public.v1n_calls (
  id uuid primary key default gen_random_uuid(),
  caller text not null,
  callee text not null,
  state text not null check (state in ('ringing','active','ended')),
  channel text not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists v1n_calls_caller on public.v1n_calls (caller, state);
create index if not exists v1n_calls_callee on public.v1n_calls (callee, state);

alter table public.v1n_friends enable row level security;
alter table public.v1n_blocks enable row level security;
alter table public.v1n_messages enable row level security;
alter table public.v1n_calls enable row level security;
revoke all on public.v1n_friends, public.v1n_blocks, public.v1n_messages, public.v1n_calls from anon, authenticated;

create or replace function public.v1n_auth(p_username text, p_token text)
returns text language plpgsql security definer set search_path = public, extensions as $$
declare
  v_user text := lower(coalesce(p_username, ''));
  v_hash text;
  v_existing text;
begin
  if p_token is null or length(p_token) < 32 then raise exception 'bad_token'; end if;
  if v_user !~ '^[a-z0-9_]{1,16}$' then raise exception 'bad_username'; end if;
  v_hash := encode(extensions.digest(p_token, 'sha256'), 'hex');
  select token_hash into v_existing from public.v1n_profiles where username = v_user;
  if not found then
    insert into public.v1n_profiles (username, slim, cape, token_hash, updated_at, last_seen)
    values (v_user, false, '', v_hash, now(), now())
    on conflict (username) do nothing;
    select token_hash into v_existing from public.v1n_profiles where username = v_user;
  end if;
  if v_existing <> v_hash then raise exception 'nick_taken'; end if;
  return v_user;
end $$;

create or replace function public.v1n_are_friends(x text, y text)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.v1n_friends
                 where a = least(x, y) and b = greatest(x, y) and status = 'accepted');
$$;

create or replace function public.v1n_social_poll(p_username text, p_token text, p_since bigint)
returns jsonb language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
  v_friends jsonb; v_in jsonb; v_out jsonb; v_msgs jsonb; v_calls jsonb; v_blocked jsonb;
begin
  update public.v1n_profiles set last_seen = now() where username = me;

  update public.v1n_calls set state = 'ended', updated_at = now()
    where state = 'ringing' and created_at < now() - interval '40 seconds' and (caller = me or callee = me);
  update public.v1n_calls set state = 'ended', updated_at = now()
    where state = 'active' and updated_at < now() - interval '30 seconds' and (caller = me or callee = me);
  if random() < 0.02 then
    delete from public.v1n_messages where created_at < now() - interval '30 days';
    delete from public.v1n_calls where state = 'ended' and updated_at < now() - interval '1 day';
  end if;

  select coalesce(jsonb_agg(jsonb_build_object(
           'name', o, 'online', coalesce(p.last_seen > now() - interval '90 seconds', false)) order by o), '[]')
    into v_friends
    from (select case when a = me then b else a end as o from public.v1n_friends
          where (a = me or b = me) and status = 'accepted') f
    left join public.v1n_profiles p on p.username = f.o;

  select coalesce(jsonb_agg(requester order by created_at), '[]') into v_in
    from public.v1n_friends where (a = me or b = me) and status = 'pending' and requester <> me;
  select coalesce(jsonb_agg(case when a = me then b else a end order by created_at), '[]') into v_out
    from public.v1n_friends where (a = me or b = me) and status = 'pending' and requester = me;
  select coalesce(jsonb_agg(blocked order by blocked), '[]') into v_blocked
    from public.v1n_blocks where blocker = me;

  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'from', sender, 'to', receiver, 'body', body,
           'at', extract(epoch from created_at)::bigint) order by id), '[]')
    into v_msgs
    from (select * from public.v1n_messages
          where (sender = me or receiver = me) and id > coalesce(p_since, 0)
            and created_at > now() - interval '30 days'
          order by id desc limit 300) m;

  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'caller', caller, 'callee', callee,
           'state', state, 'channel', channel)), '[]')
    into v_calls
    from public.v1n_calls where (caller = me or callee = me) and state in ('ringing', 'active');

  return jsonb_build_object('me', me, 'friends', v_friends, 'incoming', v_in, 'outgoing', v_out,
                            'blocked', v_blocked, 'messages', v_msgs, 'calls', v_calls);
end $$;

create or replace function public.v1n_friend_request(p_username text, p_token text, p_target text)
returns text language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
  t text := lower(coalesce(p_target, ''));
  v_row public.v1n_friends%rowtype;
  v_count int;
begin
  if t = me then return 'self'; end if;
  if not exists (select 1 from public.v1n_profiles where username = t) then return 'not_found'; end if;
  if exists (select 1 from public.v1n_blocks where (blocker = t and blocked = me) or (blocker = me and blocked = t)) then
    return 'blocked';
  end if;
  select * into v_row from public.v1n_friends where a = least(me, t) and b = greatest(me, t);
  if found then
    if v_row.status = 'accepted' then return 'already'; end if;
    if v_row.requester = t then
      update public.v1n_friends set status = 'accepted' where a = v_row.a and b = v_row.b;
      return 'accepted';
    end if;
    return 'pending';
  end if;
  select count(*) into v_count from public.v1n_friends
    where requester = me and status = 'pending' and created_at > now() - interval '1 day';
  if v_count >= 20 then return 'limit'; end if;
  insert into public.v1n_friends (a, b, requester) values (least(me, t), greatest(me, t), me);
  return 'sent';
end $$;

create or replace function public.v1n_friend_respond(p_username text, p_token text, p_other text, p_accept boolean)
returns text language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
  o text := lower(coalesce(p_other, ''));
begin
  if p_accept then
    update public.v1n_friends set status = 'accepted'
      where a = least(me, o) and b = greatest(me, o) and status = 'pending' and requester = o;
    return case when found then 'accepted' else 'none' end;
  end if;
  delete from public.v1n_friends where a = least(me, o) and b = greatest(me, o);
  return 'removed';
end $$;

create or replace function public.v1n_block(p_username text, p_token text, p_other text, p_block boolean)
returns text language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
  o text := lower(coalesce(p_other, ''));
begin
  if not p_block then
    delete from public.v1n_blocks where blocker = me and blocked = o;
    return 'unblocked';
  end if;
  if o = me or o !~ '^[a-z0-9_]{1,16}$' then return 'bad'; end if;
  insert into public.v1n_blocks (blocker, blocked) values (me, o) on conflict do nothing;
  delete from public.v1n_friends where a = least(me, o) and b = greatest(me, o);
  update public.v1n_calls set state = 'ended', updated_at = now()
    where state <> 'ended' and ((caller = me and callee = o) or (caller = o and callee = me));
  return 'blocked';
end $$;

create or replace function public.v1n_send(p_username text, p_token text, p_to text, p_body text)
returns bigint language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
  t text := lower(coalesce(p_to, ''));
  v_body text := btrim(coalesce(p_body, ''));
  v_count int;
  v_id bigint;
begin
  if not public.v1n_are_friends(me, t) then raise exception 'not_friends'; end if;
  if char_length(v_body) = 0 then raise exception 'empty'; end if;
  v_body := left(v_body, 300);
  select count(*) into v_count from public.v1n_messages where sender = me and created_at > now() - interval '1 minute';
  if v_count >= 30 then raise exception 'too_fast'; end if;
  insert into public.v1n_messages (sender, receiver, body) values (me, t, v_body) returning id into v_id;
  return v_id;
end $$;

create or replace function public.v1n_call(p_username text, p_token text, p_to text)
returns jsonb language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
  t text := lower(coalesce(p_to, ''));
  v_id uuid;
  v_channel text := encode(extensions.gen_random_bytes(16), 'hex');
begin
  if not public.v1n_are_friends(me, t) then raise exception 'not_friends'; end if;
  update public.v1n_calls set state = 'ended', updated_at = now()
    where state = 'ringing' and created_at < now() - interval '40 seconds';
  update public.v1n_calls set state = 'ended', updated_at = now()
    where state = 'active' and updated_at < now() - interval '30 seconds';
  if exists (select 1 from public.v1n_calls where state in ('ringing','active')
             and (caller in (me, t) or callee in (me, t))) then
    raise exception 'busy';
  end if;
  insert into public.v1n_calls (caller, callee, state, channel) values (me, t, 'ringing', v_channel) returning id into v_id;
  return jsonb_build_object('id', v_id, 'caller', me, 'callee', t, 'state', 'ringing', 'channel', v_channel);
end $$;

create or replace function public.v1n_call_update(p_username text, p_token text, p_call uuid, p_action text)
returns text language plpgsql security definer set search_path = public, extensions as $$
declare
  me text := public.v1n_auth(p_username, p_token);
begin
  if p_action = 'accept' then
    update public.v1n_calls set state = 'active', updated_at = now()
      where id = p_call and callee = me and state = 'ringing';
    return case when found then 'active' else 'gone' end;
  elsif p_action = 'alive' then
    update public.v1n_calls set updated_at = now()
      where id = p_call and (caller = me or callee = me) and state = 'active';
    return case when found then 'active' else 'gone' end;
  else
    update public.v1n_calls set state = 'ended', updated_at = now()
      where id = p_call and (caller = me or callee = me) and state <> 'ended';
    return 'ended';
  end if;
end $$;

revoke all on function public.v1n_auth(text, text) from public, anon, authenticated;
revoke all on function public.v1n_are_friends(text, text) from public, anon, authenticated;
revoke all on function public.v1n_social_poll(text, text, bigint) from public;
revoke all on function public.v1n_friend_request(text, text, text) from public;
revoke all on function public.v1n_friend_respond(text, text, text, boolean) from public;
revoke all on function public.v1n_block(text, text, text, boolean) from public;
revoke all on function public.v1n_send(text, text, text, text) from public;
revoke all on function public.v1n_call(text, text, text) from public;
revoke all on function public.v1n_call_update(text, text, uuid, text) from public;
grant execute on function public.v1n_social_poll(text, text, bigint) to anon, authenticated;
grant execute on function public.v1n_friend_request(text, text, text) to anon, authenticated;
grant execute on function public.v1n_friend_respond(text, text, text, boolean) to anon, authenticated;
grant execute on function public.v1n_block(text, text, text, boolean) to anon, authenticated;
grant execute on function public.v1n_send(text, text, text, text) to anon, authenticated;
grant execute on function public.v1n_call(text, text, text) to anon, authenticated;
grant execute on function public.v1n_call_update(text, text, uuid, text) to anon, authenticated;
