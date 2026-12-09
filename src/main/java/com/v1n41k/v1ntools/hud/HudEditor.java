package com.v1n41k.v1ntools.hud;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.ui.Render2D;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Режим перемещения HUD: пока открыт чат, элементы обводятся рамкой
 * и их можно тащить левой кнопкой мыши.
 */
public final class HudEditor {
	private static List<HudWidget> widgets = List.of();
	private static HudWidget dragging;
	private static int offX, offY;
	private static boolean chatOpen;
	private static HudWidget hovered;
	// правка рук (модуль «Руки»)
	private static boolean prevLmb, prevRmb;
	private static int handMode; // 0 — нет, 1 — двигаем, 2 — крутим
	private static boolean handRight;
	private static int lastX, lastY;

	private HudEditor() {}

	public static boolean isEditing() {
		return chatOpen;
	}

	public static void register(List<HudWidget> all) {
		widgets = all;
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			chatOpen = true;
			ScreenEvents.afterRender(screen).register((s, ctx, mx, my, d) -> onRender(client, ctx, mx, my));
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, horiz, vert) -> {
				HudWidget target = dragging != null ? dragging : hovered;
				if (target == null && vert != 0 && com.v1n41k.v1ntools.module.Modules.VIEW_MODEL.isEnabled()) {
					com.v1n41k.v1ntools.module.Modules.VIEW_MODEL.scaleBy(mx > client.getWindow().getScaledWidth() / 2.0, vert);
					Config.save();
					return false;
				}
				if (target == null || vert == 0) return true;
				float sc = target.scale() + (vert > 0 ? 0.1f : -0.1f);
				target.setScale(Math.max(0.4f, Math.min(2.5f, Math.round(sc * 10) / 10f)));
				Config.save();
				return false; // не листать чат
			});
			ScreenEvents.remove(screen).register(s -> {
				chatOpen = false;
				hovered = null;
				if (dragging != null) {
					dragging = null;
					Config.save();
				}
			});
		});
	}

	private static void onRender(MinecraftClient mc, DrawContext ctx, int mx, int my) {
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		boolean lmb = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;

		boolean any = false;
		hovered = null;
		for (HudWidget w : widgets) {
			if (!w.widgetVisible()) continue;
			any = true;
			int x = w.screenX(sw, mc), y = w.screenY(sh, mc);
			int ww = w.scaledWidth(mc), wh = w.scaledHeight(mc);
			boolean hover = Render2D.inside(mx, my, x, y, ww, wh);

			int col = w == dragging ? 0xFF8A9BEA : hover ? 0xC0FFFFFF : 0x60FFFFFF;
			ctx.fill(x - 1, y - 1, x + ww + 1, y, col);
			ctx.fill(x - 1, y + wh, x + ww + 1, y + wh + 1, col);
			ctx.fill(x - 1, y, x, y + wh, col);
			ctx.fill(x + ww, y, x + ww + 1, y + wh, col);
			if (hover) hovered = w;
			if (hover || w == dragging) {
				String label = w.widgetName() + "  " + Math.round(w.scale() * 100) + "%";
				ctx.drawTextWithShadow(mc.textRenderer, label, x, y - 10, 0xFFF1F1F4);
			}

			if (lmb && dragging == null && hover) {
				dragging = w;
				offX = mx - x;
				offY = my - y;
			}
		}

		if (dragging != null) {
			if (lmb) {
				int ww = dragging.scaledWidth(mc), wh = dragging.scaledHeight(mc);
				int nx = Math.max(0, Math.min(sw - ww, mx - offX));
				int ny = Math.max(0, Math.min(sh - wh, my - offY));
				dragging.setPos(sw > ww ? nx / (float) (sw - ww) : 0f, sh > wh ? ny / (float) (sh - wh) : 0f);
			} else {
				dragging = null;
				Config.save();
			}
		}

		// Модуль «Руки»: ЛКМ по пустому месту — двигать руку, ПКМ — крутить
		boolean rmb = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
		var vm = com.v1n41k.v1ntools.module.Modules.VIEW_MODEL;
		if (vm.isEnabled()) {
			if (handMode == 0 && dragging == null && hovered == null) {
				if (lmb && !prevLmb) handMode = 1;
				else if (rmb && !prevRmb) handMode = 2;
				if (handMode != 0) { handRight = mx > sw / 2; lastX = mx; lastY = my; }
			}
			if (handMode == 1 && lmb) vm.dragBy(handRight, mx - lastX, my - lastY);
			if (handMode == 2 && rmb) vm.rotateBy(handRight, mx - lastX);
			if ((handMode == 1 && !lmb) || (handMode == 2 && !rmb)) { handMode = 0; Config.save(); }
			lastX = mx; lastY = my;
			String hh = "Руки: ЛКМ — двигать, ПКМ — крутить, колёсико — размер";
			ctx.drawTextWithShadow(mc.textRenderer, hh, (sw - mc.textRenderer.getWidth(hh)) / 2, 18, 0xFF8C8C9A);
		}
		prevLmb = lmb;
		prevRmb = rmb;

		if (any) {
			String hint = "Тащи элементы HUD мышью, колёсико — размер";
			ctx.drawTextWithShadow(mc.textRenderer, hint, (sw - mc.textRenderer.getWidth(hint)) / 2, 6, 0xFF8C8C9A);
		}
	}
}
