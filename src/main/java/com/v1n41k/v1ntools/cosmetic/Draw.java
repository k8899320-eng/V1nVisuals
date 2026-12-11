package com.v1n41k.v1ntools.cosmetic;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.ArrayList;
import java.util.List;

/**
 * Рисует косметику из гладких фигур (шары, цилиндры, конусы, перья) и кубиков.
 * Координаты в пикселях модели (1 px = 1/16 блока), ось Y смотрит вниз, как у моделей игрока.
 * Фигуры копятся и отправляются пачкой; перед любым сдвигом/поворотом пачка сбрасывается.
 */
public final class Draw {
	private static final Identifier WHITE = Identifier.of("v1ntools", "textures/cosmetics/white.png");
	private static final RenderLayer LAYER = RenderLayers.entityCutoutNoCull(WHITE);
	public static final int FULL_BRIGHT = 0xF000F0;

	/** Цвет точки фигуры: u — по кругу (0..1), v — сверху вниз (0..1). */
	public interface Paint { int at(float u, float v); }

	private final OrderedRenderCommandQueue queue;
	private final VertexConsumerProvider provider;
	private final MatrixStack ms;
	private final int baseLight;
	private int light;
	/** Каждый квад: 4 вершины × (x, y, z, nx, ny, nz, color). */
	private List<float[]> quads = new ArrayList<>();

	public Draw(OrderedRenderCommandQueue queue, MatrixStack ms, int light) {
		this.queue = queue;
		this.provider = null;
		this.ms = ms;
		this.baseLight = light;
		this.light = light;
	}

	public Draw(VertexConsumerProvider provider, MatrixStack ms, int light) {
		this.queue = null;
		this.provider = provider;
		this.ms = ms;
		this.baseLight = light;
		this.light = light;
	}

	// ------------------------------------------------------------ трансформации

	public void glow(boolean on) { flush(); light = on ? FULL_BRIGHT : baseLight; }
	public void push() { flush(); ms.push(); }
	public void pop() { flush(); ms.pop(); }
	public void translate(float x, float y, float z) { flush(); ms.translate(x, y, z); }
	public void scale(float x, float y, float z) { flush(); ms.scale(x, y, z); }
	public void rotX(float deg) { flush(); ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(deg)); }
	public void rotY(float deg) { flush(); ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(deg)); }
	public void rotZ(float deg) { flush(); ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(deg)); }

	// ------------------------------------------------------------ примитивы

	private void vert(float[] q, int i, float x, float y, float z, float nx, float ny, float nz, int c) {
		int o = i * 7;
		q[o] = x; q[o + 1] = y; q[o + 2] = z; q[o + 3] = nx; q[o + 4] = ny; q[o + 5] = nz; q[o + 6] = Float.intBitsToFloat(c);
	}

	/** Четырёхугольник с плоской нормалью и цветом на каждую вершину. */
	public void quad(float ax, float ay, float az, float bx, float by, float bz,
	                 float cx, float cy, float cz, float dx, float dy, float dz,
	                 int ca, int cb, int cc, int cd) {
		float ux = bx - ax, uy = by - ay, uz = bz - az, vx = dx - ax, vy = dy - ay, vz = dz - az;
		float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
		float len = MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
		if (len < 1e-6f) { nx = 0; ny = -1; nz = 0; } else { nx /= len; ny /= len; nz /= len; }
		float[] q = new float[28];
		vert(q, 0, ax, ay, az, nx, ny, nz, ca);
		vert(q, 1, bx, by, bz, nx, ny, nz, cb);
		vert(q, 2, cx, cy, cz, nx, ny, nz, cc);
		vert(q, 3, dx, dy, dz, nx, ny, nz, cd);
		quads.add(q);
	}

	public void tri(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, int c) {
		quad(ax, ay, az, bx, by, bz, cx, cy, cz, cx, cy, cz, c, c, c, c);
	}

	/** Кубик. */
	public void box(float x0, float y0, float z0, float x1, float y1, float z1, int c) {
		float a = Math.min(x0, x1), b = Math.min(y0, y1), cz0 = Math.min(z0, z1);
		float d = Math.max(x0, x1), e = Math.max(y0, y1), f = Math.max(z0, z1);
		x0 = a; y0 = b; z0 = cz0; x1 = d; y1 = e; z1 = f;
		int s = shade(c, 0.9f);
		quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, c, c, c, c);
		quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, s, s, s, s);
		quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, c, s, s, c);
		quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, c, c, s, s);
		quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, c, c, s, s);
		quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, c, s, s, c);
	}

	/** Гладкий эллипсоид (шар). */
	public void ball(float cx, float cy, float cz, float rx, float ry, float rz, Paint paint) {
		ballPart(cx, cy, cz, rx, ry, rz, 0f, 1f, paint);
	}

	public void ball(float cx, float cy, float cz, float rx, float ry, float rz, int c) {
		ball(cx, cy, cz, rx, ry, rz, (u, v) -> c);
	}

	/** Часть эллипсоида по высоте: v0..v1 (0 — верх, 1 — низ). Полушар = 0..0.5. */
	public void ballPart(float cx, float cy, float cz, float rx, float ry, float rz, float v0, float v1, Paint paint) {
		shape(grid(8, 12, 1f, 1f, v0, v1), 8, 12, cx, cy, cz, rx, ry, rz, paint);
	}

	/**
	 * «Скруглённый кубик» (суперэллипсоид): eH — насколько квадратный по кругу (1 — шар, 0.2 — почти кубик),
	 * eV — то же по высоте. v0..v1 — часть по высоте (0 — верх, 1 — низ). Хорошо облегает квадратную голову.
	 */
	public void blob(float cx, float cy, float cz, float rx, float ry, float rz, float eH, float eV, float v0, float v1, Paint paint) {
		shape(grid(8, 20, eH, eV, v0, v1), 8, 20, cx, cy, cz, rx, ry, rz, paint);
	}

	/** Сетка единичной фигуры считается один раз и потом берётся из памяти: x,y,z, nx,ny,nz, u,v. */
	private static final java.util.Map<String, float[]> GRIDS = new java.util.concurrent.ConcurrentHashMap<>();

	private static float spow(float v, float e) {
		return e == 1f ? v : Math.signum(v) * (float) Math.pow(Math.abs(v), e);
	}

	private static float[] upos(float eH, float eV, float u, float v) {
		float th = v * MathHelper.PI, ph = u * MathHelper.TAU;
		float st = spow(MathHelper.sin(th), eV), ct = spow(MathHelper.cos(th), eV);
		return new float[]{st * spow(MathHelper.cos(ph), eH), -ct, st * spow(MathHelper.sin(ph), eH)};
	}

	private static float[] grid(int lat, int lon, float eH, float eV, float v0, float v1) {
		String key = lat + ":" + lon + ":" + eH + ":" + eV + ":" + v0 + ":" + v1;
		return GRIDS.computeIfAbsent(key, k -> {
			float[] g = new float[(lat + 1) * (lon + 1) * 8];
			for (int i = 0; i <= lat; i++) {
				float v = v0 + (v1 - v0) * i / lat;
				for (int j = 0; j <= lon; j++) {
					float u = j / (float) lon;
					float[] p = upos(eH, eV, u, v);
					float[] nrm;
					if (eH == 1f && eV == 1f) nrm = p;
					else {
						float d = 0.01f;
						float[] a = upos(eH, eV, u + d, v), b = upos(eH, eV, u - d, v);
						float[] c = upos(eH, eV, u, Math.min(1f, v + d)), e = upos(eH, eV, u, Math.max(0f, v - d));
						float tx = a[0] - b[0], ty = a[1] - b[1], tz = a[2] - b[2];
						float sx = c[0] - e[0], sy = c[1] - e[1], sz = c[2] - e[2];
						nrm = new float[]{ty * sz - tz * sy, tz * sx - tx * sz, tx * sy - ty * sx};
						if (nrm[0] * p[0] + nrm[1] * p[1] + nrm[2] * p[2] < 0) { nrm[0] = -nrm[0]; nrm[1] = -nrm[1]; nrm[2] = -nrm[2]; }
						if (nrm[0] * nrm[0] + nrm[1] * nrm[1] + nrm[2] * nrm[2] < 1e-10f) nrm = new float[]{0, v < 0.5f ? -1 : 1, 0};
					}
					int o = (i * (lon + 1) + j) * 8;
					g[o] = p[0]; g[o + 1] = p[1]; g[o + 2] = p[2];
					g[o + 3] = nrm[0]; g[o + 4] = nrm[1]; g[o + 5] = nrm[2];
					g[o + 6] = u; g[o + 7] = v;
				}
			}
			return g;
		});
	}

	private void shape(float[] g, int lat, int lon, float cx, float cy, float cz, float rx, float ry, float rz, Paint paint) {
		int n = (lat + 1) * (lon + 1);
		float[] pts = new float[n * 7];
		for (int k = 0; k < n; k++) {
			int o = k * 8, w = k * 7;
			float nx = g[o + 3] / rx, ny = g[o + 4] / ry, nz = g[o + 5] / rz;
			float l = MathHelper.sqrt(nx * nx + ny * ny + nz * nz);
			if (l < 1e-8f) l = 1;
			pts[w] = cx + g[o] * rx; pts[w + 1] = cy + g[o + 1] * ry; pts[w + 2] = cz + g[o + 2] * rz;
			pts[w + 3] = nx / l; pts[w + 4] = ny / l; pts[w + 5] = nz / l;
			pts[w + 6] = Float.intBitsToFloat(paint.at(g[o + 6], g[o + 7]));
		}
		for (int i = 0; i < lat; i++) {
			for (int j = 0; j < lon; j++) {
				int a = i * (lon + 1) + j, b = (i + 1) * (lon + 1) + j, c = b + 1, d = a + 1;
				float[] q = new float[28];
				System.arraycopy(pts, a * 7, q, 0, 7);
				System.arraycopy(pts, b * 7, q, 7, 7);
				System.arraycopy(pts, c * 7, q, 14, 7);
				System.arraycopy(pts, d * 7, q, 21, 7);
				quads.add(q);
			}
		}
	}

	/** Цилиндр/конус вдоль оси Y: от y0 (радиус r0) до y1 (радиус r1). */
	public void tube(float cx, float y0, float cz, float r0, float y1, float r1, int c0, int c1, boolean caps) {
		int seg = 14;
		float slope = (r0 - r1) / Math.max(0.001f, Math.abs(y1 - y0)) * Math.signum(y1 - y0);
		for (int j = 0; j < seg; j++) {
			float pa = j * MathHelper.TAU / seg, pb = (j + 1) * MathHelper.TAU / seg;
			float ca = MathHelper.cos(pa), sa = MathHelper.sin(pa), cb = MathHelper.cos(pb), sb = MathHelper.sin(pb);
			float[] q = new float[28];
			float ny = -slope, l;
			l = MathHelper.sqrt(1 + ny * ny);
			vert(q, 0, cx + ca * r0, y0, cz + sa * r0, ca / l, ny / l, sa / l, c0);
			vert(q, 1, cx + ca * r1, y1, cz + sa * r1, ca / l, ny / l, sa / l, c1);
			vert(q, 2, cx + cb * r1, y1, cz + sb * r1, cb / l, ny / l, sb / l, c1);
			vert(q, 3, cx + cb * r0, y0, cz + sb * r0, cb / l, ny / l, sb / l, c0);
			quads.add(q);
			if (caps) {
				if (r0 > 0) tri(cx, y0, cz, cx + cb * r0, y0, cz + sb * r0, cx + ca * r0, y0, cz + sa * r0, c0);
				if (r1 > 0) tri(cx, y1, cz, cx + ca * r1, y1, cz + sa * r1, cx + cb * r1, y1, cz + sb * r1, c1);
			}
		}
	}

	/** Тор (бублик) в плоскости XZ. */
	public void ring(float cx, float cy, float cz, float big, float small, Paint paint) {
		int a = 20, b = 6;
		for (int i = 0; i < a; i++) {
			float ua = i / (float) a, ub = (i + 1) / (float) a;
			for (int j = 0; j < b; j++) {
				float va = j / (float) b, vb = (j + 1) / (float) b;
				float[] q = new float[28];
				tp(q, 0, cx, cy, cz, big, small, ua, va, paint);
				tp(q, 1, cx, cy, cz, big, small, ua, vb, paint);
				tp(q, 2, cx, cy, cz, big, small, ub, vb, paint);
				tp(q, 3, cx, cy, cz, big, small, ub, va, paint);
				quads.add(q);
			}
		}
	}

	private void tp(float[] q, int i, float cx, float cy, float cz, float big, float small, float u, float v, Paint paint) {
		float p = u * MathHelper.TAU, t = v * MathHelper.TAU;
		float nx = MathHelper.cos(t) * MathHelper.cos(p), ny = MathHelper.sin(t), nz = MathHelper.cos(t) * MathHelper.sin(p);
		float x = cx + (big + small * MathHelper.cos(t)) * MathHelper.cos(p);
		float z = cz + (big + small * MathHelper.cos(t)) * MathHelper.sin(p);
		vert(q, i, x, cy + small * ny, z, nx, ny, nz, paint.at(u, v));
	}

	/** Перо/лист: вытянутый ромб от (0,0,0) вдоль +X длиной len и шириной w, с переходом цвета от основания к кончику. */
	public void feather(float len, float w, int base, int tip) {
		shape(grid(5, 10, 1f, 1f, 0f, 1f), 5, 10, len / 2, 0, 0, len / 2, w / 2, 0.25f,
				(u, v) -> mix(base, tip, Math.max(0f, MathHelper.cos(u * MathHelper.TAU))));
	}

	// ------------------------------------------------------------ цвет

	public static int shade(int c, float k) {
		int a = c >>> 24, r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)),
				b = Math.min(255, (int) ((c & 255) * k));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	public static int mix(int a, int b, float t) {
		t = MathHelper.clamp(t, 0, 1);
		int aa = (int) MathHelper.lerp(t, a >>> 24, b >>> 24);
		int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
		int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
		int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
		return (aa << 24) | (r << 16) | (g << 8) | bl;
	}

	/** Мех: лёгкий «шум» цвета, чтобы не было плоской заливки. */
	public static Paint fur(int c, float amount) {
		return (u, v) -> {
			int h = (int) (u * 997 + v * 613) * 1103515245;
			float n = ((h >>> 16) & 255) / 255f;
			return shade(c, 1f - amount / 2 + n * amount);
		};
	}

	/** Сверху светлее, снизу темнее. */
	public static Paint grad(int top, int bottom) {
		return (u, v) -> mix(top, bottom, v);
	}

	// ------------------------------------------------------------ вывод

	public void flush() {
		if (quads.isEmpty()) return;
		final List<float[]> list = quads;
		final int l = light;
		quads = new ArrayList<>();
		if (queue != null) {
			queue.getBatchingQueue(0).submitCustom(ms, LAYER, (entry, vc) -> emit(entry, vc, list, l));
		} else {
			emit(ms.peek(), provider.getBuffer(LAYER), list, l);
		}
	}

	private static void emit(MatrixStack.Entry e, VertexConsumer vc, List<float[]> list, int light) {
		for (float[] q : list) {
			for (int i = 0; i < 4; i++) {
				int o = i * 7;
				vc.vertex(e, q[o], q[o + 1], q[o + 2]).color(Float.floatToRawIntBits(q[o + 6])).texture(0.5f, 0.5f)
						.overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, q[o + 3], q[o + 4], q[o + 5]);
			}
		}
	}
}
