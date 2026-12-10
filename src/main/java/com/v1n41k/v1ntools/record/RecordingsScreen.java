package com.v1n41k.v1ntools.record;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** «Записи»: все сохранённые видео (F8 и повторы F9). Открыть, показать в папке, удалить. */
public class RecordingsScreen extends Screen {
	private static final int ACCENT = 0xFF8A9BEA, TEXT = 0xFFF1F1F4, DIM = 0xFF8C8C9A, FAINT = 0xFF5C5C68;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy  HH:mm").withZone(ZoneId.systemDefault());
	private static final int ROW = 26;

	private final Screen parent;
	private List<Path> files = List.of();
	private long lastScan;
	private int scroll;
	private int mouseX, mouseY;
	private Path confirmDelete;

	private record Btn(int x, int y, int w, int h, Runnable action) {}
	private final List<Btn> buttons = new ArrayList<>();

	public RecordingsScreen(Screen parent) {
		super(Text.literal("Записи"));
		this.parent = parent;
	}

	private int panelW() { return Math.min(420, width - 24); }
	private int left() { return (width - panelW()) / 2; }

	private void scan() {
		lastScan = System.currentTimeMillis();
		Path dir = Recorder.recordingsDir();
		if (!Files.isDirectory(dir)) { files = List.of(); return; }
		try (Stream<Path> s = Files.list(dir)) {
			files = s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".mp4"))
					.sorted(Comparator.comparingLong(RecordingsScreen::modified).reversed()).toList();
		} catch (IOException e) {
			files = List.of();
		}
	}

	private static long modified(Path p) {
		try { return Files.getLastModifiedTime(p).toMillis(); } catch (IOException e) { return 0; }
	}

	private static long size(Path p) {
		try { return Files.size(p); } catch (IOException e) { return 0; }
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		mouseX = mx;
		mouseY = my;
		buttons.clear();
		if (System.currentTimeMillis() - lastScan > 1500) scan();

		int W = panelW(), x = left();
		ctx.drawText(textRenderer, "Записи", x, 18, TEXT, false);
		ctx.drawText(textRenderer, "F8 — запись,  F9 — последние " + Config.INSTANCE.rec.replaySeconds + " сек", x + 46, 18, FAINT, false);

		// строка состояния
		int y = 34;
		String status;
		int statusColor = DIM;
		if (!FFmpeg.available()) {
			String dl = FFmpeg.downloadStatus();
			status = dl != null ? dl : FFmpeg.missingText();
			statusColor = 0xFFFFC266;
			if (FFmpeg.isWindows() && dl == null && FFmpeg.checked()) {
				button(ctx, "Скачать ffmpeg", x + W - 100, y - 3, 100, 16, FFmpeg::downloadWindows);
			}
		} else if (Recorder.isRecording()) {
			long s = Recorder.recordingMillis() / 1000;
			status = String.format("● Идёт запись %d:%02d — F8, чтобы закончить", s / 60, s % 60);
			statusColor = 0xFFFF6B6B;
		} else {
			status = Config.INSTANCE.rec.enabled ? "Повтор F9 работает. " + Recorder.audioNote() : "Повтор F9 выключен (Z → Запись экрана)";
		}
		ctx.drawText(textRenderer, textRenderer.trimToWidth(status, W - 160), x, y, statusColor, false);

		int top = 52, bottom = height - 40;
		int rows = Math.max(1, (bottom - top) / ROW);
		scroll = MathHelper.clamp(scroll, 0, Math.max(0, files.size() - rows));
		if (files.isEmpty()) {
			ctx.drawText(textRenderer, "Пока пусто. Зайди в мир и нажми F8 или F9.", x, top + 6, DIM, false);
		}
		for (int i = scroll; i < Math.min(files.size(), scroll + rows); i++) {
			Path f = files.get(i);
			int ry = top + (i - scroll) * ROW;
			Render2D.rect(ctx, x, ry, W, ROW - 3, 5, 0xFF1A1A21);
			String file = f.getFileName().toString().replace(".mp4", "");
			String name = file.replaceFirst("_\\d{4}-\\d{2}-\\d{2}_.*$", "").replace('_', ' ');
			boolean replay = name.startsWith("Повтор");
			Render2D.rect(ctx, x + 6, ry + 8, 6, 6, 3, replay ? 0xFFFFD36B : ACCENT);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(name, W - 210), x + 18, ry + 4, TEXT, false);
			String meta = DATE.format(Instant.ofEpochMilli(modified(f))) + "   " + String.format("%.1f МБ", size(f) / 1048576.0);
			ctx.drawText(textRenderer, meta, x + 18, ry + 13, DIM, false);

			final Path ff = f;
			int bx = x + W - 4;
			if (ff.equals(confirmDelete)) {
				bx -= 64;
				button(ctx, "Удалить?", bx, ry + 3, 60, ROW - 9, () -> {
					try { Files.deleteIfExists(ff); } catch (IOException ignored) {}
					confirmDelete = null;
					scan();
				});
			} else {
				bx -= 22;
				button(ctx, "✕", bx, ry + 3, 20, ROW - 9, () -> confirmDelete = ff);
			}
			bx -= 62;
			button(ctx, "В папке", bx, ry + 3, 58, ROW - 9, () -> Util.getOperatingSystem().open(ff.getParent()));
			bx -= 62;
			button(ctx, "▶ Смотреть", bx, ry + 3, 58, ROW - 9, () -> Util.getOperatingSystem().open(ff));
		}

		int bw = (W - 12) / 3;
		button(ctx, "Папка видео", x, height - 32, bw, 18, () -> {
			try { Files.createDirectories(Recorder.recordingsDir()); } catch (IOException ignored) {}
			Util.getOperatingSystem().open(Recorder.recordingsDir());
		});
		button(ctx, "Скриншоты", x + bw + 6, height - 32, bw, 18, () -> {
			try { Files.createDirectories(CleanShot.dir()); } catch (IOException ignored) {}
			Util.getOperatingSystem().open(CleanShot.dir());
		});
		button(ctx, "Назад", x + 2 * (bw + 6), height - 32, bw, 18, this::close);
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		super.renderBackground(ctx, mx, my, delta);
		Render2D.outline(ctx, left() - 12, 8, panelW() + 24, height - 16, 8, 0x22FFFFFF, 0xF0121217);
	}

	private void button(DrawContext ctx, String label, int x, int y, int w, int h, Runnable action) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, h);
		Render2D.rect(ctx, x, y, w, h, 4, hover ? 0xFF2C2C38 : 0xFF23232C);
		String t = textRenderer.trimToWidth(label, w - 4);
		ctx.drawText(textRenderer, t, x + (w - textRenderer.getWidth(t)) / 2, y + (h - 8) / 2 + 1, TEXT, false);
		buttons.add(new Btn(x, y, w, h, action));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			for (Btn b : new ArrayList<>(buttons)) {
				if (Render2D.inside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h())) {
					ClickableWidget.playClickSound(client.getSoundManager());
					b.action().run();
					return true;
				}
			}
			confirmDelete = null;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		scroll += vertical > 0 ? -1 : 1;
		return true;
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
