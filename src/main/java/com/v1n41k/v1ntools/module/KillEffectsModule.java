package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Эффекты убийства. Пока один: «Разбитое сердце» — на месте убитого игрока появляется
 * объёмное красное сердце из кубиков, трескается пополам и разлетается на осколки.
 * Работает только на игроках. Всё видно только тебе.
 */
public class KillEffectsModule extends Module {
	private static final String[] EFFECTS = {"Разбитое сердце"};

	// Сердце 9×8 «пикселей», как душа из Undertale
	private static final String[] HEART = {
			".XX...XX.",
			"XXXX.XXXX",
			"XXXXXXXXX",
			"XXXXXXXXX",
			".XXXXXXX.",
			"..XXXXX..",
			"...XXX...",
			"....X....",
	};
	/** Где по строкам проходит трещина (зигзаг): колонки меньше — левая половинка. */
	private static final int[] CRACK = {4, 4, 5, 4, 5, 4, 4, 5};

	private static final float VOX = 0.11f;      // размер кубика в блоках
	private static final float APPEAR = 0.35f, CRACK_AT = 0.6f, SHATTER_AT = 0.95f, END = 2.2f;

	private static final SoundEvent CRACK_SOUND = SoundEvent.of(Identifier.ofVanilla("block.glass.break"));
	private static final SoundEvent SHATTER_SOUND = SoundEvent.of(Identifier.ofVanilla("block.amethyst_block.break"));

	private final List<Setting> settings;
	private final Map<UUID, Long> hits = new HashMap<>();
	private final Set<UUID> handled = new HashSet<>();
	private final List<Fx> active = new ArrayList<>();
	private final Random random = new Random();

	private static final class Fx {
		final double x, y, z;
		final long start = System.nanoTime();
		final float[][] vel; // скорость каждого осколка
		boolean cracked, shattered;

		Fx(double x, double y, double z, Random r) {
			this.x = x; this.y = y; this.z = z;
			vel = new float[HEART.length * 9][];
			for (int i = 0; i < vel.length; i++) {
				vel[i] = new float[]{(r.nextFloat() - 0.5f) * 3.2f, 1.2f + r.nextFloat() * 2.6f,
						(r.nextFloat() - 0.5f) * 3.2f, 0.6f + r.nextFloat() * 0.6f};
			}
		}

		float age() { return (System.nanoTime() - start) / 1e9f; }
	}

	public KillEffectsModule() {
		super("Kill Effects", "Эффект при убийстве игрока", Category.VISUAL);
		settings = List.of(
				new Setting.Choice("Эффект", EFFECTS, () -> c().effect, v -> c().effect = v),
				new Setting.Toggle("Только мои убийства", () -> c().onlyMine, v -> c().onlyMine = v),
				new Setting.Action("Показать пример", null, () -> MinecraftClient.getInstance().player != null, this::preview)
		);
	}

	private static Config.KillFxSettings c() { return Config.INSTANCE.killfx; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Срабатывает, когда умирает игрок, которого ты", "бил последние 4 секунды. «Пример» — проверить.");
	}

	public void register() {
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (entity instanceof PlayerEntity && player == MinecraftClient.getInstance().player) {
				hits.put(entity.getUuid(), System.currentTimeMillis());
			}
			return ActionResult.PASS;
		});
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(this::render);
	}

	private void preview() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		mc.setScreen(null);
		Vec3d look = mc.player.getRotationVector();
		active.add(new Fx(mc.player.getX() + look.x * 3, mc.player.getY(), mc.player.getZ() + look.z * 3, random));
	}

	@Override
	public void tick(MinecraftClient mc) {
		if (mc.world == null || mc.player == null) {
			active.clear();
			handled.clear();
			return;
		}
		if (!isEnabled()) return;
		long now = System.currentTimeMillis();
		hits.values().removeIf(t -> now - t > 10_000);

		for (Entity e : mc.world.getEntities()) {
			if (!(e instanceof PlayerEntity p) || p == mc.player) continue;
			UUID id = p.getUuid();
			if (p.isDead() || p.getHealth() <= 0) {
				if (handled.add(id)) {
					Long t = hits.get(id);
					boolean mine = t != null && now - t < 4000;
					if (mine || !c().onlyMine) active.add(new Fx(p.getX(), p.getY(), p.getZ(), random));
				}
			} else {
				handled.remove(id);
			}
		}

		// звуки
		for (Fx fx : active) {
			float age = fx.age();
			if (!fx.cracked && age >= CRACK_AT) {
				fx.cracked = true;
				mc.getSoundManager().play(PositionedSoundInstance.ui(CRACK_SOUND, 1.6f, 0.6f));
			}
			if (!fx.shattered && age >= SHATTER_AT) {
				fx.shattered = true;
				mc.getSoundManager().play(PositionedSoundInstance.ui(SHATTER_SOUND, 1.3f, 0.8f));
			}
		}
	}

	// ================================================================ отрисовка

	private void render(WorldRenderContext ctx) {
		if (active.isEmpty()) return;
		Vec3d cam = ctx.worldState().cameraRenderState.pos;
		Matrix4f m = ctx.matrices().peek().getPositionMatrix();
		VertexConsumer vc = ctx.consumers().getBuffer(RenderLayers.debugQuads());

		Iterator<Fx> it = active.iterator();
		while (it.hasNext()) {
			Fx fx = it.next();
			float age = fx.age();
			if (age > END) { it.remove(); continue; }
			drawHeart(vc, m, fx, age, cam);
		}
	}

	private static void drawHeart(VertexConsumer vc, Matrix4f m, Fx fx, float age, Vec3d cam) {
		// центр сердца — на уровне груди, сердце смотрит на камеру
		double hx = fx.x, hy = fx.y + 1.3 + Math.min(age, APPEAR) * 0.4, hz = fx.z;
		float fx_ = (float) (cam.x - hx), fz_ = (float) (cam.z - hz);
		float len = (float) Math.sqrt(fx_ * fx_ + fz_ * fz_);
		if (len < 1e-3f) { fx_ = 0; fz_ = 1; len = 1; }
		float[] F = {fx_ / len, 0, fz_ / len};
		float[] U = {0, 1, 0};
		float[] R = {U[1] * F[2] - U[2] * F[1], U[2] * F[0] - U[0] * F[2], U[0] * F[1] - U[1] * F[0]};

		float scale = age < APPEAR ? easeOutBack(age / APPEAR) : 1f;
		float gap = age < CRACK_AT ? 0f : Math.min(1f, (age - CRACK_AT) / 0.15f) * 0.07f;
		float bob = (float) Math.sin(age * 6) * 0.02f;

		float w = 9 * VOX, h = HEART.length * VOX;
		float ox = (float) (hx - cam.x), oy = (float) (hy - cam.y) + bob, oz = (float) (hz - cam.z);

		int idx = 0;
		for (int row = 0; row < HEART.length; row++) {
			for (int col = 0; col < 9; col++, idx++) {
				if (HEART[row].charAt(col) != 'X') continue;
				boolean left = col < CRACK[row];
				float lx = (col * VOX - w / 2 + (left ? -gap : gap)) * scale;
				float ly = ((HEART.length - 1 - row) * VOX - h / 2) * scale;
				float lz = -VOX / 2 * scale;
				float size = VOX * scale;
				float alpha = 1f;

				if (age >= SHATTER_AT) {
					float t = age - SHATTER_AT;
					float[] v = fx.vel[idx];
					lx += v[0] * t * 0.6f;
					lz += v[2] * t * 0.6f;
					ly += v[1] * t - 4.5f * t * t;
					size *= Math.max(0.15f, 1f - t / (END - SHATTER_AT) * v[3]);
					alpha = Math.max(0f, 1f - t / (END - SHATTER_AT));
				}

				boolean shine = row == 1 && (col == 1 || col == 2) || row == 2 && col == 1;
				int r = shine ? 255 : 232, g = shine ? 150 : 28, b = shine ? 165 : 48;
				float bx = ox + R[0] * lx + U[0] * ly + F[0] * lz;
				float by = oy + R[1] * lx + U[1] * ly + F[1] * lz;
				float bz = oz + R[2] * lx + U[2] * ly + F[2] * lz;
				cube(vc, m, bx, by, bz, R, U, F, size, r, g, b, Math.round(alpha * 255));
			}
		}
	}

	private static float easeOutBack(float t) {
		float c1 = 1.70158f, c3 = c1 + 1;
		float u = t - 1;
		return 1 + c3 * u * u * u + c1 * u * u;
	}

	/** Кубик со стороной s; грани по часовой стрелке «снаружи» не видны — порядок вершин против часовой. */
	private static void cube(VertexConsumer vc, Matrix4f m, float x, float y, float z,
							 float[] R, float[] U, float[] F, float s, int r, int g, int b, int a) {
		float[][] c = new float[8][];
		for (int i = 0; i < 2; i++)
			for (int j = 0; j < 2; j++)
				for (int k = 0; k < 2; k++)
					c[i * 4 + j * 2 + k] = new float[]{
							x + (R[0] * i + U[0] * j + F[0] * k) * s,
							y + (R[1] * i + U[1] * j + F[1] * k) * s,
							z + (R[2] * i + U[2] * j + F[2] * k) * s};
		// индекс = i*4 + j*2 + k  (i — вправо, j — вверх, k — к камере)
		face(vc, m, c[1], c[5], c[7], c[3], r, g, b, a, 1.00f); // перед
		face(vc, m, c[4], c[0], c[2], c[6], r, g, b, a, 0.55f); // зад
		face(vc, m, c[5], c[4], c[6], c[7], r, g, b, a, 0.75f); // право
		face(vc, m, c[0], c[1], c[3], c[2], r, g, b, a, 0.75f); // лево
		face(vc, m, c[3], c[7], c[6], c[2], r, g, b, a, 0.90f); // верх
		face(vc, m, c[0], c[4], c[5], c[1], r, g, b, a, 0.50f); // низ
	}

	private static void face(VertexConsumer vc, Matrix4f m, float[] p0, float[] p1, float[] p2, float[] p3,
							 int r, int g, int b, int a, float shade) {
		int rr = Math.round(r * shade), gg = Math.round(g * shade), bb = Math.round(b * shade);
		vc.vertex(m, p0[0], p0[1], p0[2]).color(rr, gg, bb, a);
		vc.vertex(m, p1[0], p1[1], p1[2]).color(rr, gg, bb, a);
		vc.vertex(m, p2[0], p2[1], p2[2]).color(rr, gg, bb, a);
		vc.vertex(m, p3[0], p3[1], p3[2]).color(rr, gg, bb, a);
	}
}
