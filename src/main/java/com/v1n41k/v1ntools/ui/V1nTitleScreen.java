package com.v1n41k.v1ntools.ui;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Своё главное меню вместо ванильного: панорама, тёмная панель слева, кнопки в стиле мода. */
public class V1nTitleScreen extends Screen {
	private static final int ACCENT = 0xFF8A9BEA;
	private static final int TEXT = 0xFFF1F1F4;
	private static final int TEXT_DIM = 0xFF8C8C9A;

	private static final int BTN_W = 190;
	// размеры подстраиваются под высоту окна (см. layout())
	private int btnH = 24, btnGap = 6, logoScale = 3, headerH = 74;

	private record Entry(String label, Runnable action) {}

	private final List<Entry> entries;
	private final long openStart = System.nanoTime();
	private long lastFrame = System.nanoTime();
	private final Map<Integer, Float> hover = new HashMap<>();
	private int mouseX, mouseY;

	public V1nTitleScreen() {
		super(Text.literal("V1nVisuals"));
		entries = List.of(
				new Entry("Одиночная игра", () -> client.setScreen(new SelectWorldScreen(this))),
				new Entry("Сетевая игра", () -> client.setScreen(new MultiplayerScreen(this))),
				new Entry("Скины и косметика", () -> client.setScreen(new com.v1n41k.v1ntools.skin.SkinScreen(this))),
				new Entry("Друзья и чат", () -> client.setScreen(new com.v1n41k.v1ntools.social.FriendsScreen(this))),
				new Entry("Записи", () -> client.setScreen(new com.v1n41k.v1ntools.record.RecordingsScreen(this))),
				new Entry("Настройки", () -> client.setScreen(new OptionsScreen(this, client.options))),
				new Entry("Выход", () -> client.scheduleStop())
		);
	}

	/**
	 * Раскладка: логотип + подпись + кнопки центрируются по высоте целиком,
	 * а если окно низкое — кнопки и логотип становятся компактнее, чтобы всё влезло.
	 */
	private void layout() {
		int n = entries.size();
		logoScale = height < 250 ? 2 : 3;
		headerH = logoScale == 3 ? 74 : 54;
		int free = height - headerH - 16;
		btnGap = free < n * 26 ? 3 : 6;
		btnH = Math.max(16, Math.min(24, free / n - btnGap));
	}

	private int buttonsTop() {
		layout();
		int block = headerH + entries.size() * (btnH + btnGap) - btnGap;
		return Math.max(headerH + 6, (height - block) / 2 + headerH);
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		mouseX = mx;
		mouseY = my;
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		float appear = Render2D.easeOut((now - openStart) / 450e6f);

		// Тёмная панель слева с плавным переходом в прозрачность
		int panelW = 300;
		int steps = 30;
		for (int i = 0; i < steps; i++) {
			float t = i / (float) steps;
			int a = (int) (0xD8 * (1f - t * t) * appear);
			int x1 = panelW * i / steps, x2 = panelW * (i + 1) / steps;
			ctx.fill(x1, 0, x2, height, (a << 24) | 0x0C0C10);
		}

		int left = 40 - Math.round((1f - appear) * 20);
		int top = buttonsTop();

		// Логотип
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(left, top - headerH);
		m.scale(logoScale, logoScale);
		ctx.drawText(textRenderer, "V1n", 0, 0, Render2D.fade(TEXT, appear), true);
		ctx.drawText(textRenderer, "Visuals", textRenderer.getWidth("V1n"), 0, Render2D.fade(ACCENT, appear), true);
		m.popMatrix();
		ctx.drawText(textRenderer, "Minecraft 1.21.11 · Fabric", left + 1, top - headerH + logoScale * 8 + 6, Render2D.fade(TEXT_DIM, appear), false);
		ctx.fill(left, top - 12, left + 40, top - 11, Render2D.fade(ACCENT, appear));

		// Кнопки
		for (int i = 0; i < entries.size(); i++) {
			Entry e = entries.get(i);
			int y = top + i * (btnH + btnGap);
			// кнопки выезжают по очереди
			float a = Render2D.easeOut(((now - openStart) / 1e6f - 120 - i * 60) / 300f);
			int x = left - Math.round((1f - a) * 24);
			boolean over = Render2D.inside(mx, my, x, y, BTN_W, btnH);
			float h = animate(i, over ? 1f : 0f, dt);

			int bg = Render2D.mix(0xB01A1A21, 0xE0262634, h);
			Render2D.rect(ctx, x, y, BTN_W, btnH, 6, Render2D.fade(bg, a));
			Render2D.rect(ctx, x, y + 6, 2 + Math.round(h * 1), btnH - 12, 1, Render2D.fade(ACCENT, a * (0.35f + 0.65f * h)));
			int tx = x + 14 + Math.round(h * 4);
			ctx.drawText(textRenderer, e.label(), tx, y + (btnH - 8) / 2,
					Render2D.fade(Render2D.mix(0xFFD8D8E0, 0xFFFFFFFF, h), a), false);
		}

		// значок непрочитанных у «Друзья и чат»
		int unread = com.v1n41k.v1ntools.social.SocialService.totalUnread()
				+ com.v1n41k.v1ntools.social.SocialService.incoming().size();
		if (unread > 0) {
			int y = top + 3 * (btnH + btnGap);
			String u = unread > 9 ? "9+" : String.valueOf(unread);
			int uw = textRenderer.getWidth(u) + 8;
			Render2D.rect(ctx, left + BTN_W - uw - 8, y + (btnH - 12) / 2, uw, 12, 6, ACCENT);
			ctx.drawText(textRenderer, u, left + BTN_W - uw - 4, y + (btnH - 12) / 2 + 2, 0xFF0A0B10, false);
		}
		com.v1n41k.v1ntools.module.Modules.SOCIAL.renderHud(ctx);

		String by = "by V1n41k";
		ctx.drawText(textRenderer, by, width - textRenderer.getWidth(by) - 8, height - 14, Render2D.fade(TEXT_DIM, appear), false);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			int left = 40, top = buttonsTop();
			for (int i = 0; i < entries.size(); i++) {
				int y = top + i * (btnH + btnGap);
				if (Render2D.inside(mouseX, mouseY, left, y, BTN_W, btnH)) {
					ClickableWidget.playClickSound(client.getSoundManager());
					entries.get(i).action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	private float animate(int key, float target, float dt) {
		float v = hover.getOrDefault(key, 0f);
		v += (target - v) * Math.min(1f, dt * 14f);
		hover.put(key, v);
		return v;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}
}
