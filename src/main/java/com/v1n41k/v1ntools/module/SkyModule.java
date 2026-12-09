package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Random;

/**
 * Красивое небо.
 * «Аврора» — переливающееся северное сияние, «Звёзды» — вечерний небосвод с мерцающими звёздами.
 * Всё рисуется лёгкими полупрозрачными плоскостями с аддитивным свечением (как молния),
 * привязанными к камере — поэтому выглядит как бесконечно далёкое небо. Несколько сотен квадов, на FPS не влияет.
 */
public class SkyModule extends Module {
	private static final String[] MODES = {"Аврора", "Звёзды"};
	private static final int STAR_COUNT = 700;

	private final List<Setting> settings;
	private final float[][] stars = new float[STAR_COUNT][];

	public SkyModule() {
		super("Небо", "Северное сияние или звёздный вечер", Category.VISUAL);
		settings = List.of(
				new Setting.Choice("Режим", MODES, () -> c().mode, v -> c().mode = v),
				new Setting.Slider("Яркость", 20, 100, 5, () -> c().brightness, v -> c().brightness = v, v -> v + "%"),
				new Setting.Toggle("Показывать и днём", () -> c().daytime, v -> c().daytime = v)
		);
		// Звёзды генерируются один раз с фиксированным зерном — небо всегда одинаковое.
		Random r = new Random(41L);
		for (int i = 0; i < STAR_COUNT; i++) {
			double y = 0.05 + r.nextDouble() * 0.95;
			double a = r.nextDouble() * Math.PI * 2;
			double h = Math.sqrt(1 - y * y);
			float size = 0.18f + (float) Math.pow(r.nextDouble(), 3) * 0.55f;
			float phase = r.nextFloat() * 6.28f;
			float speed = 0.6f + r.nextFloat() * 2.2f;
			float tint = r.nextFloat();
			stars[i] = new float[]{(float) (Math.cos(a) * h), (float) y, (float) (Math.sin(a) * h), size, phase, speed, tint};
		}
	}

	private static Config.SkySettings c() { return Config.INSTANCE.sky; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	public void register() {
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(this::render);
	}

	/** 0..1 — насколько сейчас «ночь» (с плавными сумерками), с учётом дождя. */
	private float visibility(ClientWorld world) {
		float v;
		if (c().daytime) {
			v = 1f;
		} else {
			long t = Math.floorMod(world.getTimeOfDay(), 24000L);
			if (t >= 13000 && t <= 23000) v = 1f;
			else if (t > 12000 && t < 13000) v = (t - 12000) / 1000f;
			else if (t > 23000) v = 1f - (t - 23000) / 1000f;
			else v = 0f;
		}
		return v * (1f - world.getRainGradient(1f)) * (c().brightness / 100f);
	}

	private void render(WorldRenderContext ctx) {
		if (!isEnabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientWorld world = mc.world;
		if (world == null || !world.getRegistryKey().getValue().toString().equals("minecraft:overworld")) return;
		float vis = visibility(world);
		if (vis <= 0.01f) return;

		float time = (System.currentTimeMillis() % 3_600_000L) / 1000f;
		Matrix4f mat = ctx.matrices().peek().getPositionMatrix();
		VertexConsumer vc = ctx.consumers().getBuffer(RenderLayers.lightning());

		if (c().mode == 0) {
			aurora(vc, mat, time, vis, 0f, 92f, 34f, 140f, new int[]{70, 255, 150}, new int[]{150, 80, 255});
			aurora(vc, mat, time * 0.8f + 40f, vis * 0.75f, 0.9f, 120f, 46f, 110f, new int[]{60, 220, 255}, new int[]{230, 90, 200});
			stars(vc, mat, time, vis * 0.6f);
		} else {
			twilight(vc, mat, vis);
			stars(vc, mat, time, vis);
		}
	}

	/** Одна «занавеска» сияния: дуга вокруг игрока, колышется и переливается. */
	private static void aurora(VertexConsumer vc, Matrix4f m, float t, float vis, float center, float radius,
							   float baseY, float arcDeg, int[] low, int[] high) {
		int seg = 72;
		float arc = (float) Math.toRadians(arcDeg);
		for (int i = 0; i < seg; i++) {
			float a0 = center - arc / 2 + arc * i / seg;
			float a1 = center - arc / 2 + arc * (i + 1) / seg;
			float[] p0 = curtain(a0, t, radius, baseY);
			float[] p1 = curtain(a1, t, radius, baseY);
			float k0 = intensity(a0, t) * vis * edge(i, seg);
			float k1 = intensity(a1, t) * vis * edge(i + 1, seg);
			float mid0 = p0[1] + (p0[2] - p0[1]) * 0.3f, mid1 = p1[1] + (p1[2] - p1[1]) * 0.3f;

			// нижняя яркая полоса
			quad(vc, m, p0[0], p0[1], p0[3], p1[0], p1[1], p1[3], mid1, mid0,
					low, 0.10f * k0, 0.10f * k1, low, 0.55f * k1, 0.55f * k0);
			// верхняя часть уходит в фиолетовый и растворяется
			quad(vc, m, p0[0], mid0, p0[3], p1[0], mid1, p1[3], p1[2], p0[2],
					low, 0.55f * k0, 0.55f * k1, high, 0f, 0f);
		}
	}

	/** {x, низ, верх, z} для угла a. */
	private static float[] curtain(float a, float t, float radius, float baseY) {
		float r = radius + (float) Math.sin(a * 3 + t * 0.35f) * 14 + (float) Math.sin(a * 7 - t * 0.2f) * 5;
		float h = 26 + (float) Math.sin(a * 5 + t * 0.5f) * 9 + (float) Math.sin(a * 11 - t * 0.9f) * 4;
		float x = (float) Math.sin(a) * r;
		float z = -(float) Math.cos(a) * r;
		float y = baseY + (float) Math.sin(a * 2 + t * 0.25f) * 4;
		return new float[]{x, y, y + h, z};
	}

	/** Яркость «лучей» — бегущие полосы вдоль занавеса. */
	private static float intensity(float a, float t) {
		float v = 0.65f + 0.25f * (float) Math.sin(a * 17 - t * 1.6f) + 0.15f * (float) Math.sin(a * 41 + t * 2.3f);
		return Math.max(0f, Math.min(1f, v));
	}

	/** Мягко гасим края дуги. */
	private static float edge(int i, int seg) {
		float e = Math.min(i, seg - i) / (seg * 0.18f);
		return Math.min(1f, e);
	}

	/** Сумеречная полоса у горизонта: тёмно-синий → фиолетовый, для «вечернего» неба. */
	private static void twilight(VertexConsumer vc, Matrix4f m, float vis) {
		int seg = 48;
		float r = 95;
		int[] bottom = {90, 50, 140}, top = {20, 30, 90};
		for (int i = 0; i < seg; i++) {
			float a0 = (float) (Math.PI * 2 * i / seg), a1 = (float) (Math.PI * 2 * (i + 1) / seg);
			float x0 = (float) Math.sin(a0) * r, z0 = -(float) Math.cos(a0) * r;
			float x1 = (float) Math.sin(a1) * r, z1 = -(float) Math.cos(a1) * r;
			quad(vc, m, x0, -6, z0, x1, -6, z1, 22, 22, bottom, 0.35f * vis, 0.35f * vis, top, 0f, 0f);
		}
	}

	private void stars(VertexConsumer vc, Matrix4f m, float t, float vis) {
		float dist = 100;
		for (float[] s : stars) {
			float x = s[0] * dist, y = s[1] * dist, z = s[2] * dist;
			float twinkle = 0.55f + 0.45f * (float) Math.sin(t * s[5] + s[4]);
			float a = vis * twinkle * (0.5f + s[3]);
			int r = 255, g, b;
			if (s[6] < 0.2f) { g = 220; b = 170; }       // тёплые
			else if (s[6] > 0.8f) { r = 190; g = 215; b = 255; } // голубые
			else { g = 250; b = 245; }
			// квадрат, повёрнутый лицевой стороной к игроку (обход против часовой)
			float[] u = perp(s[0], s[1], s[2]);
			float[] dxu = cross(s[0], s[1], s[2], u);
			float[] v = {-dxu[0], -dxu[1], -dxu[2]};
			float k = s[3];
			int ai = Math.round(Math.min(1f, a) * 255);
			vc.vertex(m, x - u[0] * k - v[0] * k, y - u[1] * k - v[1] * k, z - u[2] * k - v[2] * k).color(r, g, b, ai);
			vc.vertex(m, x + u[0] * k - v[0] * k, y + u[1] * k - v[1] * k, z + u[2] * k - v[2] * k).color(r, g, b, ai);
			vc.vertex(m, x + u[0] * k + v[0] * k, y + u[1] * k + v[1] * k, z + u[2] * k + v[2] * k).color(r, g, b, ai);
			vc.vertex(m, x - u[0] * k + v[0] * k, y - u[1] * k + v[1] * k, z - u[2] * k + v[2] * k).color(r, g, b, ai);
		}
	}

	private static float[] perp(float x, float y, float z) {
		// любой вектор, перпендикулярный (x,y,z)
		float ux = -z, uy = 0, uz = x;
		float len = (float) Math.sqrt(ux * ux + uz * uz);
		if (len < 1e-4f) return new float[]{1, 0, 0};
		return new float[]{ux / len, uy, uz / len};
	}

	private static float[] cross(float ax, float ay, float az, float[] b) {
		return new float[]{ay * b[2] - az * b[1], az * b[0] - ax * b[2], ax * b[1] - ay * b[0]};
	}

	/**
	 * Вертикальный четырёхугольник: две нижние точки (x0,yb0,z0),(x1,yb1,z1) и верх на высотах yt1/yt0.
	 * Цвет снизу cBottom с альфами a0/a1, сверху cTop с альфами at1/at0.
	 */
	private static void quad(VertexConsumer vc, Matrix4f m,
							 float x0, float yb0, float z0, float x1, float yb1, float z1, float yt1, float yt0,
							 int[] cBottom, float a0, float a1, int[] cTop, float at1, float at0) {
		vc.vertex(m, x0, yb0, z0).color(cBottom[0], cBottom[1], cBottom[2], alpha(a0));
		vc.vertex(m, x1, yb1, z1).color(cBottom[0], cBottom[1], cBottom[2], alpha(a1));
		vc.vertex(m, x1, yt1, z1).color(cTop[0], cTop[1], cTop[2], alpha(at1));
		vc.vertex(m, x0, yt0, z0).color(cTop[0], cTop[1], cTop[2], alpha(at0));
	}

	private static int alpha(float a) {
		return Math.max(0, Math.min(255, Math.round(a * 255)));
	}
}
