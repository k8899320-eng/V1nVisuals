package com.v1n41k.v1ntools.record;

import com.v1n41k.v1ntools.Config;
import net.minecraft.util.Util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Откуда брать звук для видео — «всё, что слышно на компьютере».
 * Linux: монитор звуковой карты через PulseAudio/PipeWire.
 * Windows: устройство «Стерео микшер» (его иногда нужно включить в настройках звука).
 */
final class AudioSource {
	private static volatile List<String> args = List.of();
	private static volatile String note = "Звук: ищу устройство…";

	private AudioSource() {}

	static List<String> inputArgs() { return args; }

	static String note() { return note; }

	static void detect() {
		String forced = Config.INSTANCE.rec.audioDevice;
		Util.OperatingSystem os = Util.getOperatingSystem();
		if (os == Util.OperatingSystem.LINUX) {
			String sink = forced != null && !forced.isBlank() ? forced : linuxMonitor();
			if (sink != null) {
				args = List.of("-thread_queue_size", "1024", "-f", "pulse", "-i", sink);
				note = "Звук: записывается";
			} else {
				note = "Звук: не найден (нет pactl)";
			}
		} else if (os == Util.OperatingSystem.WINDOWS) {
			String dev = forced != null && !forced.isBlank() ? forced : windowsLoopback();
			if (dev != null) {
				args = List.of("-thread_queue_size", "1024", "-f", "dshow", "-i", "audio=" + dev);
				note = "Звук: " + dev;
			} else {
				note = "Звук: включи «Стерео микшер» в настройках звука Windows";
			}
		} else {
			note = "Звук на этой системе пока не записывается";
		}
	}

	private static String linuxMonitor() {
		try {
			Process p = new ProcessBuilder("pactl", "get-default-sink").redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
			if (p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0 && !out.isEmpty() && !out.contains(" ")) {
				return out + ".monitor";
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	private static final Pattern DSHOW = Pattern.compile("\"([^\"]+)\"\\s*\\(audio\\)");

	private static String windowsLoopback() {
		String out = FFmpeg.output(List.of("-hide_banner", "-list_devices", "true", "-f", "dshow", "-i", "dummy"));
		List<String> devices = new ArrayList<>();
		Matcher m = DSHOW.matcher(out);
		while (m.find()) devices.add(m.group(1));
		String[] keys = {"stereo mix", "стерео микшер", "what u hear", "wave out", "loopback", "cable output"};
		for (String d : devices) {
			String l = d.toLowerCase(Locale.ROOT);
			for (String k : keys) if (l.contains(k)) return d;
		}
		return null;
	}
}
