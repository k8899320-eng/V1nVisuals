package com.v1n41k.v1ntools.cosmetic;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import java.util.ArrayList;
import java.util.List;

/**
 * Рисует косметику из цветных кубиков (координаты в пикселях модели, 1 px = 1/16 блока).
 * Кубики копятся и отправляются в игру пачкой; перед любым сдвигом/поворотом пачка сбрасывается.
 */
public final class Draw {
	private static final Identifier WHITE = Identifier.of("v1ntools", "textures/cosmetics/white.png");
	private static final RenderLayer LAYER = RenderLayers.entityCutoutNoCull(WHITE);
	public static final int FULL_BRIGHT = 0xF000F0;

	private final OrderedRenderCommandQueue queue;
	private final MatrixStack ms;
	private final int baseLight;
	private int light;
	private List<float[]> boxes = new ArrayList<>();

	public Draw(OrderedRenderCommandQueue queue, MatrixStack ms, int light) {
		this.queue = queue;
		this.ms = ms;
		this.baseLight = light;
		this.light = light;
	}

	public void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		boxes.add(new float[]{Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1),
				Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), Float.intBitsToFloat(color)});
	}

	/** Светится в темноте (огонь, нимб). */
	public void glow(boolean on) { flush(); light = on ? FULL_BRIGHT : baseLight; }

	public void push() { flush(); ms.push(); }
	public void pop() { flush(); ms.pop(); }
	public void translate(float x, float y, float z) { flush(); ms.translate(x, y, z); }
	public void scale(float x, float y, float z) { flush(); ms.scale(x, y, z); }
	public void rotX(float deg) { flush(); ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(deg)); }
	public void rotY(float deg) { flush(); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(deg)); }
	public void rotZ(float deg) { flush(); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(deg)); }

	public void flush() {
		if (boxes.isEmpty()) return;
		final List<float[]> list = boxes;
		final int l = light;
		boxes = new ArrayList<>();
		queue.getBatchingQueue(0).submitCustom(ms, LAYER, (entry, vc) -> {
			for (float[] b : list) {
				int c = Float.floatToRawIntBits(b[6]);
				float x0 = b[0], y0 = b[1], z0 = b[2], x1 = b[3], y1 = b[4], z1 = b[5];
				int side = shade(c, 0.88f), dark = shade(c, 0.75f);
				// верх и низ (в модели ось Y смотрит вниз)
				quad(entry, vc, l, c, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
				quad(entry, vc, l, dark, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
				quad(entry, vc, l, side, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
				quad(entry, vc, l, side, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
				quad(entry, vc, l, dark, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
				quad(entry, vc, l, dark, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
			}
		});
	}

	private static int shade(int c, float k) {
		int a = c >>> 24, r = (int) (((c >> 16) & 255) * k), g = (int) (((c >> 8) & 255) * k), b = (int) ((c & 255) * k);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static void quad(MatrixStack.Entry e, net.minecraft.client.render.VertexConsumer vc, int light, int color,
	                         float nx, float ny, float nz,
	                         float ax, float ay, float az, float bx, float by, float bz,
	                         float cx, float cy, float cz, float dx, float dy, float dz) {
		v(e, vc, light, color, nx, ny, nz, ax, ay, az, 0, 0);
		v(e, vc, light, color, nx, ny, nz, bx, by, bz, 0, 1);
		v(e, vc, light, color, nx, ny, nz, cx, cy, cz, 1, 1);
		v(e, vc, light, color, nx, ny, nz, dx, dy, dz, 1, 0);
	}

	private static void v(MatrixStack.Entry e, net.minecraft.client.render.VertexConsumer vc, int light, int color,
	                      float nx, float ny, float nz, float x, float y, float z, float u, float v) {
		vc.vertex(e, x, y, z).color(color).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
	}
}
