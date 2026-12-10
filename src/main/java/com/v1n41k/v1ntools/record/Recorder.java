package com.v1n41k.v1ntools.record;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * Запись экрана через ffmpeg.
 *
 * Один кодировщик пишет видео маленькими кусками по 2 секунды в скрытую папку.
 *  - F9 (повтор): склеиваем последние куски — получаются последние N секунд.
 *  - F8 (запись): запоминаем кусок, с которого начали; при остановке склеиваем всё с него.
 * Старые куски удаляются сами. Готовые видео лежат в папке v1nvisuals/recordings.
 */
public final class Recorder {
	private static final int SEGMENT_SECONDS = 2;
	private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private static Process encoder;
	private static Thread writer;
	private static volatile boolean running;
	private static int width, height, channels;
	private static final AtomicReference<byte[]> latest = new AtomicReference<>();
	private static final AtomicInteger inFlight = new AtomicInteger();
	private static long nextCapture;
	private static long segmentStartNumber;
	private static String audioNote = "";
	private static boolean usedAudio, audioBroken;
	private static int failures;

	/** Номер куска, с которого идёт ручная запись (F8), или -1. */
	private static volatile long recordFrom = -1;
	private static long recordStartMs;
	/** Пока сохраняем — не удаляем куски с этого номера. */
	private static volatile long pinnedFrom = Long.MAX_VALUE;

	private static String toast;
	private static long toastUntil;
	private static long lastJanitor;

	private Recorder() {}

	// ======================================================================== папки

	public static Path recordingsDir() {
		return MinecraftClient.getInstance().runDirectory.toPath().resolve("v1nvisuals").resolve("recordings");
	}

	private static Path bufferDir() {
		return MinecraftClient.getInstance().runDirectory.toPath().resolve("v1nvisuals").resolve(".buffer");
	}

	// ======================================================================== состояние для интерфейса

	public static boolean isRecording() { return recordFrom >= 0; }

	public static long recordingMillis() { return isRecording() ? System.currentTimeMillis() - recordStartMs : 0; }

	public static boolean isBuffering() { return running; }

	public static String audioNote() { return audioNote; }

	public static String toast() { return System.currentTimeMillis() < toastUntil ? toast : null; }

	private static void notify(String text, boolean chat) {
		toast = text;
		toastUntil = System.currentTimeMillis() + 3500;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (chat && mc.inGameHud != null && mc.player != null) {
			mc.execute(() -> mc.inGameHud.getChatHud().addMessage(Text.literal("● " + text).formatted(Formatting.GRAY)));
		}
	}

	// ======================================================================== управление

	/** Каждый тик игры: включить/выключить кодировщик, чистить старые куски. */
	public static void tick(MinecraftClient mc) {
		boolean want = (Config.INSTANCE.rec.enabled || isRecording()) && FFmpeg.available();
		if (want && !running && encoder == null) nextCapture = 0; // запустится с первым кадром
		if (!want && running) stopEncoder();

		// ffmpeg неожиданно закрылся (чаще всего — не подошло звуковое устройство)
		Process p = encoder;
		if (running && p != null && !p.isAlive()) {
			running = false;
			encoder = null;
			failures++;
			if (usedAudio && !audioBroken) {
				audioBroken = true;
				notify("Звук не записывается — пишу видео без звука", true);
			} else if (failures >= 3) {
				recordFrom = -1;
				Config.INSTANCE.rec.enabled = false;
				notify("ffmpeg не работает, запись выключена (лог: v1nvisuals/.buffer/ffmpeg.log)", true);
			}
		}

		long now = System.currentTimeMillis();
		if (now - lastJanitor > 1000) {
			lastJanitor = now;
			cleanup();
		}
	}

	public static void toggleRecording() {
		if (!FFmpeg.available()) {
			notify(FFmpeg.missingText(), true);
			return;
		}
		if (!isRecording()) {
			startRecording();
			notify("Запись началась (F8 — остановить)", false);
		} else {
			stopRecording(null, null);
		}
	}

	/** Начать запись (как F8). */
	public static void startRecording() {
		if (!FFmpeg.available() || isRecording()) return;
		recordFrom = running ? Math.max(segmentStartNumber, currentSegment()) : segmentStartNumber;
		recordStartMs = System.currentTimeMillis();
	}

	/**
	 * Закончить запись и сохранить. name — своё имя файла (без .mp4) или null.
	 * onDone вызывается в фоне с готовым файлом (или null).
	 */
	public static void stopRecording(String name, java.util.function.Consumer<Path> onDone) {
		if (!isRecording()) {
			if (onDone != null) onDone.accept(null);
			return;
		}
		long from = recordFrom;
		recordFrom = -1;
		pinnedFrom = Math.min(pinnedFrom, from);
		boolean stopAfter = !Config.INSTANCE.rec.enabled;
		if (name == null) notify("Сохраняю запись…", false);
		Thread t = new Thread(() -> {
			Path out = null;
			try {
				if (stopAfter) stopEncoder();
				else Thread.sleep(SEGMENT_SECONDS * 1000L + 300); // дописываем последний кусок
				out = save(from, 0, name);
				if (name == null) notify(out != null ? "Запись сохранена: " + out.getFileName() : "Не получилось сохранить запись", true);
			} catch (InterruptedException ignored) {
			} finally {
				pinnedFrom = Long.MAX_VALUE;
				if (onDone != null) onDone.accept(out);
			}
		}, "V1nVisuals save");
		t.setDaemon(true);
		t.start();
	}

	public static void saveReplay() {
		if (!FFmpeg.available()) {
			notify(FFmpeg.missingText(), true);
			return;
		}
		if (!running) {
			notify("Повтор выключен — включи «Запись экрана» в меню (Z)", true);
			return;
		}
		int seconds = Config.INSTANCE.rec.replaySeconds;
		long cur = currentSegment();
		long from = Math.max(segmentStartNumber, cur - (seconds + SEGMENT_SECONDS - 1) / SEGMENT_SECONDS);
		pinnedFrom = from;
		notify("Сохраняю последние " + seconds + " сек…", false);
		Thread t = new Thread(() -> {
			try {
				Path out = save(from, seconds, null);
				notify(out != null ? "Повтор сохранён: " + out.getFileName() : "Не получилось сохранить повтор", true);
			} finally {
				pinnedFrom = Long.MAX_VALUE;
			}
		}, "V1nVisuals replay");
		t.setDaemon(true);
		t.start();
	}

	// ======================================================================== кадры

	/** Вызывается после отрисовки каждого кадра (миксин GameRenderer). */
	public static void onFrame(MinecraftClient mc) {
		boolean want = (Config.INSTANCE.rec.enabled || isRecording()) && FFmpeg.available();
		if (!want) return;
		long now = System.nanoTime();
		long interval = 1_000_000_000L / Math.max(10, Config.INSTANCE.rec.fps);
		if (now < nextCapture || inFlight.get() >= 3) return;
		nextCapture = Math.max(nextCapture + interval, now - interval);

		int ds = switch (Config.INSTANCE.rec.quality) { case 0 -> 1; case 2 -> 4; default -> 2; };
		inFlight.incrementAndGet();
		try {
			ScreenshotRecorder.takeScreenshot(mc.getFramebuffer(), ds, img -> {
				try (img) {
					onImage(img);
				} catch (Exception e) {
					V1nToolsClient.LOGGER.warn("V1nVisuals: кадр не записан", e);
				} finally {
					inFlight.decrementAndGet();
				}
			});
		} catch (Exception e) {
			inFlight.decrementAndGet();
		}
	}

	private static void onImage(NativeImage img) {
		int w = img.getWidth(), h = img.getHeight();
		int ch = img.getFormat().getChannelCount();
		if (ch != 3 && ch != 4) return;
		if (!running) {
			startEncoder(w, h, ch);
		} else if (w != width || h != height || ch != channels) {
			// окно поменяло размер: во время записи F8 держим старый кадр, иначе перезапускаем
			if (isRecording()) return;
			stopEncoder();
			startEncoder(w, h, ch);
		}
		if (!running) return;
		ByteBuffer src = MemoryUtil.memByteBuffer(img.imageId(), w * h * ch);
		byte[] copy = new byte[w * h * ch];
		src.get(copy);
		latest.set(copy);
	}

	// ======================================================================== кодировщик

	private static synchronized void startEncoder(int w, int h, int ch) {
		if (running) return;
		try {
			Path dir = bufferDir();
			Files.createDirectories(dir);
			segmentStartNumber = currentSegmentOnDisk() + 1;
			int fps = Math.max(10, Config.INSTANCE.rec.fps);

			List<String> cmd = new ArrayList<>(List.of(FFmpeg.path(), "-hide_banner", "-loglevel", "error", "-y",
					"-thread_queue_size", "64", "-use_wallclock_as_timestamps", "1",
					"-f", "rawvideo", "-pix_fmt", ch == 4 ? "rgba" : "rgb24", "-s", w + "x" + h, "-r", String.valueOf(fps),
					"-i", "pipe:0"));
			List<String> audio = Config.INSTANCE.rec.audio && !audioBroken ? AudioSource.inputArgs() : List.of();
			audioNote = !Config.INSTANCE.rec.audio ? "Звук выключен" : audioBroken ? "Звук: устройство не работает" : AudioSource.note();
			cmd.addAll(audio);
			usedAudio = !audio.isEmpty();
			// водяной знак «V1nVisuals» — вшивается в само видео (на экране его нет)
			Path wm = Config.INSTANCE.rec.watermark ? Watermark.make(dir, h) : null;
			int wmIndex = audio.isEmpty() ? 1 : 2;
			if (wm != null) cmd.addAll(List.of("-i", wm.toString()));
			String vchain = "[0:v]crop=trunc(iw/2)*2:trunc(ih/2)*2[base]";
			if (wm != null) vchain += ";[" + wmIndex + ":v]format=rgba[wm];[base][wm]overlay=W-w-H*0.025:H-h-H*0.025[v]";
			else vchain = "[0:v]crop=trunc(iw/2)*2:trunc(ih/2)*2[v]";
			cmd.addAll(List.of("-filter_complex", vchain, "-map", "[v]"));
			if (!audio.isEmpty()) cmd.addAll(List.of("-map", "1:a"));
			cmd.addAll(List.of(
					"-c:v", "libx264", "-preset", "ultrafast", "-tune", "zerolatency", "-crf", "23",
					"-pix_fmt", "yuv420p", "-g", String.valueOf(fps * SEGMENT_SECONDS),
					"-keyint_min", String.valueOf(fps * SEGMENT_SECONDS), "-sc_threshold", "0",
					"-fps_mode", "cfr", "-r", String.valueOf(fps)));
			if (!audio.isEmpty()) cmd.addAll(List.of("-c:a", "aac", "-b:a", "160k"));
			cmd.addAll(List.of("-f", "segment", "-segment_time", String.valueOf(SEGMENT_SECONDS),
					"-segment_format", "mpegts", "-reset_timestamps", "1",
					"-segment_start_number", String.valueOf(segmentStartNumber),
					dir.resolve("seg%06d.ts").toString()));

			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.redirectErrorStream(true);
			pb.redirectOutput(dir.resolve("ffmpeg.log").toFile());
			encoder = pb.start();
			width = w;
			height = h;
			channels = ch;
			running = true;
			latest.set(null);

			final Process proc = encoder;
			writer = new Thread(() -> writeLoop(proc, fps), "V1nVisuals encoder");
			writer.setDaemon(true);
			writer.start();
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("V1nVisuals: не удалось запустить ffmpeg", e);
			notify("Не удалось запустить ffmpeg", true);
			Config.INSTANCE.rec.enabled = false;
			running = false;
			encoder = null;
		}
	}

	/** Отдаём кадры ffmpeg ровно с заданной частотой: если нового кадра нет — повторяем старый. */
	private static void writeLoop(Process proc, int fps) {
		long start = System.nanoTime();
		long frame = 0;
		byte[] last = null;
		try (OutputStream out = proc.getOutputStream()) {
			while (running && proc.isAlive()) {
				long due = start + frame * 1_000_000_000L / fps;
				long wait = due - System.nanoTime();
				if (wait > 0) {
					Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
					continue;
				}
				byte[] f = latest.getAndSet(null);
				if (f != null) last = f;
				if (last != null) out.write(last);
				frame++;
				// сильно отстали (медленный компьютер) — догоняем, не копим долг
				long behind = (System.nanoTime() - start) * fps / 1_000_000_000L - frame;
				if (behind > fps) frame += behind;
			}
		} catch (IOException | InterruptedException ignored) {
		}
	}

	private static synchronized void stopEncoder() {
		if (!running && encoder == null) return;
		running = false;
		Process p = encoder;
		encoder = null;
		if (p == null) return;
		try {
			if (writer != null) writer.join(2000);
			p.getOutputStream().close();
		} catch (Exception ignored) {
		}
		try {
			if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroyForcibly();
		} catch (InterruptedException ignored) {
		}
	}

	/** Настройки поменялись — перезапустить кодировщик (если не идёт запись F8). */
	public static void restart() {
		audioBroken = false;
		failures = 0;
		if (!isRecording()) stopEncoder();
	}

	public static void redetectAudio() {
		Thread t = new Thread(() -> { AudioSource.detect(); restart(); }, "V1nVisuals audio");
		t.setDaemon(true);
		t.start();
	}

	public static void shutdown() {
		recordFrom = -1;
		stopEncoder();
	}

	// ======================================================================== куски

	private static long segNumber(Path p) {
		String n = p.getFileName().toString();
		if (!n.startsWith("seg") || !n.endsWith(".ts")) return -1;
		try {
			return Long.parseLong(n.substring(3, n.length() - 3));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static List<Path> segments() {
		Path dir = bufferDir();
		if (!Files.isDirectory(dir)) return List.of();
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> segNumber(p) >= 0).sorted(Comparator.comparingLong(Recorder::segNumber)).toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static long currentSegmentOnDisk() {
		List<Path> s = segments();
		return s.isEmpty() ? 0 : segNumber(s.get(s.size() - 1));
	}

	private static long currentSegment() {
		return Math.max(segmentStartNumber, currentSegmentOnDisk());
	}

	/** Удаляем куски старше длины повтора (кроме тех, что нужны для записи F8 или сохранения). */
	private static void cleanup() {
		List<Path> segs = segments();
		if (segs.isEmpty()) return;
		long keepFrom = segNumber(segs.get(segs.size() - 1))
				- (Config.INSTANCE.rec.replaySeconds / SEGMENT_SECONDS + 3);
		if (recordFrom >= 0) keepFrom = Math.min(keepFrom, recordFrom);
		keepFrom = Math.min(keepFrom, pinnedFrom);
		if (!running && recordFrom < 0 && pinnedFrom == Long.MAX_VALUE) keepFrom = Long.MAX_VALUE; // всё лишнее
		for (Path p : segs) {
			if (segNumber(p) < keepFrom) {
				try { Files.deleteIfExists(p); } catch (IOException ignored) {}
			}
		}
	}

	/**
	 * Склеить куски начиная с номера from в одно видео. Если lastSeconds > 0 — оставить только конец.
	 * Возвращает путь к готовому файлу или null.
	 */
	private static Path save(long from, int lastSeconds, String name) {
		try {
			List<Path> parts = new ArrayList<>();
			for (Path p : segments()) if (segNumber(p) >= from && Files.size(p) > 0) parts.add(p);
			if (parts.isEmpty()) return null;

			Path outDir = recordingsDir();
			Files.createDirectories(outDir);
			String base = name != null ? name + "_" + LocalDateTime.now().format(NAME)
					: (lastSeconds > 0 ? "Повтор_" : "Запись_") + LocalDateTime.now().format(NAME);
			Path out = outDir.resolve(base + ".mp4");

			Path list = bufferDir().resolve("list-" + System.nanoTime() + ".txt");
			StringBuilder sb = new StringBuilder();
			for (Path p : parts) sb.append("file '").append(p.toAbsolutePath().toString().replace("\\", "/").replace("'", "'\\''")).append("'\n");
			Files.writeString(list, sb.toString());

			Path joined = lastSeconds > 0 ? bufferDir().resolve("joined-" + System.nanoTime() + ".mp4") : out;
			boolean ok = FFmpeg.run(List.of("-f", "concat", "-safe", "0", "-i", list.toString(),
					"-c", "copy", "-movflags", "+faststart", joined.toString()), 120);
			Files.deleteIfExists(list);
			if (!ok) return null;

			if (lastSeconds > 0) {
				ok = FFmpeg.run(List.of("-sseof", "-" + lastSeconds, "-i", joined.toString(),
						"-c", "copy", "-movflags", "+faststart", out.toString()), 120);
				if (!ok) Files.move(joined, out); // хотя бы целиком
				else Files.deleteIfExists(joined);
			}
			return Files.exists(out) ? out : null;
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("V1nVisuals: ошибка сохранения видео", e);
			return null;
		}
	}
}
