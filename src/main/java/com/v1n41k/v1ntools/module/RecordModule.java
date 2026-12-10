package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.record.FFmpeg;
import com.v1n41k.v1ntools.record.Recorder;
import com.v1n41k.v1ntools.record.RecordingsScreen;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * Запись экрана: F8 — начать/закончить, F9 — сохранить последние секунды (повтор).
 * Вкл/выкл модуля = фоновый повтор. Записывать на F8 можно и с выключенным повтором.
 */
public class RecordModule extends Module {
	public static KeyBinding RECORD_KEY, REPLAY_KEY;
	private static final String[] QUALITY = {"Как экран", "Половина", "Четверть"};
	private static final String[] FPS = {"30", "60"};

	private final List<Setting> settings;

	public RecordModule() {
		super("Запись экрана", "F8 — запись, F9 — повтор 30 сек", Category.UTIL);
		settings = List.of(
				new Setting.Action("Открыть записи", null, () -> true, () -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.setScreen(new RecordingsScreen(mc.currentScreen));
				}),
				new Setting.Slider("Длина повтора (F9)", 10, 120, 5, () -> c().replaySeconds, v -> c().replaySeconds = v, v -> v + " сек"),
				new Setting.Choice("Размер видео", QUALITY, () -> c().quality, v -> { c().quality = v; Recorder.restart(); }),
				new Setting.Choice("Кадров в секунду", FPS, () -> c().fps >= 60 ? 1 : 0, v -> { c().fps = v == 1 ? 60 : 30; Recorder.restart(); }),
				new Setting.Toggle("Звук игры", () -> c().audio, v -> { c().audio = v; Recorder.restart(); }),
				new Setting.Toggle("Водяной знак V1nVisuals в видео", () -> c().watermark, v -> { c().watermark = v; Recorder.restart(); }),
				new Setting.Toggle("Ник в водяном знаке", () -> c().watermarkNick, v -> { c().watermarkNick = v; Recorder.restart(); }),
				new Setting.Toggle("Значок REC на экране", () -> c().showIndicator, v -> c().showIndicator = v),
				new Setting.Action("Найти звук заново", null, FFmpeg::available, Recorder::redetectAudio)
		);
	}

	private static Config.RecordSettings c() { return Config.INSTANCE.rec; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		List<String> l = new ArrayList<>();
		l.add("F8 — начать / закончить запись. F9 — сохранить");
		l.add("последние " + c().replaySeconds + " сек (если модуль включён).");
		l.add(FFmpeg.available() ? "ffmpeg найден. " + (Recorder.isBuffering() ? Recorder.audioNote() : "") : FFmpeg.missingText());
		return l;
	}

	@Override
	public void tick(MinecraftClient mc) {
		while (RECORD_KEY != null && RECORD_KEY.wasPressed()) Recorder.toggleRecording();
		while (REPLAY_KEY != null && REPLAY_KEY.wasPressed()) Recorder.saveReplay();
		Recorder.tick(mc);
		com.v1n41k.v1ntools.record.CleanShot.tick(mc);
	}

	/** Значок записи и всплывающие подсказки в правом верхнем углу. */
	public void renderHud(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (com.v1n41k.v1ntools.cinema.DemoDirector.running()) return; // в демо-ролике значков не надо
		int sw = ctx.getScaledWindowWidth();
		int y = 6;
		if (Recorder.isRecording() && c().showIndicator) {
			long s = Recorder.recordingMillis() / 1000;
			String t = String.format("REC %d:%02d", s / 60, s % 60);
			int w = mc.textRenderer.getWidth(t) + 20;
			int x = sw - w - 6;
			Render2D.rect(ctx, x, y, w, 14, 4, 0xB0101014);
			boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
			Render2D.rect(ctx, x + 5, y + 4, 6, 6, 3, blink ? 0xFFFF4040 : 0xFF802020);
			ctx.drawText(mc.textRenderer, t, x + 15, y + 3, 0xFFF1F1F4, false);
			y += 18;
		}
		String toast = Recorder.toast();
		if (toast != null) {
			int w = mc.textRenderer.getWidth(toast) + 12;
			int x = sw - w - 6;
			Render2D.rect(ctx, x, y, w, 14, 4, 0xC0101014);
			ctx.drawText(mc.textRenderer, toast, x + 6, y + 3, 0xFFD4D9FF, false);
		}
	}
}
