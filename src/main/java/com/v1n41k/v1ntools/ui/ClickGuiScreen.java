package com.v1n41k.v1ntools.ui;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.module.Module;
import com.v1n41k.v1ntools.module.Modules;
import com.v1n41k.v1ntools.module.Setting;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Главное меню (клавиша Z): тёмное окно, категории слева, функции карточками.
 * ЛКМ по карточке — вкл/выкл, ПКМ — настройки функции.
 */
public class ClickGuiScreen extends Screen {
	// --- размеры ---
	private static final int W = 380, H = 244, SIDE = 104, R = 8;
	private static final int CARD_H = 46, GAP = 6;

	// --- цвета (ARGB) ---
	private static final int BG = 0xF0121217;
	private static final int SIDEBAR = 0xFF0D0D11;
	private static final int BORDER = 0x22FFFFFF;
	private static final int CARD = 0xFF1A1A21;
	private static final int CARD_HOVER = 0xFF202029;
	private static final int ACCENT = 0xFF8A9BEA;
	private static final int TEXT = 0xFFF1F1F4;
	private static final int TEXT_DIM = 0xFF8C8C9A;
	private static final int TEXT_FAINT = 0xFF5C5C68;
	private static final int TRACK_OFF = 0xFF34343F;
	private static final int BUTTON = 0xFF23232C;
	private static final int BUTTON_HOVER = 0xFF2C2C38;

	private static final Module.Category[] CATS = {null, Module.Category.VISUAL, Module.Category.UTIL, Module.Category.HUD};

	// --- состояние ---
	private Module.Category category = null;
	private Module opened = null;

	private final long openStart = System.nanoTime();
	private long closeStart = -1;
	private long viewStart = System.nanoTime();
	private int viewDir = 1;
	private long lastFrame = System.nanoTime();

	private final Map<Object, Float> anim = new HashMap<>();
	private int mouseX, mouseY;

	private Setting.Slider dragging;
	/** Ждём нажатия клавиши для этой настройки. */
	private Setting.Bind listening;
	private float dragX, dragW;

	// Зоны клика, собираются при отрисовке
	private record Hit(Object target, float x, float y, float w, float h, Kind kind) {}
	private enum Kind { BIND, LINK, CATEGORY, CARD, BACK, HEADER_TOGGLE, TOGGLE, SLIDER, ACTION, CHOICE }
	private final List<Hit> hits = new ArrayList<>();

	private float alpha = 1f;
	private float fit = 1f;

	// прокрутка содержимого
	private float scroll, scrollTarget, maxScroll;
	private int viewTop, viewBottom;

	public ClickGuiScreen() {
		super(Text.literal("V1nVisuals"));
	}

	// =================================================================== render

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		// Если окно игры маленькое — всё меню уменьшается, чтобы влезть целиком.
		fit = Math.min(1f, Math.min((width - 12) / (float) W, (height - 12) / (float) H));
		float cxw = width / 2f, cyw = height / 2f;
		this.mouseX = Math.round(cxw + (mx - cxw) / fit);
		this.mouseY = Math.round(cyw + (my - cyw) / fit);

		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;

		float open = Render2D.easeOut((now - openStart) / 180e6f);
		if (closeStart >= 0) {
			float c = (now - closeStart) / 130e6f;
			open = Math.min(open, 1f - Render2D.easeOut(c));
			if (c >= 1f) {
				client.setScreen(null);
				return;
			}
		}
		alpha = open;
		if (alpha < 0.02f) return;

		int wx = (width - W) / 2, wy = (height - H) / 2;
		float scale = (0.94f + 0.06f * open) * fit;

		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(wx + W / 2f, wy + H / 2f);
		m.scale(scale, scale);
		m.translate(-(wx + W / 2f), -(wy + H / 2f));

		hits.clear();

		// окно
		Render2D.outline(ctx, wx, wy, W, H, R, c(BORDER), c(BG));
		// сайдбар
		Render2D.rect(ctx, wx + 1, wy + 1, SIDE, H - 2, R - 1, c(SIDEBAR));
		ctx.fill(wx + SIDE - 6, wy + 1, wx + SIDE + 1, wy + H - 1, c(SIDEBAR));
		ctx.fill(wx + SIDE + 1, wy + 1, wx + SIDE + 2, wy + H - 1, c(BORDER));

		drawSidebar(ctx, wx, wy, dt);

		// содержимое с анимацией смены вида
		float view = Render2D.easeOut((now - viewStart) / 160e6f);
		float savedAlpha = alpha;
		alpha *= view;
		int shift = Math.round((1f - view) * 10f * viewDir);

		int cx = wx + SIDE + 14 + shift, cy = wy + 12;
		int cw = W - SIDE - 28;
		scroll += (scrollTarget - scroll) * Math.min(1f, dt * 16f);
		viewTop = wy + 8;
		viewBottom = wy + H - 8;
		ctx.enableScissor(wx + SIDE + 2, viewTop, wx + W - 2, viewBottom);
		int contentBottom = opened == null
				? drawGrid(ctx, cx, cy - Math.round(scroll), cw, dt)
				: drawSettings(ctx, cx, cy - Math.round(scroll), cw, dt);
		ctx.disableScissor();
		maxScroll = Math.max(0, contentBottom + Math.round(scroll) - viewBottom + 6);
		if (maxScroll > 0) {
			// полоска прокрутки
			float trackH = viewBottom - viewTop;
			float barH = Math.max(16, trackH * trackH / (trackH + maxScroll));
			float barY = viewTop + (trackH - barH) * (scroll / maxScroll);
			Render2D.rect(ctx, wx + W - 6, barY, 3, barH, 1, c(0x50FFFFFF));
		}
		alpha = savedAlpha;

		m.popMatrix();

		if (dragging != null) applySlider(mouseX);
	}

	private void drawSidebar(DrawContext ctx, int wx, int wy, float dt) {
		TextRenderer tr = textRenderer;
		int x = wx + 14;
		text(ctx, "V1n", x, wy + 14, TEXT);
		text(ctx, "Visuals", x + tr.getWidth("V1n"), wy + 14, ACCENT);
		text(ctx, "by V1n41k", x, wy + 26, TEXT_FAINT);
		ctx.fill(wx + 10, wy + 42, wx + SIDE - 10, wy + 43, c(BORDER));

		int y = wy + 52;
		for (Module.Category cat : CATS) {
			boolean sel = cat == category;
			float bx = wx + 8, bw = SIDE - 16, bh = 20;
			boolean hover = Render2D.inside(mouseX, mouseY, bx, y, bw, bh);
			float a = animate("cat:" + cat, sel ? 1f : 0f, dt, 16f);

			if (a > 0.01f) {
				Render2D.rect(ctx, bx, y, bw, bh, 5, c(Render2D.fade(0xFF1D1D26, a)));
				Render2D.rect(ctx, bx, y + 5, 2, 10, 1, c(Render2D.fade(ACCENT, a)));
			} else if (hover) {
				Render2D.rect(ctx, bx, y, bw, bh, 5, c(0xFF16161C));
			}
			String name = cat == null ? "Все" : cat.title;
			text(ctx, name, (int) bx + 10, y + 6, sel ? TEXT : hover ? 0xFFBDBDC8 : TEXT_DIM);
			hits.add(new Hit(cat == null ? "ALL" : cat, bx, y, bw, bh, Kind.CATEGORY));
			y += 23;
		}

		// отдельные экраны: друзья и записи
		ctx.fill(wx + 10, y + 2, wx + SIDE - 10, y + 3, c(BORDER));
		y += 8;
		int unread = com.v1n41k.v1ntools.social.SocialService.totalUnread()
				+ com.v1n41k.v1ntools.social.SocialService.incoming().size();
		String[] names = {"Друзья и чат", "Записи"};
		Runnable[] actions = {
				() -> client.setScreen(new com.v1n41k.v1ntools.social.FriendsScreen(this)),
				() -> client.setScreen(new com.v1n41k.v1ntools.record.RecordingsScreen(this))};
		for (int i = 0; i < names.length; i++) {
			float bx = wx + 8, bw = SIDE - 16, bh = 20;
			boolean hover = Render2D.inside(mouseX, mouseY, bx, y, bw, bh);
			if (hover) Render2D.rect(ctx, bx, y, bw, bh, 5, c(0xFF16161C));
			text(ctx, names[i], (int) bx + 10, y + 6, hover ? 0xFFBDBDC8 : TEXT_DIM);
			if (i == 0 && unread > 0) {
				String u = unread > 9 ? "9+" : String.valueOf(unread);
				int uw = textRenderer.getWidth(u) + 6;
				Render2D.rect(ctx, bx + bw - uw - 4, y + 5, uw, 10, 5, c(ACCENT));
				text(ctx, u, (int) (bx + bw - uw - 1), y + 6, 0xFF0A0B10);
			}
			if (i == 1 && com.v1n41k.v1ntools.record.Recorder.isRecording()) {
				Render2D.rect(ctx, bx + bw - 10, y + 7, 6, 6, 3, c(0xFFFF4040));
			}
			hits.add(new Hit(actions[i], bx, y, bw, bh, Kind.LINK));
			y += 23;
		}
		text(ctx, "Z — закрыть", wx + 14, wy + H - 16, TEXT_FAINT);
	}

	private int drawGrid(DrawContext ctx, int cx, int cy, int cw, float dt) {
		String title = category == null ? "Все функции" : category.title;
		text(ctx, title, cx, cy + 3, TEXT);
		String hint = "ЛКМ — вкл   ПКМ — настройки";
		text(ctx, hint, cx + cw - textRenderer.getWidth(hint), cy + 3, TEXT_FAINT);

		int cardW = (cw - GAP) / 2;
		int i = 0;
		for (Module mod : Modules.ALL) {
			if (category != null && mod.category != category) continue;
			int col = i % 2, row = i / 2;
			int x = cx + col * (cardW + GAP);
			int y = cy + 20 + row * (CARD_H + GAP);
			drawCard(ctx, mod, x, y, cardW, dt);
			i++;
		}
		if (i == 0) text(ctx, "Здесь пока пусто", cx, cy + 24, TEXT_DIM);
		int rows = (i + 1) / 2;
		return cy + 20 + rows * (CARD_H + GAP);
	}

	private void drawCard(DrawContext ctx, Module mod, int x, int y, int w, float dt) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, CARD_H);
		float h = animate("hover:" + mod.name, hover ? 1f : 0f, dt, 18f);
		float on = animate(mod, mod.isEnabled() ? 1f : 0f, dt, 14f);

		int fill = Render2D.mix(CARD, CARD_HOVER, h);
		fill = Render2D.mix(fill, 0xFF22243A, on * 0.6f);
		int border = Render2D.mix(0x14FFFFFF, Render2D.fade(ACCENT, 0.55f), on);
		Render2D.outline(ctx, x, y, w, CARD_H, 6, c(border), c(fill));

		text(ctx, mod.name, x + 10, y + 10, TEXT);
		String desc = textRenderer.trimToWidth(mod.description, w - 20);
		text(ctx, desc, x + 10, y + 26, TEXT_DIM);
		pill(ctx, x + w - 32, y + 9, on);

		hits.add(new Hit(mod, x, y, w, CARD_H, Kind.CARD));
	}

	private int drawSettings(DrawContext ctx, int cx, int cy, int cw, float dt) {
		Module mod = opened;

		// шапка: назад, имя, общий переключатель
		boolean backHover = Render2D.inside(mouseX, mouseY, cx, cy, 16, 16);
		Render2D.rect(ctx, cx, cy, 16, 16, 4, c(backHover ? BUTTON_HOVER : BUTTON));
		text(ctx, "‹", cx + 6, cy + 4, TEXT);
		hits.add(new Hit(null, cx, cy, 16, 16, Kind.BACK));

		text(ctx, mod.name, cx + 24, cy + 4, TEXT);
		float on = animate(mod, mod.isEnabled() ? 1f : 0f, dt, 14f);
		pill(ctx, cx + cw - 22, cy + 2, on);
		hits.add(new Hit(mod, cx + cw - 26, cy, 26, 16, Kind.HEADER_TOGGLE));

		text(ctx, textRenderer.trimToWidth(mod.description, cw), cx, cy + 22, TEXT_DIM);
		int y = cy + 36;

		List<String> info = mod.infoLines();
		if (!info.isEmpty()) {
			int ih = 8 + info.size() * 11;
			Render2D.rect(ctx, cx, y, cw, ih, 5, c(0xFF18181F));
			for (int i = 0; i < info.size(); i++) {
				text(ctx, textRenderer.trimToWidth(info.get(i), cw - 12), cx + 8, y + 5 + i * 11, i == 0 ? TEXT : TEXT_DIM);
			}
			y += ih + 6;
		}

		for (Setting s : mod.settings()) {
			switch (s) {
				case Setting.Toggle t -> {
					boolean hover = Render2D.inside(mouseX, mouseY, cx - 4, y, cw + 8, 20);
					if (hover) Render2D.rect(ctx, cx - 4, y, cw + 8, 20, 5, c(0xFF17171D));
					text(ctx, t.label(), cx, y + 6, 0xFFD4D4DC);
					pill(ctx, cx + cw - 22, y + 4, animate(t, t.get().get() ? 1f : 0f, dt, 14f));
					hits.add(new Hit(t, cx - 4, y, cw + 8, 20, Kind.TOGGLE));
					y += 21;
				}
				case Setting.Slider sl -> {
					int v = sl.get().getAsInt();
					text(ctx, sl.label(), cx, y + 4, 0xFFD4D4DC);
					String val = sl.format().apply(v);
					text(ctx, val, cx + cw - textRenderer.getWidth(val), y + 4, ACCENT);

					float tx = cx, tw = cw, ty = y + 18;
					float frac = (v - sl.min()) / (float) (sl.max() - sl.min());
					Render2D.rect(ctx, tx, ty, tw, 4, 2, c(TRACK_OFF));
					Render2D.rect(ctx, tx, ty, Math.max(4, tw * frac), 4, 2, c(ACCENT));
					float kx = tx + tw * frac - 4;
					boolean active = dragging == sl || Render2D.inside(mouseX, mouseY, kx - 2, ty - 5, 12, 14);
					Render2D.rect(ctx, kx, ty - 2, 8, 8, 4, c(active ? 0xFFFFFFFF : 0xFFE6E6EE));
					hits.add(new Hit(sl, tx - 4, y + 12, tw + 8, 16, Kind.SLIDER));
					if (dragging == sl) { dragX = tx; dragW = tw; }
					y += 30;
				}
				case Setting.Choice ch -> {
					text(ctx, ch.label(), cx, y + 6, 0xFFD4D4DC);
					String val = "‹ " + ch.current() + " ›";
					int bw = textRenderer.getWidth(val) + 14;
					int bx = cx + cw - bw;
					boolean hover = Render2D.inside(mouseX, mouseY, bx, y + 1, bw, 18);
					Render2D.rect(ctx, bx, y + 1, bw, 18, 5, c(hover ? BUTTON_HOVER : BUTTON));
					text(ctx, val, bx + 7, y + 6, ACCENT);
					hits.add(new Hit(ch, bx, y + 1, bw, 18, Kind.CHOICE));
					y += 22;
				}
				case Setting.Bind b -> {
					text(ctx, b.label(), cx, y + 6, 0xFFD4D4DC);
					net.minecraft.client.option.KeyBinding kb = b.key().get();
					String val = listening == b ? "Нажми клавишу…" : kb == null || kb.isUnbound() ? "Не назначена"
							: kb.getBoundKeyLocalizedText().getString();
					int bw = Math.max(70, textRenderer.getWidth(val) + 14);
					int bx = cx + cw - bw;
					boolean hover = Render2D.inside(mouseX, mouseY, bx, y + 1, bw, 18);
					Render2D.rect(ctx, bx, y + 1, bw, 18, 5, c(listening == b ? 0xFF2B3158 : hover ? BUTTON_HOVER : BUTTON));
					text(ctx, val, bx + (bw - textRenderer.getWidth(val)) / 2, y + 6, listening == b ? TEXT : ACCENT);
					hits.add(new Hit(b, bx, y + 1, bw, 18, Kind.BIND));
					y += 22;
				}
				case Setting.Action a -> {
					boolean active = a.active().get();
					boolean hover = active && Render2D.inside(mouseX, mouseY, cx, y + 2, cw, 18);
					Render2D.rect(ctx, cx, y + 2, cw, 18, 5, c(hover ? BUTTON_HOVER : BUTTON));
					String label = a.text();
					text(ctx, label, cx + (cw - textRenderer.getWidth(label)) / 2, y + 7, active ? TEXT : TEXT_FAINT);
					if (active) hits.add(new Hit(a, cx, y + 2, cw, 18, Kind.ACTION));
					y += 22;
				}
			}
		}
		return y;
	}

	/** Переключатель-«таблетка». t = 0 (выкл) .. 1 (вкл), анимированно. */
	private void pill(DrawContext ctx, float x, float y, float t) {
		Render2D.rect(ctx, x, y, 22, 12, 6, c(Render2D.mix(TRACK_OFF, ACCENT, t)));
		float kx = x + 2 + 10 * t;
		Render2D.rect(ctx, kx, y + 2, 8, 8, 4, c(0xFFFFFFFF));
	}

	// =================================================================== input

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (closeStart >= 0) return true;
		int button = click.button();
		if (listening != null) {
			// назначаем кнопку мыши (кроме ЛКМ — ею нажимают на саму кнопку)
			if (button != 0) bindKey(net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(button));
			else listening = null;
			return true;
		}
		// последний добавленный — сверху, ищем с конца
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (!Render2D.inside(mouseX, mouseY, h.x(), h.y(), h.w(), h.h())) continue;
			boolean inContent = h.kind() != Kind.CATEGORY && h.kind() != Kind.LINK;
			if (inContent && (mouseY < viewTop || mouseY > viewBottom)) continue;
			switch (h.kind()) {
				case LINK -> ((Runnable) h.target()).run();
				case BIND -> listening = (Setting.Bind) h.target();
				case CATEGORY -> {
					Module.Category cat = h.target() instanceof Module.Category cc ? cc : null;
					if (cat != category || opened != null) {
						category = cat;
						switchView(null, -1);
					}
				}
				case CARD -> {
					Module mod = (Module) h.target();
					if (button == 0) {
						mod.setEnabled(!mod.isEnabled());
						Config.save();
					} else if (button == 1) {
						switchView(mod, 1);
					} else return false;
				}
				case BACK -> switchView(null, -1);
				case HEADER_TOGGLE -> {
					Module mod = (Module) h.target();
					mod.setEnabled(!mod.isEnabled());
					Config.save();
				}
				case TOGGLE -> {
					Setting.Toggle t = (Setting.Toggle) h.target();
					t.set().accept(!t.get().get());
					Config.save();
				}
				case SLIDER -> {
					dragging = (Setting.Slider) h.target();
					dragX = h.x() + 4;
					dragW = h.w() - 8;
					applySlider(mouseX);
					return true; // без щелчка, чтобы не трещало при перетаскивании
				}
				case ACTION -> ((Setting.Action) h.target()).run().run();
				case CHOICE -> {
					((Setting.Choice) h.target()).next();
					Config.save();
				}
			}
			ClickableWidget.playClickSound(client.getSoundManager());
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragging != null) {
			dragging = null;
			Config.save();
			return true;
		}
		return super.mouseReleased(click);
	}

	private void applySlider(double mx) {
		Setting.Slider s = dragging;
		float frac = (float) ((mx - dragX) / dragW);
		frac = Math.max(0f, Math.min(1f, frac));
		int raw = Math.round(s.min() + frac * (s.max() - s.min()));
		int stepped = s.min() + Math.round((raw - s.min()) / (float) s.step()) * s.step();
		s.set().accept(Math.max(s.min(), Math.min(s.max(), stepped)));
	}

	private void switchView(Module mod, int dir) {
		opened = mod;
		viewDir = dir;
		viewStart = System.nanoTime();
		dragging = null;
		listening = null;
		scroll = scrollTarget = 0;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) vertical * 24f));
		return true;
	}

	private void bindKey(net.minecraft.client.util.InputUtil.Key key) {
		net.minecraft.client.option.KeyBinding kb = listening.key().get();
		listening = null;
		if (kb == null) return;
		kb.setBoundKey(key);
		net.minecraft.client.option.KeyBinding.updateKeysByCode();
		client.options.write();
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (listening != null) {
			if (input.isEscape()) listening = null;
			else if (input.getKeycode() == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE || input.getKeycode() == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE)
				bindKey(net.minecraft.client.util.InputUtil.UNKNOWN_KEY);
			else bindKey(net.minecraft.client.util.InputUtil.fromKeyCode(input));
			return true;
		}
		if (V1nToolsClient.OPEN_MENU.matchesKey(input)) {
			close();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void close() {
		if (closeStart < 0) closeStart = System.nanoTime();
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	// =================================================================== helpers

	/** Цвет с учётом общей прозрачности окна. */
	private int c(int color) {
		return Render2D.fade(color, alpha);
	}

	private void text(DrawContext ctx, String s, int x, int y, int color) {
		if (alpha < 0.05f) return;
		ctx.drawText(textRenderer, s, x, y, c(color), false);
	}

	private float animate(Object key, float target, float dt, float speed) {
		float v = anim.getOrDefault(key, target);
		v += (target - v) * Math.min(1f, dt * speed);
		if (Math.abs(target - v) < 0.002f) v = target;
		anim.put(key, v);
		return v;
	}
}
