package com.v1n41k.v1ntools.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.skin.SkinService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
	public record Friend(String name, boolean online) {}
	public record Message(long id, String from, String to, String body, long at) {}
	public record Call(String id, String caller, String callee, String state, String channel) {}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final SoundEvent MSG_SOUND = SoundEvent.of(Identifier.ofVanilla("entity.experience_orb.pickup"));
	private static final SoundEvent RING_SOUND = SoundEvent.of(Identifier.ofVanilla("block.note_block.bell"));

	private static String me;
	private static String error;
	private static boolean loaded;
	private static List<Friend> friends = List.of();
	private static List<String> incoming = List.of(), outgoing = List.of(), blocked = List.of();
	private static final Map<String, List<Message>> chats = new HashMap<>();
	private static final Map<String, Integer> unread = new HashMap<>();
	private static long lastId;

	private static Call call;
	private static CallSession session;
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

	private SocialService() {}

	// ======================================================================== геттеры для интерфейса

	public static boolean enabled() { return Config.INSTANCE.social.enabled && SkinService.configured(); }
	public static String me() { return me != null ? me : SkinService.username().toLowerCase(Locale.ROOT); }
	public static String error() { return error; }
	public static boolean loaded() { return loaded; }
	public static List<Friend> friends() { return friends; }
	public static List<String> incoming() { return incoming; }
	public static List<String> outgoing() { return outgoing; }
	public static List<String> blocked() { return blocked; }
	public static List<Message> chat(String who) { return chats.getOrDefault(who, List.of()); }
	public static int unread(String who) { return unread.getOrDefault(who, 0); }
	public static int totalUnread() { int s = 0; for (int v : unread.values()) s += v; return s; }
	public static void markRead(String who) { unread.remove(who); }
	public static Call call() { return call; }
	public static CallSession session() { return session; }
	public static String callNote() { return System.currentTimeMillis() < callNoteUntil ? callNote : null; }
	public static String toast() { return System.currentTimeMillis() < toastUntil ? toast : null; }

	public static boolean ringingForMe() { return call != null && "ringing".equals(call.state()) && me().equals(call.callee()); }

	public static String callPeer() {
		if (call == null) return null;
		return me().equals(call.caller()) ? call.callee() : call.caller();
	}

	public static boolean isOnline(String who) {
		for (Friend f : friends) if (f.name().equals(who)) return f.online();
		return false;
	}

	private static void showToast(String t) {
		toast = t;
		toastUntil = System.currentTimeMillis() + 4500;
	}

	private static void note(String t) {
		callNote = t;
		callNoteUntil = System.currentTimeMillis() + 4000;
	}

	// ======================================================================== опрос сервера

	public static void tick(MinecraftClient mc) {
		if (!enabled()) {
			if (session != null) hangup();
			return;
		}
		long now = System.currentTimeMillis();
		boolean busy = screenOpen || call != null || fastPoll;
		long interval = busy ? 2000 : 8000;
		if (error != null && error.startsWith("Ник")) interval = 60_000;
		if (!polling && now - lastPoll > interval) poll();

		// звонок: звук вызова, «я на связи», собеседник положил трубку
		if (ringingForMe() && ++ringTick % 30 == 1) play(RING_SOUND, 1.0f);
		if (call != null && "active".equals(call.state()) && now - lastAlive > 10_000) {
			lastAlive = now;
			rpc("v1n_call_update", args(p -> { p.addProperty("p_call", call.id()); p.addProperty("p_action", "alive"); }));
		}
		if (session != null && session.peerHungUp()) {
			endLocal("Звонок завершён");
		}
	}

	public static void pollNow() {
		lastPoll = 0;
	}

	private static void poll() {
		polling = true;
		lastPoll = System.currentTimeMillis();
		MinecraftClient mc = MinecraftClient.getInstance();
		long since = lastId;
		rpc("v1n_social_poll", args(p -> p.addProperty("p_since", since)))
				.whenComplete((body, ex) -> mc.execute(() -> {
					polling = false;
					if (ex != null) {
						error = errorText(ex);
						return;
					}
					try {
						apply(JsonParser.parseString(body).getAsJsonObject(), since == 0);
						error = null;
					} catch (Exception e) {
						V1nToolsClient.LOGGER.warn("V1nVisuals: ответ сервера друзей", e);
					}
				}));
	}

	private static void apply(JsonObject o, boolean first) {
		me = o.get("me").getAsString();
		loaded = true;

		List<Friend> fr = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("friends")) {
			JsonObject f = e.getAsJsonObject();
			fr.add(new Friend(f.get("name").getAsString(), f.get("online").getAsBoolean()));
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
					m.get("body").getAsString(), m.get("at").getAsLong());
			if (msg.id() <= lastId) continue;
			lastId = msg.id();
			String other = msg.from().equals(me) ? msg.to() : msg.from();
			chats.computeIfAbsent(other, k -> new ArrayList<>()).add(msg);
			boolean visible = screenOpen && other.equals(openChat);
			if (!msg.from().equals(me) && !visible && !first) {
				unread.merge(other, 1, Integer::sum);
				if (Config.INSTANCE.social.notify) {
					showToast("✉ " + other + ": " + msg.body());
					play(MSG_SOUND, 1.6f);
				}
			}
		}
		for (List<Message> l : chats.values()) {
			while (l.size() > 300) l.remove(0);
		}

		// звонки
		Call found = null;
		for (JsonElement e : o.getAsJsonArray("calls")) {
			JsonObject c = e.getAsJsonObject();
			found = new Call(c.get("id").getAsString(), c.get("caller").getAsString(), c.get("callee").getAsString(),
					c.get("state").getAsString(), c.get("channel").getAsString());
		}
		updateCall(found);
		fastPoll = false;
	}

	private static void updateCall(Call found) {
		if (found == null) {
			if (call != null) endLocal(session != null ? "Звонок завершён" : "Звонок не состоялся");
			return;
		}
		if (call == null || !call.id().equals(found.id())) {
			if (session != null) endLocal(null);
			if ("ringing".equals(found.state()) && me().equals(found.callee())) {
				ringTick = 0;
				if (Config.INSTANCE.social.notify) showToast("☎ Звонит " + found.caller());
			}
		}
		call = found;
		if ("active".equals(found.state()) && session == null) {
			session = new CallSession(found.channel(), me());
			session.start();
			lastAlive = System.currentTimeMillis();
		}
	}

	private static void endLocal(String text) {
		if (session != null) {
			session.stop();
			session = null;
		}
		call = null;
		if (text != null) note(text);
	}

	private static List<String> strings(JsonArray a) {
		List<String> l = new ArrayList<>();
		for (JsonElement e : a) l.add(e.getAsString());
		return l;
	}

	private static void play(SoundEvent s, float pitch) {
		if (!Config.INSTANCE.social.sounds) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.getSoundManager().play(PositionedSoundInstance.ui(s, pitch, 0.6f));
	}

	// ======================================================================== действия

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
		action("v1n_friend_respond", args(p -> { p.addProperty("p_other", who); p.addProperty("p_accept", accept); }), b -> {}, e -> showToast(e));
	}

	public static void removeFriend(String who) { respond(who, false); }

	public static void block(String who, boolean block) {
		action("v1n_block", args(p -> { p.addProperty("p_other", who); p.addProperty("p_block", block); }), b -> {
			if (block) {
				chats.remove(who);
				unread.remove(who);
			}
		}, e -> showToast(e));
	}

	public static void send(String to, String text, Consumer<String> onError) {
		String body = text.strip();
		if (body.isEmpty()) return;
		if (body.length() > 300) body = body.substring(0, 300);
		final String b = body;
		action("v1n_send", args(p -> { p.addProperty("p_to", to); p.addProperty("p_body", b); }), r -> {}, onError);
	}

	public static void startCall(String to) {
		if (call != null) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		rpc("v1n_call", args(p -> p.addProperty("p_to", to))).whenComplete((body, ex) -> mc.execute(() -> {
			if (ex != null) {
				String t = errorText(ex);
				note(t.contains("busy") || t.contains("занят") ? to + " сейчас занят" : t);
				return;
			}
			JsonObject c = JsonParser.parseString(body).getAsJsonObject();
			call = new Call(c.get("id").getAsString(), c.get("caller").getAsString(), c.get("callee").getAsString(),
					c.get("state").getAsString(), c.get("channel").getAsString());
			fastPoll = true;
			pollNow();
		}));
	}

	public static void acceptCall() {
		if (!ringingForMe()) return;
		String id = call.id();
		action("v1n_call_update", args(p -> { p.addProperty("p_call", id); p.addProperty("p_action", "accept"); }), r -> pollNow(), e -> note(e));
	}

	public static void hangup() {
		if (call == null) return;
		String id = call.id();
		boolean wasRinging = ringingForMe();
		endLocal(wasRinging ? "Звонок отклонён" : "Звонок завершён");
		rpc("v1n_call_update", args(p -> { p.addProperty("p_call", id); p.addProperty("p_action", "end"); }));
	}

	public static void shutdown() {
		if (call != null) {
			String id = call.id();
			if (session != null) session.stop();
			try {
				rpc("v1n_call_update", args(p -> { p.addProperty("p_call", id); p.addProperty("p_action", "end"); }))
						.get(2, java.util.concurrent.TimeUnit.SECONDS);
			} catch (Exception ignored) {
			}
		}
	}

	// ======================================================================== сеть

	private interface Filler { void fill(JsonObject p); }

	private static JsonObject args(Filler f) {
		JsonObject p = new JsonObject();
		f.fill(p);
		return p;
	}

	/** Действие: после успеха — сразу обновляем данные. Ошибка — текстом в onError (в главном потоке). */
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

	private static CompletableFuture<String> rpc(String fn, JsonObject body) {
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
		if (m.contains("PGRST202") || m.contains("Could not find the function")) return "Сервер друзей ещё не готов";
		return "Ошибка сервера";
	}
}
