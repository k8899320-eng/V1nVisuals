package com.v1n41k.v1ntools.cinema;

import com.v1n41k.v1ntools.record.FFmpeg;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Демо-режим: выбрать сцены и запустить автосъёмку. */
public class DemoScreen extends Screen {
	private static final int TEXT = 0xFFF1F1F4, DIM = 0xFF8C8C9A, FAINT = 0xFF5C5C68, ACCENT = 0xFF8A9BEA;
	private final Screen parent;
	private final List<DemoDirector.Scene> scenes = DemoDirector.allScenes();
	private final Set<String> off = new HashSet<>();
	private String error;
	private int mouseX, mouseY;

	private record Btn(int x, int y, int w, int h, Runnable action) {}
	private final List<Btn> buttons = new ArrayList<>();

	public DemoScreen(Screen parent) {
		super(Text.literal("Демо-режим"));
		this.parent = parent;
	}

	private int panelW() { return Math.min(360, width - 24); }
	private int left() { return (width - panelW()) / 2; }

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		mouseX = mx;
		mouseY = my;
		buttons.clear();
		int x = left(), w = panelW();
		int y = 16;
		ctx.drawText(textRenderer, "Демо-режим: мод сам снимет ролик", x, y, TEXT, false);
		y += 14;
		String[] help = {
				"1. Создай новый мир: Креатив, читы ВКЛ.",
				"2. Встань на красивом открытом месте и смотри вдаль.",
				"3. Нажми «Снять». Мышь и клавиатуру не трогай,",
				"   окно игры не сворачивай. F6 — остановить.",
				"Каждая сцена — отдельное видео в Z → Записи.",
				"«Обычный вид» — без полос и затемнения, с интерфейсом."
		};
		for (String h : help) {
			ctx.drawText(textRenderer, h, x, y, DIM, false);
			y += 10;
		}
		y += 6;

		int col = (w - 6) / 2;
		for (int i = 0; i < scenes.size(); i++) {
			DemoDirector.Scene s = scenes.get(i);
			int cx = x + (i % 2) * (col + 6), cy = y + (i / 2) * 18;
			boolean on = !off.contains(s.id());
			boolean hover = Render2D.inside(mouseX, mouseY, cx, cy, col, 16);
			Render2D.rect(ctx, cx, cy, col, 16, 4, hover ? 0xFF22222C : 0xFF1A1A21);
			Render2D.rect(ctx, cx + 4, cy + 4, 8, 8, 2, on ? ACCENT : 0xFF34343F);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(s.title(), col - 20), cx + 16, cy + 4, on ? TEXT : FAINT, false);
			buttons.add(new Btn(cx, cy, col, 16, () -> { if (!off.remove(s.id())) off.add(s.id()); }));
		}
		y += ((scenes.size() + 1) / 2) * 18 + 6;

		int count = scenes.size() - off.size();
		ctx.drawText(textRenderer, "Сцен: " + count + "  (~" + Math.max(1, count * 9 / 60) + " мин)", x, y, FAINT, false);
		if (!FFmpeg.available()) {
			ctx.drawText(textRenderer, FFmpeg.missingText(), x, y + 11, 0xFFFFC266, false);
		}
		if (error != null) ctx.drawText(textRenderer, error, x, y + 22, 0xFFFF6B6B, false);

		int by = height - 32;
		int bw = (w - 12) / 3;
		button(ctx, "▶ Снять (обычный вид)", x, by - 22, w, 18, () -> start(true));
		button(ctx, "▶ Снять (кино)", x, by, bw * 2 + 6, 18, () -> start(false));
		button(ctx, "Назад", x + bw * 2 + 12, by, bw, 18, this::close);
	}

	private void start(boolean plain) {
		List<DemoDirector.Scene> chosen = new ArrayList<>();
		for (DemoDirector.Scene s : scenes) if (!off.contains(s.id())) chosen.add(s);
		error = DemoDirector.start(chosen, plain);
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		super.renderBackground(ctx, mx, my, delta);
		Render2D.outline(ctx, left() - 12, 8, panelW() + 24, height - 16, 8, 0x22FFFFFF, 0xF0121217);
	}

	private void button(DrawContext ctx, String label, int x, int y, int w, int h, Runnable action) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, h);
		Render2D.rect(ctx, x, y, w, h, 4, hover ? 0xFF2C2C38 : 0xFF23232C);
		ctx.drawText(textRenderer, label, x + (w - textRenderer.getWidth(label)) / 2, y + (h - 8) / 2 + 1, TEXT, false);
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
		}
		return super.mouseClicked(click, doubled);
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
