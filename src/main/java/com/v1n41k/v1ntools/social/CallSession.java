package com.v1n41k.v1ntools.social;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.skin.SkinService;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Голосовой звонок 1 на 1.
 * Звук с микрофона режется на кусочки по 100 мс, сжимается (ADPCM) и через Supabase Realtime
 * (обычный WebSocket, без VPN) пересылается собеседнику. Чужой звук проигрывается в наушники.
 */
public final class CallSession {
	private static final int RATE = 16000;
	private static final int PACKET_SAMPLES = RATE / 10; // 100 мс
	private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);

	private final String channel;
	private final String me;
	private volatile boolean running = true;
	private volatile boolean muted;
	private volatile WebSocket ws;
	private volatile boolean joined;
	private CompletableFuture<?> sendChain = CompletableFuture.completedFuture(null);
	private final AtomicInteger pendingSends = new AtomicInteger();
	private final AtomicInteger ref = new AtomicInteger(1);
	/** Голос каждого собеседника — своя очередь (для групповых звонков), потом смешиваем. */
	private final java.util.Map<String, ArrayBlockingQueue<short[]>> incoming = new java.util.concurrent.ConcurrentHashMap<>();
	private final java.util.Map<String, Long> talking = new java.util.concurrent.ConcurrentHashMap<>();
	private final java.util.Map<String, Long> heard = new java.util.concurrent.ConcurrentHashMap<>();
	private final StringBuilder textBuf = new StringBuilder();

	private volatile String micError;
	private volatile float micLevel, peerLevel;
	private volatile long lastPeerPacket;
	private volatile boolean peerHungUp;
	private final long started = System.currentTimeMillis();

	private Thread captureThread, playThread, heartbeatThread;
	private TargetDataLine mic;
	private SourceDataLine speaker;

	public CallSession(String channel, String me) {
		this.channel = channel;
		this.me = me;
	}

	// ======================================================================== состояние

	public boolean isMuted() { return muted; }
	public void setMuted(boolean m) { muted = m; }
	public String micError() { return micError; }
	public boolean connected() { return joined; }
	public float micLevel() { return muted ? 0 : micLevel; }
	public boolean peerTalking() { return !talkingPeers().isEmpty(); }

	/** Кто говорит прямо сейчас. */
	public java.util.List<String> talkingPeers() {
		long now = System.currentTimeMillis();
		java.util.List<String> l = new java.util.ArrayList<>();
		talking.forEach((k, v) -> { if (now - v < 350) l.add(k); });
		return l;
	}

	/** Кого слышно в канале за последние 30 секунд. */
	public java.util.List<String> heardPeers() {
		long now = System.currentTimeMillis();
		java.util.List<String> l = new java.util.ArrayList<>();
		heard.forEach((k, v) -> { if (now - v < 30_000) l.add(k); });
		return l;
	}

	/** Говорю ли я сейчас (для индикатора). */
	public boolean selfTalking() { return !muted && micLevel > 0.03f && pttAllows(); }

	private static boolean pttAllows() {
		if (!com.v1n41k.v1ntools.Config.INSTANCE.social.pushToTalk) return true;
		var k = com.v1n41k.v1ntools.module.SocialModule.PTT_KEY;
		return k != null && k.isPressed();
	}
	public boolean peerHungUp() { return peerHungUp; }
	public long durationMs() { return System.currentTimeMillis() - started; }

	private String topic() { return "realtime:v1ncall-" + channel; }

	// ======================================================================== запуск / остановка

	public void start() {
		String url = SkinService.BASE_URL.replace("https://", "wss://")
				+ "/realtime/v1/websocket?apikey=" + SkinService.ANON_KEY + "&vsn=1.0.0";
		HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
				.newWebSocketBuilder()
				.buildAsync(URI.create(url), new Listener())
				.thenAccept(w -> {
					ws = w;
					JsonObject cfg = new JsonObject();
					JsonObject bc = new JsonObject();
					bc.addProperty("self", false);
					bc.addProperty("ack", false);
					cfg.add("broadcast", bc);
					JsonObject pr = new JsonObject();
					pr.addProperty("key", "");
					cfg.add("presence", pr);
					cfg.addProperty("private", false);
					JsonObject payload = new JsonObject();
					payload.add("config", cfg);
					payload.addProperty("access_token", SkinService.ANON_KEY);
					send(topic(), "phx_join", payload);
				})
				.exceptionally(ex -> {
					V1nToolsClient.LOGGER.warn("V1nVisuals: звонок — нет соединения", ex);
					return null;
				});

		captureThread = new Thread(this::captureLoop, "V1nVisuals mic");
		captureThread.setDaemon(true);
		captureThread.start();
		playThread = new Thread(this::playLoop, "V1nVisuals speaker");
		playThread.setDaemon(true);
		playThread.start();
		heartbeatThread = new Thread(() -> {
			while (running) {
				try { Thread.sleep(20_000); } catch (InterruptedException e) { return; }
				if (ws != null) send("phoenix", "heartbeat", new JsonObject());
			}
		}, "V1nVisuals heartbeat");
		heartbeatThread.setDaemon(true);
		heartbeatThread.start();
	}

	public void stop() {
		if (!running) return;
		if (joined) broadcast("e", new JsonObject()); // «я положил трубку»
		running = false;
		try { if (mic != null) { mic.stop(); mic.close(); } } catch (Exception ignored) {}
		try { if (speaker != null) { speaker.stop(); speaker.close(); } } catch (Exception ignored) {}
		if (heartbeatThread != null) heartbeatThread.interrupt();
		WebSocket w = ws;
		if (w != null) {
			sendChain.whenComplete((a, b) -> {
				try { w.sendClose(WebSocket.NORMAL_CLOSURE, "bye"); } catch (Exception ignored) {}
			});
		}
	}

	// ======================================================================== сеть

	private void send(String topic, String event, JsonObject payload) {
		WebSocket w = ws;
		if (w == null || !running && !"broadcast".equals(event)) return;
		if (pendingSends.get() > 8) return; // сеть не успевает — лучше пропустить кусочек, чем копить задержку
		JsonObject msg = new JsonObject();
		msg.addProperty("topic", topic);
		msg.addProperty("event", event);
		msg.add("payload", payload);
		msg.addProperty("ref", String.valueOf(ref.getAndIncrement()));
		if (!"phoenix".equals(topic)) msg.addProperty("join_ref", "1");
		String text = msg.toString();
		pendingSends.incrementAndGet();
		synchronized (this) {
			sendChain = sendChain.handle((a, b) -> null)
					.thenCompose(x -> w.sendText(text, true))
					.whenComplete((a, b) -> pendingSends.decrementAndGet());
		}
	}

	private void broadcast(String event, JsonObject data) {
		JsonObject p = new JsonObject();
		p.addProperty("type", "broadcast");
		p.addProperty("event", event);
		data.addProperty("f", me);
		p.add("payload", data);
		send(topic(), "broadcast", p);
	}

	private void onMessage(String text) {
		try {
			JsonObject o = JsonParser.parseString(text).getAsJsonObject();
			String event = o.has("event") ? o.get("event").getAsString() : "";
			if ("phx_reply".equals(event) && topic().equals(o.get("topic").getAsString())) {
				joined = true;
				return;
			}
			if (!"broadcast".equals(event)) return;
			JsonObject p = o.getAsJsonObject("payload");
			String ev = p.has("event") ? p.get("event").getAsString() : "";
			JsonObject data = p.has("payload") ? p.getAsJsonObject("payload") : new JsonObject();
			if (data.has("f") && me.equals(data.get("f").getAsString())) return; // своё
			String from = data.has("f") ? data.get("f").getAsString() : "?";
			if ("a".equals(ev) && data.has("d")) {
				short[] pcm = Adpcm.decode(Base64.getDecoder().decode(data.get("d").getAsString()));
				long now = System.currentTimeMillis();
				lastPeerPacket = now;
				peerLevel = level(pcm, pcm.length);
				heard.put(from, now);
				if (peerLevel > 0.02f) talking.put(from, now);
				ArrayBlockingQueue<short[]> q = incoming.computeIfAbsent(from, k -> new ArrayBlockingQueue<>(30));
				if (!q.offer(pcm)) { q.poll(); q.offer(pcm); }
			} else if ("e".equals(ev)) {
				heard.remove(from);
				incoming.remove(from);
				peerHungUp = true;
			}
		} catch (Exception ignored) {
		}
	}

	private final class Listener implements WebSocket.Listener {
		@Override
		public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
			textBuf.append(data);
			if (last) {
				String full = textBuf.toString();
				textBuf.setLength(0);
				onMessage(full);
			}
			webSocket.request(1);
			return null;
		}

		@Override
		public void onError(WebSocket webSocket, Throwable error) {
			joined = false;
			V1nToolsClient.LOGGER.warn("V1nVisuals: звонок — ошибка соединения", error);
		}

		@Override
		public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
			joined = false;
			return null;
		}
	}

	// ======================================================================== звук

	private void captureLoop() {
		try {
			mic = (TargetDataLine) AudioSystem.getLine(new DataLine.Info(TargetDataLine.class, FORMAT));
			mic.open(FORMAT, PACKET_SAMPLES * 2 * 4);
			mic.start();
		} catch (Exception e) {
			micError = "Микрофон не найден";
			V1nToolsClient.LOGGER.warn("V1nVisuals: микрофон", e);
			return;
		}
		Adpcm enc = Adpcm.encoder();
		byte[] raw = new byte[PACKET_SAMPLES * 2];
		short[] pcm = new short[PACKET_SAMPLES];
		while (running) {
			int got = 0;
			while (got < raw.length && running) {
				int n = mic.read(raw, got, raw.length - got);
				if (n <= 0) break;
				got += n;
			}
			if (!running) break;
			float gain = Config.INSTANCE.social.micVolume / 100f;
			for (int i = 0; i < PACKET_SAMPLES; i++) {
				int s = (short) ((raw[2 * i] & 0xFF) | (raw[2 * i + 1] << 8));
				pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(s * gain)));
			}
			micLevel = level(pcm, PACKET_SAMPLES);
			if (muted || !joined || !pttAllows()) continue;
			JsonObject d = new JsonObject();
			d.addProperty("d", Base64.getEncoder().encodeToString(enc.encode(pcm, PACKET_SAMPLES)));
			broadcast("a", d);
		}
	}

	private void playLoop() {
		try {
			speaker = (SourceDataLine) AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, FORMAT));
			speaker.open(FORMAT, PACKET_SAMPLES * 2 * 3);
			speaker.start();
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("V1nVisuals: динамики", e);
			return;
		}
		java.util.Map<String, Boolean> buffering = new java.util.HashMap<>();
		byte[] out = new byte[PACKET_SAMPLES * 2];
		int[] mix = new int[PACKET_SAMPLES];
		while (running) {
			try {
				boolean any = false;
				java.util.Arrays.fill(mix, 0);
				for (var e : incoming.entrySet()) {
					ArrayBlockingQueue<short[]> q = e.getValue();
					boolean buf = buffering.getOrDefault(e.getKey(), true);
					if (buf) {
						if (q.size() < 2) continue; // небольшой запас, чтобы голос не «рвался»
						buffering.put(e.getKey(), false);
					}
					while (q.size() > 6) q.poll(); // догоняем, если накопилась задержка
					short[] pcm = q.poll();
					if (pcm == null) { buffering.put(e.getKey(), true); continue; }
					any = true;
					for (int i = 0; i < Math.min(pcm.length, PACKET_SAMPLES); i++) mix[i] += pcm[i];
				}
				if (!any) { Thread.sleep(15); continue; }
				float gain = Config.INSTANCE.social.callVolume / 100f;
				for (int i = 0; i < PACKET_SAMPLES; i++) {
					int s = Math.max(-32768, Math.min(32767, Math.round(mix[i] * gain)));
					out[2 * i] = (byte) s;
					out[2 * i + 1] = (byte) (s >> 8);
				}
				speaker.write(out, 0, out.length); // блокирует, пока звук не уйдёт — так держится темп
			} catch (InterruptedException e) {
				return;
			} catch (Exception e) {
				if (running) V1nToolsClient.LOGGER.warn("V1nVisuals: воспроизведение", e);
				return;
			}
		}
	}

	private static float level(short[] pcm, int n) {
		double sum = 0;
		for (int i = 0; i < n; i++) sum += pcm[i] * (double) pcm[i];
		return (float) Math.min(1.0, Math.sqrt(sum / Math.max(1, n)) / 8000.0);
	}
}
