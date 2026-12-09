package com.v1n41k.v1ntools.ui;

import net.minecraft.client.gui.DrawContext;

/** Простые примитивы: скруглённые прямоугольники, кружки, работа с прозрачностью. */
public final class Render2D {
	private Render2D() {}

	/** Скруглённый прямоугольник из горизонтальных полосок (дёшево, без шейдеров). */
	public static void rect(DrawContext ctx, float x, float y, float w, float h, int r, int color) {
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
		int ix = Math.round(x), iy = Math.round(y), iw = Math.round(w), ih = Math.round(h);
		r = Math.min(r, Math.min(iw, ih) / 2);
		if (r <= 0) {
			ctx.fill(ix, iy, ix + iw, iy + ih, color);
			return;
		}
		for (int i = 0; i < r; i++) {
			double d = r - i - 0.5;
			int off = r - (int) Math.round(Math.sqrt(r * r - d * d));
			ctx.fill(ix + off, iy + i, ix + iw - off, iy + i + 1, color);
			ctx.fill(ix + off, iy + ih - i - 1, ix + iw - off, iy + ih - i, color);
		}
		ctx.fill(ix, iy + r, ix + iw, iy + ih - r, color);
	}

	/** Скруглённая рамка толщиной 1 пиксель. */
	public static void outline(DrawContext ctx, float x, float y, float w, float h, int r, int color, int inner) {
		rect(ctx, x, y, w, h, r, color);
		rect(ctx, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), inner);
	}

	/** Цвет с прозрачностью, умноженной на alpha (0..1). */
	public static int fade(int color, float alpha) {
		int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, alpha)));
		return (a << 24) | (color & 0xFFFFFF);
	}

	/** Смешивание двух цветов, t = 0..1. */
	public static int mix(int c1, int c2, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int a = (int) (((c1 >>> 24) & 0xFF) + (((c2 >>> 24) & 0xFF) - ((c1 >>> 24) & 0xFF)) * t);
		int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
		int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
		int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	public static float easeOut(float t) {
		t = Math.max(0f, Math.min(1f, t));
		float u = 1f - t;
		return 1f - u * u * u;
	}

	public static boolean inside(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}
}
