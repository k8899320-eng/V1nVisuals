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
import java.util.List;

/**
 * Главное меню (клавиша Z): тёмное окно, категории слева, функции карточками.
 * ЛКМ по карточке — вкл/выкл, ПКМ — настройки функции.
 */
public class ClickGuiScreen extends Screen {
	// --- размеры ---
	private static final int W = 400, H = 250, SIDE = 112;
	private static final int CARD_H = 40, GAP = 4;

	// --- цвета в стиле окон Minecraft ---
	private static final int PANEL = 0xFFC6C6C6;
	private static final int LIGHT = 0xFFFFFFFF;
	private static final int SHADOW = 0xFF555555;
	private static final int EDGE = 0xFF000000;
	private static final int SLOT = 0xFF8B8B8B;
	private static final int SLOT_DARK = 0xFF373737;
	private static final int TEXT = 0xFF404040;
	private static final int TEXT_DIM = 0xFF707070;
	private static final int ON = 0xFF55C83A;
	private static final int OFF = 0xFF6E6E6E;

	private static final net.minecraft.util.Identifier BTN = net.minecraft.util.Identifier.ofVanilla("widget/button");
	private static final net.minecraft.util.Identifier BTN_HOVER = net.minecraft.util.Identifier.ofVanilla("widget/button_highlighted");
	private static final net.minecraft.util.Identifier BTN_OFF = net.minecraft.util.Identifier.ofVanilla("widget/button_disabled");
	private static final net.minecraft.util.Identifier SLIDER = net.minecraft.util.Identifier.ofVanilla("widget/slider");
	private static final net.minecraft.util.Identifier SLIDER_HANDLE = net.minecraft.util.Identifier.ofVanilla("widget/slider_handle");
	private static final net.minecraft.util.Identifier SLIDER_HANDLE_HOVER = net.minecraft.util.Identifier.ofVanilla("widget/slider_handle_highlighted");

	private static final Module.Category[] CATS = {null, Module.Category.VISUAL, Module.Category.UTIL, Module.Category.HUD};

	// --- состояние ---
	private Module.Category category = null;
	private Module opened = null;

	private int mouseX, mouseY;

	private Setting.Slider dragging;
	/** Ждём нажатия клавиши для этой настройки. */
	private Setting.Bind listening;
	private float dragX, dragW;

	// Зоны клика, собираются при отрисовке
	private record Hit(Object target, float x, float y, float w, float h, Kind kind) {}
	private enum Kind { BIND, LINK, CATEGORY, CARD, BACK, HEADER_TOGGLE, TOGGLE, SLIDER, ACTION, CHOICE }
	private final List<Hit> hits = new ArrayList<>();

	private float fit = 1f;

	// прокрутка содержимого
	private float scroll, maxScroll;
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

		int wx = (width - W) / 2, wy = (height - H) / 2;

		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(wx + W / 2f, wy + H / 2f);
		m.scale(fit, fit);
		m.translate(-(wx + W / 2f), -(wy + H / 2f));

		hits.clear();

		panel(ctx, wx, wy, W, H);
		// разделитель между списком разделов и содержимым
		ctx.fill(wx + SIDE, wy + 6, wx + SIDE + 1, wy + H - 6, SHADOW);
		ctx.fill(wx + SIDE + 1, wy + 6, wx + SIDE + 2, wy + H - 6, LIGHT);

		drawSidebar(ctx, wx, wy);

		int cx = wx + SIDE + 10, cy = wy + 10;
		int cw = W - SIDE - 24;
		viewTop = wy + 6;
		viewBottom = wy + H - 6;
		ctx.enableScissor(wx + SIDE + 2, viewTop, wx + W - 4, viewBottom);
		int contentBottom = opened == null
				? drawGrid(ctx, cx, cy - Math.round(scroll), cw)
				: drawSettings(ctx, cx, cy - Math.round(scroll), cw);
		ctx.disableScissor();
		maxScroll = Math.max(0, contentBottom + Math.round(scroll) - viewBottom + 6);
		scroll = Math.min(scroll, maxScroll);
		if (maxScroll > 0) {
			float trackH = viewBottom - viewTop;
			int barH = Math.round(Math.max(16, trackH * trackH / (trackH + maxScroll)));
			int barY = Math.round(viewTop + (trackH - barH) * (scroll / maxScroll));
			ctx.fill(wx + W - 9, viewTop, wx + W - 4, viewBottom, SLOT_DARK);
			raised(ctx, wx + W - 9, barY, 5, barH, PANEL);
		}

		m.popMatrix();

		if (dragging != null) applySlider(mouseX);
	}

	private void drawSidebar(DrawContext ctx, int wx, int wy) {
		int x = wx + 10;
		text(ctx, "V1nVisuals", x, wy + 10, TEXT);
		text(ctx, "мод от V1n41k", x, wy + 21, TEXT_DIM);

		int y = wy + 38;
		int bw = SIDE - 18;
		for (Module.Category cat : CATS) {
			boolean sel = cat == category && opened == null;
			String name = cat == null ? "Все функции" : cat.title;
			button(ctx, name, x - 2, y, bw, 20, true, sel);
			hits.add(new Hit(cat == null ? "ALL" : cat, x - 2, y, bw, 20, Kind.CATEGORY));
			y += 22;
		}

		y += 6;
		int unread = com.v1n41k.v1ntools.social.SocialService.totalUnread()
				+ com.v1n41k.v1ntools.social.SocialService.incoming().size();
		String friends = unread > 0 ? "Друзья (" + (unread > 9 ? "9+" : unread) + ")" : "Друзья и чат";
		String rec = com.v1n41k.v1ntools.record.Recorder.isRecording() ? "Записи (идёт)" : "Записи";
		String[] names = {friends, rec};
		Runnable[] actions = {
				() -> client.setScreen(new com.v1n41k.v1ntools.social.FriendsScreen(this)),
				() -> client.setScreen(new com.v1n41k.v1ntools.record.RecordingsScreen(this))};
		for (int i = 0; i < names.length; i++) {
			button(ctx, names[i], x - 2, y, bw, 20, true, false);
			hits.add(new Hit(actions[i], x - 2, y, bw, 20, Kind.LINK));
			y += 22;
		}
		text(ctx, "Z — закрыть", x, wy + H - 16, TEXT_DIM);
	}

	private int drawGrid(DrawContext ctx, int cx, int cy, int cw) {
		String title = category == null ? "Все функции" : category.title;
		text(ctx, title, cx, cy + 2, TEXT);
		String hint = "ПКМ — настройки";
		text(ctx, hint, cx + cw - textRenderer.getWidth(hint), cy + 2, TEXT_DIM);

		int cardW = (cw - GAP) / 2;
		int i = 0;
		for (Module mod : Modules.ALL) {
			if (category != null && mod.category != category) continue;
			int col = i % 2, row = i / 2;
			int x = cx + col * (cardW + GAP);
			int y = cy + 16 + row * (CARD_H + GAP);
			drawCard(ctx, mod, x, y, cardW);
			i++;
		}
		if (i == 0) text(ctx, "Здесь пока пусто", cx, cy + 20, TEXT_DIM);
		int rows = (i + 1) / 2;
		return cy + 16 + rows * (CARD_H + GAP);
	}

	private void drawCard(DrawContext ctx, Module mod, int x, int y, int w) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, CARD_H) && mouseY >= viewTop && mouseY <= viewBottom;
		raised(ctx, x, y, w, CARD_H, hover ? 0xFFD6D6D6 : PANEL);
		// иконка в «слоте», как в инвентаре
		slot(ctx, x + 4, y + 4, 18);
		ctx.drawItem(ModuleIcons.of(mod), x + 5, y + 5);

		int tx = x + 27;
		text(ctx, textRenderer.trimToWidth(mod.name, w - 27 - 16), tx, y + 6, TEXT);
		String desc = textRenderer.trimToWidth(mod.description, w - 31);
		text(ctx, desc, tx, y + 18, TEXT_DIM);
		lamp(ctx, x + w - 12, y + 5, mod.isEnabled());
		text(ctx, mod.isEnabled() ? "вкл" : "выкл", x + 5, y + 28, mod.isEnabled() ? 0xFF2F7A1C : TEXT_DIM);

		hits.add(new Hit(mod, x, y, w, CARD_H, Kind.CARD));
	}

	private int drawSettings(DrawContext ctx, int cx, int cy, int cw) {
		Module mod = opened;

		button(ctx, "<", cx, cy, 20, 20, true, false);
		hits.add(new Hit(null, cx, cy, 20, 20, Kind.BACK));
		slot(ctx, cx + 24, cy + 1, 18);
		ctx.drawItem(ModuleIcons.of(mod), cx + 25, cy + 2);
		text(ctx, mod.name, cx + 47, cy + 6, TEXT);

		String state = mod.isEnabled() ? "Включено" : "Выключено";
		int sw = 70;
		button(ctx, state, cx + cw - sw, cy, sw, 20, true, false, mod.isEnabled() ? 0xFF7CFC5A : 0xFFE0E0E0);
		hits.add(new Hit(mod, cx + cw - sw, cy, sw, 20, Kind.HEADER_TOGGLE));

		int y = cy + 26;
		for (String line : wrap(mod.description, cw)) {
			text(ctx, line, cx, y, TEXT_DIM);
			y += 10;
		}
		y += 3;

		List<String> info = mod.infoLines();
		if (!info.isEmpty()) {
			int ih = 6 + info.size() * 10;
			slot(ctx, cx, y, cw, ih);
			for (int i = 0; i < info.size(); i++) {
				ctx.drawText(textRenderer, textRenderer.trimToWidth(info.get(i), cw - 10), cx + 5, y + 4 + i * 10,
						i == 0 ? 0xFFFFFFFF : 0xFFDADADA, true);
			}
			y += ih + 5;
		}

		for (Setting s : mod.settings()) {
			switch (s) {
				case Setting.Toggle t -> {
					boolean v = t.get().get();
					button(ctx, t.label() + ": " + (v ? "Вкл" : "Выкл"), cx, y, cw, 20, true, false);
					hits.add(new Hit(t, cx, y, cw, 20, Kind.TOGGLE));
					y += 22;
				}
				case Setting.Slider sl -> {
					int v = sl.get().getAsInt();
					float frac = (v - sl.min()) / (float) (sl.max() - sl.min());
					ctx.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, SLIDER, cx, y, cw, 20);
					int hx = cx + Math.round((cw - 8) * frac);
					boolean hov = dragging == sl || Render2D.inside(mouseX, mouseY, cx, y, cw, 20);
					ctx.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, hov ? SLIDER_HANDLE_HOVER : SLIDER_HANDLE, hx, y, 8, 20);
					String label = sl.label() + ": " + sl.format().apply(v);
					ctx.drawCenteredTextWithShadow(textRenderer, label, cx + cw / 2, y + 6, 0xFFFFFFFF);
					hits.add(new Hit(sl, cx, y, cw, 20, Kind.SLIDER));
					if (dragging == sl) { dragX = cx + 4; dragW = cw - 8; }
					y += 22;
				}
				case Setting.Choice ch -> {
					button(ctx, ch.label() + ": " + ch.current(), cx, y, cw, 20, true, false);
					hits.add(new Hit(ch, cx, y, cw, 20, Kind.CHOICE));
					y += 22;
				}
				case Setting.Bind b -> {
					net.minecraft.client.option.KeyBinding kb = b.key().get();
					String val = listening == b ? "> нажми клавишу <" : kb == null || kb.isUnbound() ? "не назначена"
							: kb.getBoundKeyLocalizedText().getString();
					button(ctx, b.label() + ": " + val, cx, y, cw, 20, true, listening == b,
							listening == b ? 0xFFFFFF55 : 0xFFFFFFFF);
					hits.add(new Hit(b, cx, y, cw, 20, Kind.BIND));
					y += 22;
				}
				case Setting.Action a -> {
					boolean active = a.active().get();
					button(ctx, a.text(), cx, y, cw, 20, active, false);
					if (active) hits.add(new Hit(a, cx, y, cw, 20, Kind.ACTION));
					y += 22;
				}
			}
		}
		return y;
	}

	// ---------------------------------------------------------------- рисование в стиле Minecraft

	/** Окно как у инвентаря: серое, светлый край сверху-слева, тёмный снизу-справа, чёрная рамка. */
	private static void panel(DrawContext ctx, int x, int y, int w, int h) {
		ctx.fill(x + 1, y, x + w - 1, y + 1, EDGE);
		ctx.fill(x + 1, y + h - 1, x + w - 1, y + h, EDGE);
		ctx.fill(x, y + 1, x + 1, y + h - 1, EDGE);
		ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, EDGE);
		ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
		ctx.fill(x + 1, y + 1, x + w - 3, y + 3, LIGHT);
		ctx.fill(x + 1, y + 1, x + 3, y + h - 3, LIGHT);
		ctx.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, SHADOW);
		ctx.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, SHADOW);
	}

	/** Выпуклый блок. */
	private static void raised(DrawContext ctx, int x, int y, int w, int h, int fill) {
		ctx.fill(x, y, x + w, y + h, fill);
		ctx.fill(x, y, x + w - 1, y + 1, LIGHT);
		ctx.fill(x, y, x + 1, y + h - 1, LIGHT);
		ctx.fill(x + 1, y + h - 1, x + w, y + h, SHADOW);
		ctx.fill(x + w - 1, y + 1, x + w, y + h, SHADOW);
	}

	/** Вдавленная ячейка, как слот инвентаря. */
	private static void slot(DrawContext ctx, int x, int y, int size) { slot(ctx, x, y, size, size); }

	private static void slot(DrawContext ctx, int x, int y, int w, int h) {
		ctx.fill(x, y, x + w, y + h, SLOT);
		ctx.fill(x, y, x + w - 1, y + 1, SLOT_DARK);
		ctx.fill(x, y, x + 1, y + h - 1, SLOT_DARK);
		ctx.fill(x + 1, y + h - 1, x + w, y + h, LIGHT);
		ctx.fill(x + w - 1, y + 1, x + w, y + h, LIGHT);
	}

	/** Лампочка: зелёная — включено. */
	private static void lamp(DrawContext ctx, int x, int y, boolean on) {
		ctx.fill(x, y, x + 7, y + 7, SLOT_DARK);
		ctx.fill(x + 1, y + 1, x + 6, y + 6, on ? ON : OFF);
		if (on) ctx.fill(x + 1, y + 1, x + 3, y + 3, 0xFFB6F59C);
	}

	private void button(DrawContext ctx, String label, int x, int y, int w, int h, boolean active, boolean selected) {
		button(ctx, label, x, y, w, h, active, selected, selected ? 0xFFFFFF55 : 0xFFFFFFFF);
	}

	/** Обычная кнопка Minecraft (та же текстура, что в настройках игры). */
	private void button(DrawContext ctx, String label, int x, int y, int w, int h, boolean active, boolean selected, int color) {
		boolean hover = active && Render2D.inside(mouseX, mouseY, x, y, w, h);
		var sprite = !active ? BTN_OFF : (hover || selected) ? BTN_HOVER : BTN;
		ctx.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
		String s = textRenderer.trimToWidth(label, w - 8);
		ctx.drawCenteredTextWithShadow(textRenderer, s, x + w / 2, y + (h - 8) / 2, active ? color : 0xFFA0A0A0);
	}

	private List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		for (var line : textRenderer.wrapLines(net.minecraft.text.StringVisitable.plain(text), width)) {
			StringBuilder sb = new StringBuilder();
			line.accept((index, style, cp) -> { sb.appendCodePoint(cp); return true; });
			out.add(sb.toString());
		}
		return out;
	}

	// =================================================================== input

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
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
		dragging = null;
		listening = null;
		scroll = 0;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		scroll = Math.max(0, Math.min(maxScroll, scroll - (float) vertical * 22f));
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
		client.setScreen(null);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	// =================================================================== helpers

	private void text(DrawContext ctx, String s, int x, int y, int color) {
		ctx.drawText(textRenderer, s, x, y, color, false);
	}
}
