package com.v1n41k.v1ntools.record;

import com.v1n41k.v1ntools.V1nToolsClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Поиск ffmpeg (программа, которая кодирует видео) и запуск его команд. */
public final class FFmpeg {
	private static final String WIN_URL =
			"https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip";

	private static volatile String path;
	private static volatile boolean checked;
	private static volatile String download = null; // текст прогресса скачивания

	private FFmpeg() {}

	public static boolean isWindows() {
		return Util.getOperatingSystem() == Util.OperatingSystem.WINDOWS;
	}

	private static Path localDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("v1nvisuals").resolve("ffmpeg");
	}

	private static Path localExe() {
		return localDir().resolve(isWindows() ? "ffmpeg.exe" : "ffmpeg");
	}

	/** Ищем ffmpeg в фоне при запуске игры. */
	public static void detectAsync() {
		Thread t = new Thread(() -> {
			detect();
			if (path != null) AudioSource.detect();
		}, "V1nVisuals ffmpeg check");
		t.setDaemon(true);
		t.start();
	}

	private static void detect() {
		List<String> candidates = new ArrayList<>();
		candidates.add(localExe().toString());
		candidates.add("ffmpeg");
		if (!isWindows()) candidates.addAll(List.of("/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg", "/opt/homebrew/bin/ffmpeg", "/snap/bin/ffmpeg"));
		for (String c : candidates) {
			if (works(c)) {
				path = c;
				break;
			}
		}
		checked = true;
		V1nToolsClient.LOGGER.info("V1nVisuals: ffmpeg {}", path != null ? path : "не найден");
	}

	private static boolean works(String exe) {
		try {
			Process p = new ProcessBuilder(exe, "-hide_banner", "-version").redirectErrorStream(true).start();
			p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
			return p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0;
		} catch (Exception e) {
			return false;
		}
	}

	public static boolean available() { return path != null; }

	public static boolean checked() { return checked; }

	public static String path() { return path; }

	public static String downloadStatus() { return download; }

	public static String missingText() {
		if (!checked) return "Ищу ffmpeg…";
		return isWindows() ? "Нет ffmpeg — нажми «Скачать ffmpeg» в Z → Записи"
				: "Нет ffmpeg — установи: sudo apt install ffmpeg";
	}

	/** Запустить ffmpeg с аргументами и дождаться. */
	public static boolean run(List<String> args, int timeoutSec) {
		if (path == null) return false;
		try {
			List<String> cmd = new ArrayList<>();
			cmd.add(path);
			cmd.addAll(List.of("-hide_banner", "-loglevel", "error", "-y"));
			cmd.addAll(args);
			Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
			String log = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return false;
			}
			if (p.exitValue() != 0) V1nToolsClient.LOGGER.warn("V1nVisuals ffmpeg: {}", log);
			return p.exitValue() == 0;
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("V1nVisuals: ffmpeg не запустился", e);
			return false;
		}
	}

	/** Вывод ffmpeg целиком (нужен, чтобы узнать список звуковых устройств). */
	static String output(List<String> args) {
		if (path == null) return "";
		try {
			List<String> cmd = new ArrayList<>();
			cmd.add(path);
			cmd.addAll(args);
			Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			p.waitFor(10, TimeUnit.SECONDS);
			return out;
		} catch (Exception e) {
			return "";
		}
	}

	/** Только Windows: скачать готовый ffmpeg с GitHub (сборка BtbN) в папку config/v1nvisuals/ffmpeg. */
	public static void downloadWindows() {
		if (download != null || !isWindows()) return;
		download = "Скачиваю ffmpeg…";
		Thread t = new Thread(() -> {
			try {
				Files.createDirectories(localDir());
				HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS)
						.connectTimeout(Duration.ofSeconds(15)).build();
				HttpResponse<InputStream> resp = http.send(HttpRequest.newBuilder(URI.create(WIN_URL)).GET().build(),
						HttpResponse.BodyHandlers.ofInputStream());
				if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
				long total = resp.headers().firstValueAsLong("content-length").orElse(-1);
				Path tmp = localDir().resolve("ffmpeg.exe.part");
				boolean found = false;
				try (CountingStream in = new CountingStream(resp.body(), total); ZipInputStream zip = new ZipInputStream(in)) {
					ZipEntry e;
					while ((e = zip.getNextEntry()) != null) {
						if (e.getName().toLowerCase(Locale.ROOT).endsWith("/bin/ffmpeg.exe")) {
							Files.copy(zip, tmp, StandardCopyOption.REPLACE_EXISTING);
							found = true;
							break;
						}
					}
				}
				if (!found) throw new IllegalStateException("в архиве нет ffmpeg.exe");
				Files.move(tmp, localExe(), StandardCopyOption.REPLACE_EXISTING);
				detect();
				if (path != null) AudioSource.detect();
				download = path != null ? null : "ffmpeg скачан, но не запускается";
			} catch (Exception e) {
				V1nToolsClient.LOGGER.warn("V1nVisuals: ffmpeg не скачался", e);
				download = "Не скачалось: " + e.getMessage();
			}
		}, "V1nVisuals ffmpeg download");
		t.setDaemon(true);
		t.start();
	}

	/** Поток, который считает скачанные байты для полоски прогресса. */
	private static final class CountingStream extends java.io.FilterInputStream {
		private final long total;
		private long done;

		CountingStream(InputStream in, long total) {
			super(in);
			this.total = total;
		}

		private void add(long n) {
			if (n <= 0) return;
			done += n;
			download = total > 0
					? "Скачиваю ffmpeg… " + (done * 100 / total) + "%"
					: "Скачиваю ffmpeg… " + (done >> 20) + " МБ";
		}

		@Override public int read() throws java.io.IOException { int b = super.read(); if (b >= 0) add(1); return b; }
		@Override public int read(byte[] b, int off, int len) throws java.io.IOException { int n = super.read(b, off, len); add(n); return n; }
	}
}
