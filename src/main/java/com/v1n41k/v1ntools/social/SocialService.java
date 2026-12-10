package com.v1n41k.v1ntools.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.skin.SkinService;
import com.v1n41k.v1ntools.waypoint.WaypointStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Друзья, сообщения и звонки между игроками V1nVisuals.
 * Всё идёт через наш сервер (Supabase) — работает без VPN. Писать и звонить можно только друзьям.
 * Ник защищён тем же секретным ключом, что и скины (config/v1nvisuals/token.txt).
 *
 * Всё состояние меняется только в главном потоке игры.
 */
public final class SocialService {
	public record Friend(String name, boolean online, String status, boolean dnd, String activity,
						 boolean typing, boolean shares, String skinPath) {}

	/** kind: text, wp, item, image, invite, where. */
	public record Message(long id, String from, String to, String body, String kind, long replyTo, long at) {}

	public record Call(String id, String caller, String callee, String state, String channel) {}

	public record SharedWp(long id, String with, String name, int x, int y, int z, String dim, String by) {}

	public record FriendPos(String name, String dim, double x, double y, double z) {}

	public static final String[] REACTIONS = {"heart", "like", "laugh", "fire", "wow", "sad"};
	public static final String[] REACTION_ICONS = {"❤", "★", "☺", "⚡", "‼", "☹"};

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final SoundEvent MSG_SOUND = SoundEvent.of(Identifier.ofVanilla("entity.experience_orb.pickup"));
	private static final SoundEvent RING_SOUND = SoundEvent.of(Identifier.ofVanilla("block.note_block.bell"));

	private static String me;
	private static String error;
	private static boolean loaded;
	private static List<Friend> friends = List.of();
	private static List<String> incoming = List.of(), outgoing = List.of(), blocked = List.of();
	private static final Map<String, List<Message>> chats = new HashMap<>();
	private static final Map<Long, Message> byId = new HashMap<>();
	private static final Map<String, Integer> unread = new HashMap<>();
	private static final Map<String, Long> readUpto = new HashMap<>();
	private static Map<Long, Map<String, String>> reactions = new HashMap<>();
	private static List<SharedWp> shared = List.of();
	private static long lastId;
	private static String lastChatWith;

	private static String myStatus = "";
	private static boolean myDnd, myShare;

	private static final List<Call> calls = new ArrayList<>();
	private static String activeChannel;
	private static CallSession session;
	private static Call ringing;
	private static Call outgoingCall;
	private static boolean wasCalling;
	private static String callNote;
	private static long callNoteUntil;
	private static long lastAlive;

	private static boolean polling;
	private static long lastPoll;
	private static boolean fastPoll;
	private static int ringTick;

	/** Чат с кем сейчас открыт на экране (сообщения от него не считаются непрочитанными). */
	public static String openChat;
	public static boolean screenOpen;

	private static String toast;
	private static long toastUntil;

	private static List<FriendPos> friendPositions = List.of();
	private static long lastPosSync;
	private static boolean posSyncing, posPublished;
	private static final List<String[]> pendingWaypoints = new ArrayList<>();
	private static long lastTypingSent;
	private static final Map<String, Long> lastMarkRead = new HashMap<>();

	private SocialService() {}

	// ======================================================================== геттеры

	public static boolean enabled() { return Config.INSTANCE.social.enabled && SkinService.configured(); }
	public static String me() { return me != null ? me : SkinService.username().toLowerCase(Locale.ROOT); }
	public static String error() { return error; }
	public static boolean loaded() { return loaded; }
	public static List<Friend> friends() { return friends; }
	public static List<String> incoming() { return incoming; }
	public static List<String> outgoing() { return outgoing; }
	public static List<String> blocked() { return blocked; }
	public static List<Message> chat(String who) { return chats.getOrDefault(who, List.of()); }
	public static Message message(long id) { return byId.get(id); }
	public static int unread(String who) { return unread.getOrDefault(who, 0); }
	public static int totalUnread() { int s = 0; for (int v : unread.values()) s += v; return s; }
	public static long readUpto(String who) { return readUpto.getOrDefault(who, 0L); }
	public static Map<String, String> reactionsOf(long id) { return reactions.getOrDefault(id, Map.of()); }
	public static List<SharedWp> shared() { return shared; }
	public static String myStatus() { return myStatus; }
	public static boolean myDnd() { return myDnd; }
	public static boolean myShare() { return myShare; }
	public static String lastChatWith() { return lastChatWith; }
	public static CallSession session() { return session; }
	public static String callNote() { return System.currentTimeMillis() < callNoteUntil ? callNote : null; }
	public static String toast() { return System.currentTimeMillis() < toastUntil ? toast : null; }
	public static List<FriendPos> friendPositions() { return friendPositions; }

	public static Friend friend(String name) {
		for (Friend f : friends) if (f.name().equals(name)) return f;
		return null;
	}

	public static boolean isOnline(String who) { Friend f = friend(who); return f != null && f.online(); }

	public static boolean ringingForMe() { return ringing != null; }
	public static String ringingFrom() { return ringing != null ? ringing.caller() : null; }
	public static boolean inCall() { return activeChannel != null; }
	public static boolean calling() { return outgoingCall != null && activeChannel == null; }
	public static String callingWho() { return outgoingCall != null ? outgoingCall.callee() : null; }

	/** Все, с кем ты сейчас в звонке. */
	public static List<String> callPeers() {
		Set<String> s = new LinkedHashSet<>();
		if (activeChannel != null) {
			for (Call c : calls) {
				if (!"active".equals(c.state()) || !activeChannel.equals(c.channel())) continue;
				s.add(c.caller().equals(me()) ? c.callee() : c.caller());
			}
			if (session != null) s.addAll(session.heardPeers());
		}
		s.remove(me());
		return new ArrayList<>(s);
	}

	public static String callPeer() {
		if (ringing != null) return ringing.caller();
		List<String> p = callPeers();
		if (!p.isEmpty()) return p.get(0);
		return outgoingCall != null ? outgoingCall.callee() : null;
	}

	private static void showToast(String t) {
		if (myDnd) return;
		toast = t;
		toastUntil = System.currentTimeMillis() + 4500;
	}

	private static void note(String t) {
		callNote = t;
		callNoteUntil = System.currentTimeMillis() + 4000;
	}

	private static void play(SoundEvent s, float pitch) {
		if (!Config.INSTANCE.social.sounds || myDnd) return;
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(s, pitch, 0.6f));
	}

	// ======================================================================== опрос

	public static void tick(MinecraftClient mc) {
		if (!enabled()) {
			if (session != null) hangup();
			return;
		}
		long now = System.currentTimeMillis();
		boolean busy = screenOpen || ringing != null || outgoingCall != null || activeChannel != null || fastPoll;
		long interval = busy ? 2000 : 8000;
		if (error != null && error.startsWith("Ник")) interval = 60_000;
		if (!polling && now - lastPoll > interval) poll(mc);

		if (ringing != null && ++ringTick % 30 == 1) play(RING_SOUND, 1.0f);
		if (activeChannel != null && now - lastAlive > 10_000) {
			lastAlive = now;
			String ch = activeChannel;
			rpc("v1n_call_alive", args(p -> p.addProperty("p_channel", ch)));
		}

		if (mc.world != null && !pendingWaypoints.isEmpty()) {
			for (String[] w : pendingWaypoints) addReceivedWaypoint(mc, w[0], w[1], w[2], w[3], w[4], w[5]);
			pendingWaypoints.clear();
		}

		if (!posSyncing && now - lastPosSync > 2000) syncPositions(mc);
	}

	public static void pollNow() { lastPoll = 0; }

	/** Чем занят: «В меню», «Одиночная игра · Незер», «Сервер mc.example.com». */
	private static String activity(MinecraftClient mc) {
		if (mc.world == null) return "В меню";
		String dim = WaypointStore.dim(mc);
		String d = dim.endsWith("the_nether") ? " · Незер" : dim.endsWith("the_end") ? " · Энд" : "";
		if (mc.getServer() != null) return (mc.getServer().isRemote() ? "Игра по сети" : "Одиночная игра") + d;
		var info = mc.getCurrentServerEntry();
		if (info != null) {
			String key = sharedWorldKey(mc);
			return (key != null && key.startsWith("lan:") ? "Игра по сети" : "Сервер " + info.address) + d;
		}
		return "В игре" + d;
	}

	private static void poll(MinecraftClient mc) {
		polling = true;
		lastPoll = System.currentTimeMillis();
		long since = lastId;
		String act = activity(mc);
		rpc("v1n_social_poll2", args(p -> { p.addProperty("p_since", since); p.addProperty("p_activity", act); }))
				.whenComplete((body, ex) -> mc.execute(() -> {
					polling = false;
					if (ex != null) {
						error = errorText(ex);
						return;
					}
					try {
						apply(mc, JsonParser.parseString(body).getAsJsonObject(), since == 0);
						error = null;
					} catch (Exception e) {
						V1nToolsClient.LOGGER.warn("V1nVisuals: ответ сервера друзей", e);
					}
				}));
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	private static void apply(MinecraftClient mc, JsonObject o, boolean first) {
		me = o.get("me").getAsString();
		loaded = true;

		if (o.has("profile") && o.get("profile").isJsonObject()) {
			JsonObject pr = o.getAsJsonObject("profile");
			myStatus = str(pr, "status");
			myDnd = pr.has("dnd") && pr.get("dnd").getAsBoolean();
			myShare = pr.has("share") && pr.get("share").getAsBoolean();
		}

		List<Friend> fr = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("friends")) {
			JsonObject f = e.getAsJsonObject();
			fr.add(new Friend(f.get("name").getAsString(), f.get("online").getAsBoolean(), str(f, "status"),
					f.has("dnd") && f.get("dnd").getAsBoolean(), str(f, "activity"),
					f.has("typing") && f.get("typing").getAsBoolean(), f.has("shares") && f.get("shares").getAsBoolean(),
					f.has("skin") && !f.get("skin").isJsonNull() ? f.get("skin").getAsString() : null));
		}
		List<String> oldIncoming = incoming;
		friends = fr;
		incoming = strings(o.getAsJsonArray("incoming"));
		outgoing = strings(o.getAsJsonArray("outgoing"));
		blocked = strings(o.getAsJsonArray("blocked"));
		if (!first) {
			for (String n : incoming) {
				if (!oldIncoming.contains(n) && Config.INSTANCE.social.notify) {
					showToast("+ " + n + " хочет добавить тебя в друзья");
					play(MSG_SOUND, 1.3f);
				}
			}
		}

		for (JsonElement e : o.getAsJsonArray("messages")) {
			JsonObject m = e.getAsJsonObject();
			Message msg = new Message(m.get("id").getAsLong(), m.get("from").getAsString(), m.get("to").getAsString(),
					m.get("body").getAsString(), m.has("kind") ? m.get("kind").getAsString() : "text",
					m.has("reply") && !m.get("reply").isJsonNull() ? m.get("reply").getAsLong() : 0, m.get("at").getAsLong());
			if (msg.id() <= lastId) continue;
			lastId = msg.id();
			String other = msg.from().equals(me) ? msg.to() : msg.from();
			chats.computeIfAbsent(other, k -> new ArrayList<>()).add(msg);
			byId.put(msg.id(), msg);
			lastChatWith = other;
			if (msg.from().equals(me) || first) continue;

			boolean visible = screenOpen && other.equals(openChat);
			if (!visible) unread.merge(other, 1, Integer::sum);
			onIncoming(mc, other, msg);
		}
		for (List<Message> l : chats.values()) {
			while (l.size() > 300) byId.remove(l.remove(0).id());
		}

		readUpto.clear();
		for (JsonElement e : o.getAsJsonArray("reads")) {
			JsonObject r = e.getAsJsonObject();
			readUpto.put(r.get("name").getAsString(), r.get("upto").getAsLong());
		}
		Map<Long, Map<String, String>> rx = new HashMap<>();
		for (JsonElement e : o.getAsJsonArray("reactions")) {
			JsonObject r = e.getAsJsonObject();
			rx.computeIfAbsent(r.get("id").getAsLong(), k -> new HashMap<>()).put(r.get("user").getAsString(), r.get("emoji").getAsString());
		}
		reactions = rx;
		List<SharedWp> sw = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("shared")) {
			JsonObject w = e.getAsJsonObject();
			sw.add(new SharedWp(w.get("id").getAsLong(), w.get("with").getAsString(), w.get("name").getAsString(),
					w.get("x").getAsInt(), w.get("y").getAsInt(), w.get("z").getAsInt(), w.get("dim").getAsString(), w.get("by").getAsString()));
		}
		shared = sw;

		calls.clear();
		for (JsonElement e : o.getAsJsonArray("calls")) {
			JsonObject c = e.getAsJsonObject();
			calls.add(new Call(c.get("id").getAsString(), c.get("caller").getAsString(), c.get("callee").getAsString(),
					c.get("state").getAsString(), c.get("channel").getAsString()));
		}
		updateCalls();
		fastPoll = false;

		if (screenOpen && openChat != null) markReadOnServer(openChat);
	}

	private static void onIncoming(MinecraftClient mc, String from, Message msg) {
		switch (msg.kind()) {
			case "wp" -> {
				String[] w = msg.body().split("\\|", -1);
				if (w.length >= 5) {
					pendingWaypoints.add(new String[]{from, w[0], w[1], w[2], w[3], w[4]});
					showToast("◆ " + from + " прислал метку «" + w[0] + "»");
					play(MSG_SOUND, 1.2f);
				}
			}
			case "where" -> {
				if (myShare && mc.player != null) {
					sendMyPosition(from, "Я здесь");
					showToast("◆ " + from + " спросил, где ты — координаты отправлены");
				} else {
					showToast("◆ " + from + " спрашивает, где ты (Z → Друзья)");
					play(MSG_SOUND, 1.4f);
				}
			}
			case "invite" -> {
				showToast("» " + from + " зовёт тебя в мир (Z → Друзья)");
				play(MSG_SOUND, 1.0f);
			}
			default -> {
				if (Config.INSTANCE.social.notify) {
					showToast("✉ " + from + ": " + preview(msg));
					play(MSG_SOUND, 1.6f);
				}
			}
		}
	}

	/** Короткий текст сообщения для уведомлений и цитат. */
	public static String preview(Message m) {
		return switch (m.kind()) {
			case "wp" -> "◆ метка";
			case "item" -> "▣ предмет";
			case "image" -> "▨ скриншот";
			case "invite" -> "» приглашение в мир";
			case "where" -> "? где ты?";
			default -> m.body();
		};
	}

	private static void addReceivedWaypoint(MinecraftClient mc, String from, String name, String x, String y, String z, String dim) {
		try {
			var added = WaypointStore.add(mc, name + " (от " + from + ")", Integer.parseInt(x), Integer.parseInt(y), Integer.parseInt(z));
			added.dim = dim;
			WaypointStore.save();
			if (mc.player != null) mc.inGameHud.getChatHud().addMessage(Text.literal(
					"◆ " + from + " прислал метку «" + name + "»: " + x + " " + y + " " + z + " — добавлена в метки").formatted(Formatting.AQUA));
		} catch (NumberFormatException ignored) {
		}
	}

	private static List<String> strings(JsonArray a) {
		List<String> l = new ArrayList<>();
		for (JsonElement e : a) l.add(e.getAsString());
		return l;
	}

	// ======================================================================== звонки

	private static void updateCalls() {
		String my = me();
		Call newRinging = null, newOutgoing = null;
		String channel = null;
		for (Call c : calls) {
			if ("active".equals(c.state())) channel = c.channel();
			else if ("ringing".equals(c.state())) {
				if (c.callee().equals(my)) newRinging = c;
				else newOutgoing = c;
			}
		}
		if (newRinging != null && (ringing == null || !ringing.id().equals(newRinging.id()))) {
			ringTick = 0;
			if (Config.INSTANCE.social.notify) showToast("☎ Звонит " + newRinging.caller());
		}
		ringing = channel == null ? newRinging : null;
		outgoingCall = newOutgoing;

		if (channel == null && activeChannel != null) {
			endLocal("Звонок завершён");
		} else if (channel != null && !channel.equals(activeChannel)) {
			if (session != null) session.stop();
			activeChannel = channel;
			session = new CallSession(channel, my);
			session.start();
			lastAlive = System.currentTimeMillis();
		}
		if (channel == null && outgoingCall == null && ringing == null && wasCalling) note("Звонок не состоялся");
		wasCalling = outgoingCall != null && channel == null;
	}

	private static void endLocal(String text) {
		if (session != null) {
			session.stop();
			session = null;
		}
		activeChannel = null;
		if (text != null) note(text);
	}

	/** Позвонить другу. Если уже идёт звонок — позвать его в этот же звонок (до 4 человек). */
	public static void startCall(String to) {
		MinecraftClient mc = MinecraftClient.getInstance();
		String ch = activeChannel;
		rpc("v1n_call2", args(p -> {
			p.addProperty("p_to", to);
			if (ch != null) p.addProperty("p_channel", ch); else p.add("p_channel", JsonNull.INSTANCE);
		})).whenComplete((body, ex) -> mc.execute(() -> {
			if (ex != null) {
				note(errorText(ex));
				return;
			}
			note(ch != null ? "Зову " + to + " в звонок…" : "Вызываю " + to + "…");
			fastPoll = true;
			pollNow();
		}));
	}

	public static void acceptCall() {
		if (ringing == null) return;
		String id = ringing.id();
		action("v1n_call_update", args(p -> { p.addProperty("p_call", id); p.addProperty("p_action", "accept"); }), r -> {}, SocialService::note);
	}

	public static void hangup() {
		if (ringing != null && activeChannel == null) {
			String id = ringing.id();
			ringing = null;
			note("Звонок отклонён");
			rpc("v1n_call_update", args(p -> { p.addProperty("p_call", id); p.addProperty("p_action", "end"); }));
			return;
		}
		if (outgoingCall != null && activeChannel == null) {
			String id = outgoingCall.id();
			outgoingCall = null;
			wasCalling = false;
			note("Звонок отменён");
			rpc("v1n_call_update", args(p -> { p.addProperty("p_call", id); p.addProperty("p_action", "end"); }));
			return;
		}
		if (activeChannel != null) {
			String ch = activeChannel;
			endLocal("Звонок завершён");
			rpc("v1n_call_leave", args(p -> p.addProperty("p_channel", ch)));
		}
	}

	public static void shutdown() {
		if (activeChannel != null) {
			String ch = activeChannel;
			if (session != null) session.stop();
			try {
				rpc("v1n_call_leave", args(p -> p.addProperty("p_channel", ch))).get(2, java.util.concurrent.TimeUnit.SECONDS);
			} catch (Exception ignored) {
			}
		}
	}

	// ======================================================================== друзья и профиль

	public static void addFriend(String nick, Consumer<String> result) {
		String n = nick.trim().toLowerCase(Locale.ROOT);
		if (n.isEmpty()) return;
		action("v1n_friend_request", args(p -> p.addProperty("p_target", n)), body -> {
			String r = body.replace("\"", "");
			result.accept(switch (r) {
				case "sent" -> "Заявка отправлена " + n;
				case "accepted" -> "Теперь вы друзья с " + n + "!";
				case "already" -> "Вы уже друзья";
				case "pending" -> "Заявка уже отправлена, ждём ответа";
				case "not_found" -> "Игрок " + n + " ещё не заходил с V1nVisuals";
				case "blocked" -> "Нельзя добавить этого игрока";
				case "self" -> "Это твой ник :)";
				case "limit" -> "Слишком много заявок за день";
				default -> "Ошибка: " + r;
			});
		}, result);
	}

	public static void respond(String who, boolean accept) {
		action("v1n_friend_respond", args(p -> { p.addProperty("p_other", who); p.addProperty("p_accept", accept); }), b -> {}, SocialService::showToast);
	}

	public static void removeFriend(String who) { respond(who, false); }

	public static void block(String who, boolean block) {
		action("v1n_block", args(p -> { p.addProperty("p_other", who); p.addProperty("p_block", block); }), b -> {
			if (block) {
				chats.remove(who);
				unread.remove(who);
			}
		}, SocialService::showToast);
	}

	public static void setStatus(String text, boolean dnd, boolean share) {
		myStatus = text;
		myDnd = dnd;
		myShare = share;
		action("v1n_set_status", args(p -> { p.addProperty("p_text", text); p.addProperty("p_dnd", dnd); p.addProperty("p_share", share); }),
				r -> {}, SocialService::showToast);
	}

	// ======================================================================== сообщения

	public static void send(String to, String text, Consumer<String> onError) { send(to, text, "text", 0, onError); }

	public static void send(String to, String body, String kind, long replyTo, Consumer<String> onError) {
		String b = body.strip();
		if (b.isEmpty()) return;
		if (b.length() > 300) b = b.substring(0, 300);
		final String fb = b;
		lastChatWith = to;
		action("v1n_send2", args(p -> {
			p.addProperty("p_to", to);
			p.addProperty("p_body", fb);
			p.addProperty("p_kind", kind);
			if (replyTo > 0) p.addProperty("p_reply", replyTo); else p.add("p_reply", JsonNull.INSTANCE);
		}), r -> {}, onError);
	}

	/** «Печатает…» — не чаще раза в 3 секунды. */
	public static void typing(String to) {
		long now = System.currentTimeMillis();
		if (now - lastTypingSent < 3000) return;
		lastTypingSent = now;
		rpc("v1n_typing", args(p -> p.addProperty("p_to", to)));
	}

	public static void markRead(String who) {
		unread.remove(who);
		markReadOnServer(who);
	}

	private static void markReadOnServer(String who) {
		List<Message> l = chats.get(who);
		if (l == null || l.isEmpty()) return;
		long last = l.get(l.size() - 1).id();
		Long done = lastMarkRead.get(who);
		if (done != null && done >= last) return;
		lastMarkRead.put(who, last);
		rpc("v1n_mark_read", args(p -> p.addProperty("p_other", who)));
	}

	public static void react(long messageId, String emoji) {
		Map<String, String> m = new HashMap<>(reactions.getOrDefault(messageId, Map.of()));
		if (emoji.equals(m.get(me()))) m.remove(me()); else m.put(me(), emoji);
		reactions.put(messageId, m);
		action("v1n_react", args(p -> { p.addProperty("p_message", messageId); p.addProperty("p_emoji", emoji); }), r -> {}, SocialService::showToast);
	}

	public static void sendWaypoint(String to, WaypointStore.Waypoint w, Consumer<String> onError) {
		String name = w.name.replace("|", "/");
		if (name.length() > 40) name = name.substring(0, 40);
		send(to, name + "|" + w.x + "|" + w.y + "|" + w.z + "|" + w.dim, "wp", 0, onError);
	}

	public static void sendMyPosition(String to, String name) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		send(to, name + "|" + MathHelper.floor(mc.player.getX()) + "|" + MathHelper.floor(mc.player.getY()) + "|"
				+ MathHelper.floor(mc.player.getZ()) + "|" + WaypointStore.dim(mc), "wp", 0, e -> {});
	}

	public static void askWhere(String to, Consumer<String> onError) { send(to, "?", "where", 0, onError); }

	/** Позвать в мир. Возвращает текст ошибки или null. */
	public static String invite(String to, Consumer<String> onError) {
		MinecraftClient mc = MinecraftClient.getInstance();
		String addr, label;
		if (mc.world == null) return "Сначала зайди в мир";
		var server = mc.getServer();
		if (server != null) {
			if (!server.isRemote()) return "Открой мир для сети: Esc → «Открыть для сети»";
			String ip = Invites.lanAddress();
			if (ip == null) return "Не нашёл адрес в локальной сети";
			addr = ip + ":" + server.getServerPort();
			label = "мой мир (локальная сеть)";
		} else {
			var info = mc.getCurrentServerEntry();
			if (info == null) return "Не знаю адрес этого мира";
			addr = info.address;
			label = info.name;
		}
		send(to, addr + "|" + label.replace("|", "/"), "invite", 0, onError);
		return null;
	}

	/** Отправить последний скриншот (F12). */
	public static void sendScreenshot(String to, Consumer<String> status) {
		Invites.uploadLatestScreenshot(me(), path -> MinecraftClient.getInstance().execute(() -> {
			if (path == null) { status.accept("Нет скриншотов — нажми F12 в игре"); return; }
			if (path.startsWith("!")) { status.accept(path.substring(1)); return; }
			send(to, path, "image", 0, status);
			status.accept("Скриншот отправлен");
		}));
	}

	/** Отправить предмет из руки «посмотреть». Возвращает текст ошибки или null. */
	public static String sendHeldItem(String to, Consumer<String> onError) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return "Зайди в мир";
		var stack = mc.player.getMainHandStack();
		if (stack.isEmpty()) return "Возьми предмет в руку";
		send(to, ItemCard.encode(stack), "item", 0, onError);
		return null;
	}

	// ======================================================================== общие метки

	public static void shareWaypoint(String with, WaypointStore.Waypoint w, Consumer<String> onError) {
		MinecraftClient mc = MinecraftClient.getInstance();
		String world = sharedOrLocalKey(mc);
		action("v1n_shared_wp", args(p -> {
			p.addProperty("p_other", with); p.addProperty("p_action", "add"); p.add("p_id", JsonNull.INSTANCE);
			p.addProperty("p_name", w.name); p.addProperty("p_x", w.x); p.addProperty("p_y", w.y); p.addProperty("p_z", w.z);
			p.addProperty("p_dim", world + "|" + w.dim);
		}), r -> {}, onError);
	}

	public static void removeShared(SharedWp w) {
		action("v1n_shared_wp", args(p -> {
			p.addProperty("p_other", w.with()); p.addProperty("p_action", "remove"); p.addProperty("p_id", w.id());
			p.add("p_name", JsonNull.INSTANCE); p.addProperty("p_x", 0); p.addProperty("p_y", 0); p.addProperty("p_z", 0);
			p.add("p_dim", JsonNull.INSTANCE);
		}), r -> {}, SocialService::showToast);
	}

	/** Общие метки для текущего мира и измерения. */
	public static List<SharedWp> sharedHere(MinecraftClient mc) {
		List<SharedWp> out = new ArrayList<>();
		if (mc.world == null) return out;
		String key = sharedOrLocalKey(mc) + "|" + WaypointStore.dim(mc);
		for (SharedWp w : shared) if (key.equals(w.dim())) out.add(w);
		return out;
	}

	private static String sharedOrLocalKey(MinecraftClient mc) {
		String k = sharedWorldKey(mc);
		return k != null ? k : WaypointStore.worldKey(mc);
	}

	// ======================================================================== позиции друзей

	/** Ключ мира, общий для тебя и друга: адрес сервера или «lan:порт» для игры по локальной сети. */
	static String sharedWorldKey(MinecraftClient mc) {
		if (mc.world == null) return null;
		var server = mc.getServer();
		if (server != null) return server.isRemote() ? "lan:" + server.getServerPort() : null;
		var info = mc.getCurrentServerEntry();
		if (info == null || info.address == null) return null;
		String addr = info.address.toLowerCase(Locale.ROOT).trim();
		String host = addr, port = "25565";
		int c = addr.lastIndexOf(':');
		if (c > 0 && addr.indexOf(':') == c) { host = addr.substring(0, c); port = addr.substring(c + 1); }
		boolean local = host.equals("localhost") || host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.")
				|| host.matches("172\\.(1[6-9]|2\\d|3[01])\\..*");
		return local ? "lan:" + port : addr;
	}

	private static void syncPositions(MinecraftClient mc) {
		lastPosSync = System.currentTimeMillis();
		String world = Config.INSTANCE.friendsMap.enabled && !friends.isEmpty() ? sharedWorldKey(mc) : null;
		if (world == null && !posPublished) { friendPositions = List.of(); return; }
		posSyncing = true;
		posPublished = world != null;
		JsonObject a = new JsonObject();
		if (world != null) a.addProperty("p_world", world); else a.add("p_world", JsonNull.INSTANCE);
		a.addProperty("p_dim", WaypointStore.dim(mc));
		a.addProperty("p_x", mc.player != null ? mc.player.getX() : 0);
		a.addProperty("p_y", mc.player != null ? mc.player.getY() : 0);
		a.addProperty("p_z", mc.player != null ? mc.player.getZ() : 0);
		rpc("v1n_sync_pos", a).whenComplete((body, ex) -> mc.execute(() -> {
			posSyncing = false;
			if (ex != null) return;
			try {
				List<FriendPos> l = new ArrayList<>();
				for (JsonElement e : JsonParser.parseString(body).getAsJsonArray()) {
					JsonObject o = e.getAsJsonObject();
					l.add(new FriendPos(o.get("name").getAsString(), o.get("dim").getAsString(),
							o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble()));
				}
				friendPositions = l;
			} catch (Exception ignored) {
			}
		}));
	}

	// ======================================================================== сеть

	interface Filler { void fill(JsonObject p); }

	static JsonObject args(Filler f) {
		JsonObject p = new JsonObject();
		f.fill(p);
		return p;
	}

	private static void action(String fn, JsonObject body, Consumer<String> onOk, Consumer<String> onError) {
		MinecraftClient mc = MinecraftClient.getInstance();
		rpc(fn, body).whenComplete((r, ex) -> mc.execute(() -> {
			if (ex != null) onError.accept(errorText(ex));
			else {
				onOk.accept(r);
				pollNow();
			}
		}));
	}

	static CompletableFuture<String> rpc(String fn, JsonObject body) {
		try {
			body.addProperty("p_username", SkinService.username().toLowerCase(Locale.ROOT));
			body.addProperty("p_token", SkinService.token());
		} catch (Exception e) {
			return CompletableFuture.failedFuture(e);
		}
		HttpRequest req = HttpRequest.newBuilder(URI.create(SkinService.BASE_URL + "/rest/v1/rpc/" + fn))
				.timeout(Duration.ofSeconds(12))
				.header("apikey", SkinService.ANON_KEY)
				.header("Authorization", "Bearer " + SkinService.ANON_KEY)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString()))
				.build();
		return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
			if (r.statusCode() / 100 != 2) throw new ServerError(r.body());
			return r.body();
		});
	}

	private static final class ServerError extends RuntimeException {
		ServerError(String body) { super(body); }
	}

	private static String errorText(Throwable ex) {
		Throwable t = ex;
		while (t.getCause() != null && !(t instanceof ServerError)) t = t.getCause();
		if (!(t instanceof ServerError)) return "Нет связи с сервером V1nVisuals";
		String m = String.valueOf(t.getMessage());
		if (m.contains("nick_taken")) return "Ник уже занят другим игроком V1nVisuals (с другого компьютера)";
		if (m.contains("bad_username")) return "Ник для друзей: только латиница, цифры и _";
		if (m.contains("not_friends")) return "Этот игрок не в друзьях";
		if (m.contains("too_fast")) return "Слишком много сообщений, подожди минутку";
		if (m.contains("busy")) return "Собеседник занят";
		if (m.contains("dnd")) return "У друга включено «Не беспокоить»";
		if (m.contains("full")) return "В звонке уже 4 человека";
		if (m.contains("PGRST202") || m.contains("Could not find the function")) return "Сервер друзей ещё не готов";
		return "Ошибка сервера";
	}
}
