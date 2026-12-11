package com.v1n41k.v1ntools.ui;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.module.Module;
import com.v1n41k.v1ntools.module.Modules;
import com.v1n41k.v1ntools.module.Setting;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Меню V1nVisuals (клавиша Z).
 * Сверху вкладки HUD / Утилиты / Визуалы, слева список функций, справа — настройки выбранной.
 * Клик по строке открывает настройки, клик по переключателю — вкл/выкл.
 */
public class ClickGuiScreen extends Screen {
	private static final int W = 430, H = 256, HEAD = 30, LIST_W = 196, ROW = 24;

	// палитра: тёплый «угольный» фон и янтарный акцент
	private static final int BG = 0xF2181412;
	private static final int HEADER = 0xFF1F1A16;
	private static final int LINE = 0xFF3A322B;
	private static final int ROW_HOVER = 0xFF221D19;
	private static final int ROW_SEL = 0xFF2B241E;
	private static final int BOX = 0xFF201B17;
	private static final int AMBER = 0xFFF2A541;
	private static final int AMBER_DARK = 0xFF8C5A1E;
	private static final int CREAM = 0xFFF3EDE4;
	private static final int DIM = 0xFF9C8F82;
	private static final int FAINT = 0xFF63584E;

	private static final Module.Category[] TABS = {Module.Category.HUD, Module.Category.UTIL, Module.Category.VISUAL};
	private static Module.Category lastTab = Module.Category.VISUAL;
	private static Module lastOpened;

	private Module.Category tab = lastTab;
	private Module opened;

	private int mouseX, mouseY;
	private float fit = 1f;

	private Setting.Slider dragging;
	private Setting.Bind listening;
	private float dragX, dragW;

	private record Hit(Object target, float x, float y, float w, float h, Kind kind) {}
	private enum Kind { TAB, LINK, ROW, SWITCH, HEADER_TOGGLE, TOGGLE, SLIDER, ACTION, CHOICE, BIND }
	private final List<Hit> hits = new ArrayList<>();

	private float listScroll, listMax, setScroll, setMax;
	private int bodyTop, bodyBottom, listRight;

	private static final ItemStack FRIENDS_ICON = new ItemStack(Items.PLAYER_HEAD);
	private static final ItemStack REC_ICON = new ItemStack(Items.OBSERVER);

	public ClickGuiScreen() {
		super(Text.literal("V1nVisuals"));
		if (lastOpened != null && lastOpened.category == tab) opened = lastOpened;
	}

	// =================================================================== render

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		fit = Math.min(1f, Math.min((width - 12) / (float) W, (height - 12) / (float) H));
		float cxw = width / 2f, cyw = height / 2f;
		mouseX = Math.round(cxw + (mx - cxw) / fit);
		mouseY = Math.round(cyw + (my - cyw) / fit);

		List<Module> mods = modsOf(tab);
		if (opened == null || opened.category != tab) opened = mods.isEmpty() ? null : mods.get(0);

		int wx = (width - W) / 2, wy = (height - H) / 2;
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(cxw, cyw);
		m.scale(fit, fit);
		m.translate(-cxw, -cyw);
		hits.clear();

		// окно
		ctx.fill(wx, wy, wx + W, wy + H, BG);
		ctx.fill(wx, wy, wx + W, wy + HEAD, HEADER);
		border(ctx, wx, wy, W, H, LINE);
		ctx.fill(wx + 1, wy + HEAD, wx + W - 1, wy + HEAD + 1, LINE);

		drawHeader(ctx, wx, wy);

		bodyTop = wy + HEAD + 1;
		bodyBottom = wy + H - 1;
		listRight = wx + LIST_W;
		ctx.fill(listRight, bodyTop, listRight + 1, bodyBottom, LINE);

		ctx.enableScissor(wx + 1, bodyTop, listRight, bodyBottom);
		int listEnd = drawList(ctx, mods, wx + 1, bodyTop + 4 - Math.round(listScroll), LIST_W - 1);
		ctx.disableScissor();
		listMax = Math.max(0, listEnd + Math.round(listScroll) - bodyBottom + 4);
		listScroll = Math.min(listScroll, listMax);
		scrollbar(ctx, listRight - 3, listScroll, listMax);

		ctx.enableScissor(listRight + 1, bodyTop, wx + W - 1, bodyBottom);
		int setEnd = opened == null ? bodyTop
				: drawSettings(ctx, opened, listRight + 12, bodyTop + 10 - Math.round(setScroll), wx + W - listRight - 26);
		ctx.disableScissor();
		setMax = Math.max(0, setEnd + Math.round(setScroll) - bodyBottom + 8);
		setScroll = Math.min(setScroll, setMax);
		scrollbar(ctx, wx + W - 4, setScroll, setMax);

		m.popMatrix();
		if (dragging != null) applySlider(mouseX);
	}

	private void drawHeader(DrawContext ctx, int wx, int wy) {
		int x = wx + 12, ty = wy + 11;
		text(ctx, "V1n", x, ty, AMBER);
		text(ctx, "Visuals", x + textRenderer.getWidth("V1n"), ty, CREAM);
		x += textRenderer.getWidth("V1nVisuals") + 22;

		for (Module.Category c : TABS) {
			String t = c.title;
			int tw = textRenderer.getWidth(t);
			boolean sel = c == tab;
			boolean hover = in(x - 6, wy, tw + 12, HEAD);
			text(ctx, t, x, ty, sel ? CREAM : hover ? 0xFFCFC4B7 : DIM);
			if (sel) ctx.fill(x - 2, wy + HEAD - 2, x + tw + 2, wy + HEAD, AMBER);
			hits.add(new Hit(c, x - 6, wy, tw + 12, HEAD, Kind.TAB));
			x += tw + 18;
		}

		// справа: друзья и записи
		int rx = wx + W - 10;
		int unread = com.v1n41k.v1ntools.social.SocialService.totalUnread()
				+ com.v1n41k.v1ntools.social.SocialService.incoming().size();
		String rec = com.v1n41k.v1ntools.record.Recorder.isRecording() ? "Записи •" : "Записи";
		rx = headerLink(ctx, rec, REC_ICON, rx, wy, () -> client.setScreen(new com.v1n41k.v1ntools.record.RecordingsScreen(this)));
		String fr = unread > 0 ? "Друзья " + (unread > 9 ? "9+" : unread) : "Друзья";
		headerLink(ctx, fr, FRIENDS_ICON, rx - 10, wy, () -> client.setScreen(new com.v1n41k.v1ntools.social.FriendsScreen(this)));
	}

	/** Ссылка в шапке справа налево; возвращает левый край. */
	private int headerLink(DrawContext ctx, String label, ItemStack icon, int right, int wy, Runnable action) {
		int tw = textRenderer.getWidth(label);
		int w = tw + 20;
		int x = right - w;
		boolean hover = in(x, wy + 4, w, HEAD - 8);
		if (hover) ctx.fill(x - 2, wy + 5, right + 2, wy + HEAD - 5, ROW_HOVER);
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, wy + 9);
		m.scale(0.75f, 0.75f);
		ctx.drawItem(icon, 0, 0);
		m.popMatrix();
		text(ctx, label, x + 16, wy + 11, hover ? CREAM : DIM);
		hits.add(new Hit(action, x - 2, wy + 4, w + 4, HEAD - 8, Kind.LINK));
		return x;
	}

	private int drawList(DrawContext ctx, List<Module> mods, int x, int y, int w) {
		for (Module mod : mods) {
			boolean sel = mod == opened;
			boolean hover = in(x, y, w, ROW) && mouseY >= bodyTop && mouseY < bodyBottom;
			if (sel) {
				ctx.fill(x, y, x + w, y + ROW, ROW_SEL);
				ctx.fill(x, y, x + 2, y + ROW, AMBER);
			} else if (hover) {
				ctx.fill(x, y, x + w, y + ROW, ROW_HOVER);
			}
			ctx.drawItem(ModuleIcons.of(mod), x + 8, y + 4);
			String name = textRenderer.trimToWidth(mod.name, w - 60);
			text(ctx, name, x + 30, y + 8, mod.isEnabled() ? CREAM : DIM);
			int sx = x + w - 30, sy = y + 7;
			switchBox(ctx, sx, sy, mod.isEnabled());
			hits.add(new Hit(mod, x, y, w, ROW, Kind.ROW));
			hits.add(new Hit(mod, sx - 4, y + 2, 28, ROW - 4, Kind.SWITCH));
			y += ROW;
		}
		return y;
	}

	private int drawSettings(DrawContext ctx, Module mod, int x, int y, int w) {
		// крупная иконка
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(1.5f, 1.5f);
		ctx.drawItem(ModuleIcons.of(mod), 0, 0);
		m.popMatrix();
		text(ctx, mod.name, x + 32, y + 3, CREAM);
		text(ctx, mod.isEnabled() ? "включено" : "выключено", x + 32, y + 14, mod.isEnabled() ? AMBER : FAINT);
		switchBox(ctx, x + w - 24, y + 6, mod.isEnabled());
		hits.add(new Hit(mod, x + w - 28, y + 2, 30, 18, Kind.HEADER_TOGGLE));
		y += 32;

		for (String line : wrap(mod.description, w)) {
			text(ctx, line, x, y, DIM);
			y += 10;
		}
		y += 4;

		List<String> info = mod.infoLines();
		if (!info.isEmpty()) {
			List<String> lines = new ArrayList<>();
			for (String s : info) lines.addAll(wrap(s, w - 12));
			int ih = 8 + lines.size() * 10;
			ctx.fill(x, y, x + w, y + ih, BOX);
			ctx.fill(x, y, x + 1, y + ih, AMBER_DARK);
			for (int i = 0; i < lines.size(); i++) text(ctx, lines.get(i), x + 7, y + 5 + i * 10, i == 0 ? CREAM : DIM);
			y += ih + 8;
		}

		for (Setting s : mod.settings()) {
			switch (s) {
				case Setting.Toggle t -> {
					boolean hover = in(x - 4, y, w + 8, 18);
					if (hover) ctx.fill(x - 4, y, x + w + 4, y + 18, ROW_HOVER);
					text(ctx, textRenderer.trimToWidth(t.label(), w - 36), x, y + 5, CREAM);
					switchBox(ctx, x + w - 24, y + 4, t.get().get());
					hits.add(new Hit(t, x - 4, y, w + 8, 18, Kind.TOGGLE));
					y += 20;
				}
				case Setting.Slider sl -> {
					int v = sl.get().getAsInt();
					String val = sl.format().apply(v);
					text(ctx, textRenderer.trimToWidth(sl.label(), w - textRenderer.getWidth(val) - 8), x, y + 2, CREAM);
					text(ctx, val, x + w - textRenderer.getWidth(val), y + 2, AMBER);
					float frac = (v - sl.min()) / (float) (sl.max() - sl.min());
					int ty = y + 15;
					ctx.fill(x, ty, x + w, ty + 2, LINE);
					ctx.fill(x, ty, x + Math.round(w * frac), ty + 2, AMBER);
					int kx = x + Math.round((w - 4) * frac);
					boolean active = dragging == sl || in(x - 4, y + 10, w + 8, 12);
					ctx.fill(kx, ty - 3, kx + 4, ty + 5, active ? CREAM : 0xFFD9CBB8);
					hits.add(new Hit(sl, x - 4, y + 9, w + 8, 14, Kind.SLIDER));
					if (dragging == sl) { dragX = x; dragW = w; }
					y += 26;
				}
				case Setting.Choice ch -> {
					String val = "‹ " + ch.current() + " ›";
					int bw = textRenderer.getWidth(val) + 12, bx = x + w - bw;
					text(ctx, textRenderer.trimToWidth(ch.label(), w - bw - 6), x, y + 5, CREAM);
					boolean hover = in(bx, y, bw, 17);
					ctx.fill(bx, y, bx + bw, y + 17, hover ? ROW_SEL : BOX);
					border(ctx, bx, y, bw, 17, hover ? AMBER_DARK : LINE);
					text(ctx, val, bx + 6, y + 5, AMBER);
					hits.add(new Hit(ch, bx, y, bw, 17, Kind.CHOICE));
					y += 21;
				}
				case Setting.Bind b -> {
					net.minecraft.client.option.KeyBinding kb = b.key().get();
					String val = listening == b ? "жми клавишу" : kb == null || kb.isUnbound() ? "нет"
							: kb.getBoundKeyLocalizedText().getString();
					int bw = Math.max(56, textRenderer.getWidth(val) + 12), bx = x + w - bw;
					text(ctx, textRenderer.trimToWidth(b.label(), w - bw - 6), x, y + 5, CREAM);
					boolean hover = in(bx, y, bw, 17);
					ctx.fill(bx, y, bx + bw, y + 17, listening == b ? ROW_SEL : BOX);
					border(ctx, bx, y, bw, 17, listening == b ? AMBER : hover ? AMBER_DARK : LINE);
					text(ctx, val, bx + (bw - textRenderer.getWidth(val)) / 2, y + 5, listening == b ? CREAM : AMBER);
					hits.add(new Hit(b, bx, y, bw, 17, Kind.BIND));
					y += 21;
				}
				case Setting.Action a -> {
					boolean active = a.active().get();
					boolean hover = active && in(x, y, w, 18);
					ctx.fill(x, y, x + w, y + 18, hover ? ROW_SEL : BOX);
					border(ctx, x, y, w, 18, hover ? AMBER : LINE);
					String label = textRenderer.trimToWidth(a.text(), w - 8);
					text(ctx, label, x + (w - textRenderer.getWidth(label)) / 2, y + 5, active ? CREAM : FAINT);
					if (active) hits.add(new Hit(a, x, y, w, 18, Kind.ACTION));
					y += 22;
				}
			}
		}
		return y;
	}

	// ---------------------------------------------------------------- элементы

	/** Переключатель из двух квадратов: слева «выкл», справа «вкл». */
	private static void switchBox(DrawContext ctx, int x, int y, boolean on) {
		ctx.fill(x, y, x + 22, y + 10, on ? AMBER_DARK : LINE);
		int kx = on ? x + 12 : x + 1;
		ctx.fill(kx, y + 1, kx + 9, y + 9, on ? AMBER : 0xFF7A6E63);
		if (on) ctx.fill(kx + 1, y + 2, kx + 3, y + 4, 0xFFFFD79A);
	}

	private static void border(DrawContext ctx, int x, int y, int w, int h, int c) {
		ctx.fill(x, y, x + w, y + 1, c);
		ctx.fill(x, y + h - 1, x + w, y + h, c);
		ctx.fill(x, y, x + 1, y + h, c);
		ctx.fill(x + w - 1, y, x + w, y + h, c);
	}

	private void scrollbar(DrawContext ctx, int x, float scroll, float max) {
		if (max <= 0) return;
		float track = bodyBottom - bodyTop - 8;
		int barH = Math.round(Math.max(14, track * track / (track + max)));
		int barY = Math.round(bodyTop + 4 + (track - barH) * (scroll / max));
		ctx.fill(x, barY, x + 2, barY + barH, 0xFF5A4E44);
	}

	private List<Module> modsOf(Module.Category c) {
		List<Module> out = new ArrayList<>();
		for (Module mod : Modules.ALL) if (mod.category == c) out.add(mod);
		return out;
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

	private boolean in(float x, float y, float w, float h) {
		return Render2D.inside(mouseX, mouseY, x, y, w, h);
	}

	private void text(DrawContext ctx, String s, int x, int y, int color) {
		ctx.drawText(textRenderer, s, x, y, color, false);
	}

	// =================================================================== input

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		int button = click.button();
		if (listening != null) {
			if (button != 0) bindKey(net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(button));
			else listening = null;
			return true;
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (!in(h.x(), h.y(), h.w(), h.h())) continue;
			boolean inBody = h.kind() != Kind.TAB && h.kind() != Kind.LINK;
			if (inBody && (mouseY < bodyTop || mouseY >= bodyBottom)) continue;
			switch (h.kind()) {
				case TAB -> {
					Module.Category c = (Module.Category) h.target();
					if (c != tab) {
						tab = lastTab = c;
						opened = null;
						listScroll = setScroll = 0;
						dragging = null;
						listening = null;
					}
				}
				case LINK -> ((Runnable) h.target()).run();
				case ROW -> {
					Module mod = (Module) h.target();
					if (button == 1) {
						mod.setEnabled(!mod.isEnabled());
						Config.save();
					} else if (opened != mod) {
						opened = lastOpened = mod;
						setScroll = 0;
						dragging = null;
						listening = null;
					}
				}
				case SWITCH, HEADER_TOGGLE -> {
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
					return true;
				}
				case ACTION -> ((Setting.Action) h.target()).run().run();
				case CHOICE -> {
					((Setting.Choice) h.target()).next();
					Config.save();
				}
				case BIND -> listening = (Setting.Bind) h.target();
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

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		if (mouseX < listRight) listScroll = Math.max(0, Math.min(listMax, listScroll - (float) vertical * 20f));
		else setScroll = Math.max(0, Math.min(setMax, setScroll - (float) vertical * 20f));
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
	public boolean shouldPause() {
		return false;
	}
}
