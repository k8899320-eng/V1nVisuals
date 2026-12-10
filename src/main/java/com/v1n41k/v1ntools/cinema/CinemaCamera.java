package com.v1n41k.v1ntools.cinema;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.module.Modules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;

/**
 * Плавная «киношная» камера.
 * Движение мыши не поворачивает голову сразу, а задаёт цель; камера догоняет её
 * мягко и одинаково на любом FPS (считается каждый кадр, а не 20 раз в секунду).
 * Если поворот поменял кто-то другой (Creeper Save, телепорт) — просто принимаем его.
 */
public final class CinemaCamera {
	private static boolean init;
	private static float targetYaw, targetPitch, curYaw, curPitch;
	private static long lastNanos;
	/** Скорость догоняния (для демо можно задать свою). */
	private static float forcedSpeed = -1;

	private CinemaCamera() {}

	public static boolean active() {
		return Modules.CINEMA.smoothCamera() || DemoDirector.running();
	}

	private static float speed() {
		if (forcedSpeed > 0) return forcedSpeed;
		// ползунок 1..10: 1 — очень плавно, 10 — почти без задержки
		return 1.5f + Config.INSTANCE.cinema.smoothness * 1.6f;
	}

	public static void setForcedSpeed(float s) { forcedSpeed = s; }

	/** Из миксина Entity.changeLookDirection. true — поворот забрали себе. */
	public static boolean onLook(Entity e, double dx, double dy) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!active() || e != mc.player) return false;
		if (DemoDirector.running()) return true; // во время съёмки мышь не мешает
		sync(mc.player);
		targetYaw += (float) dx * 0.15f;
		targetPitch = MathHelper.clamp(targetPitch + (float) dy * 0.15f, -90f, 90f);
		return true;
	}

	/** Для демо: куда смотреть. */
	public static void setTarget(float yaw, float pitch) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) sync(mc.player);
		targetYaw = yaw;
		targetPitch = MathHelper.clamp(pitch, -90f, 90f);
	}

	public static float targetYaw() { return targetYaw; }
	public static float targetPitch() { return targetPitch; }

	private static void sync(ClientPlayerEntity p) {
		if (!init || Math.abs(p.getYaw() - curYaw) > 0.01f || Math.abs(p.getPitch() - curPitch) > 0.01f) {
			curYaw = targetYaw = p.getYaw();
			curPitch = targetPitch = p.getPitch();
			init = true;
		}
	}

	/** Каждый кадр, до отрисовки мира. */
	public static void onFrame(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (now - lastNanos) / 1e9f);
		lastNanos = now;
		if (p == null || !active()) {
			init = false;
			return;
		}
		sync(p);
		float k = 1f - (float) Math.exp(-dt * speed());
		curYaw += (targetYaw - curYaw) * k;
		curPitch += (targetPitch - curPitch) * k;
		p.setYaw(curYaw);
		p.setPitch(curPitch);
		p.lastYaw = curYaw;
		p.lastPitch = curPitch;
	}
}
