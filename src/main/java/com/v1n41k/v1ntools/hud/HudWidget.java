package com.v1n41k.v1ntools.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * HUD-элемент, который можно перетаскивать мышью при открытом чате.
 * Позиция хранится как доля свободного места экрана (0..1), поэтому не «уезжает» при смене размера окна.
 */
public interface HudWidget {
	String widgetName();

	boolean widgetVisible();

	/** Размер без масштаба. */
	int width(MinecraftClient mc);

	int height(MinecraftClient mc);

	float scale();

	void setScale(float scale);

	default int scaledWidth(MinecraftClient mc) {
		return Math.round(width(mc) * scale());
	}

	default int scaledHeight(MinecraftClient mc) {
		return Math.round(height(mc) * scale());
	}

	float posX();

	float posY();

	void setPos(float x, float y);

	/** preview = true — в режиме перемещения (рисовать образец, даже если показывать нечего). */
	void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview);

	default int screenX(int screenW, MinecraftClient mc) {
		return Math.round(posX() * Math.max(0, screenW - scaledWidth(mc)));
	}

	default int screenY(int screenH, MinecraftClient mc) {
		return Math.round(posY() * Math.max(0, screenH - scaledHeight(mc)));
	}

	/** Отрисовка в HUD на своём месте. */
	default void renderHud(DrawContext ctx, boolean preview) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!widgetVisible() || mc.player == null || mc.options.hudHidden) return;
		int x = screenX(ctx.getScaledWindowWidth(), mc), y = screenY(ctx.getScaledWindowHeight(), mc);
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(scale(), scale());
		draw(ctx, mc, 0, 0, preview);
		m.popMatrix();
	}
}
