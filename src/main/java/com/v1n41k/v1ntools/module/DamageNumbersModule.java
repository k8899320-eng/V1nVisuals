package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Цифры урона: над мобом всплывает, сколько у него сняли. Критический удар — жёлтым. */
public class DamageNumbersModule extends Module {
	private static final float LIFE = 1.1f;

	private final List<Setting> settings;
	private final Map<Integer, Float> lastHealth = new HashMap<>();
	private final List<Popup> popups = new ArrayList<>();
	private final Random random = new Random();
	private long lastCritMs;
	private int lastCritTarget = -1;

	private record Popup(double x, double y, double z, String text, int color, long start, float drift) {}

	public DamageNumbersModule() {
		super("Цифры урона", "Сколько урона нанесено", Category.VISUAL);
		settings = List.of(
				new Setting.Toggle("Только по тем, кого бью я", () -> c().onlyMine, v -> c().onlyMine = v),
				new Setting.Choice("Показывать", new String[]{"Единицы здоровья", "Сердечки"}, () -> c().hearts ? 1 : 0, v -> c().hearts = v == 1)
		);
	}

	private static Config.DamageSettings c() { return Config.INSTANCE.damage; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	/** Из обработчика удара: запоминаем, что по этому существу был крит. */
	public void onPlayerAttack(Entity target, boolean crit) {
		if (crit) {
			lastCritMs = System.currentTimeMillis();
			lastCritTarget = target.getId();
		}
		recentTargets.put(target.getId(), System.currentTimeMillis());
	}

	private final Map<Integer, Long> recentTargets = new HashMap<>();

	@Override
	public void tick(MinecraftClient mc) {
		if (!isEnabled() || mc.world == null || mc.player == null) {
			lastHealth.clear();
			return;
		}
		long now = System.currentTimeMillis();
		recentTargets.values().removeIf(t -> now - t > 1500);
		Map<Integer, Float> seen = new HashMap<>();
		for (Entity e : mc.world.getEntities()) {
			if (!(e instanceof LivingEntity le) || e == mc.player || e.squaredDistanceTo(mc.player) > 40 * 40) continue;
			float hp = le.getHealth();
			Float prev = lastHealth.get(e.getId());
			seen.put(e.getId(), hp);
			if (prev == null) continue;
			float dmg = prev - hp;
			if (dmg < 0.05f) continue;
			if (c().onlyMine && !recentTargets.containsKey(e.getId())) continue;
			boolean crit = lastCritTarget == e.getId() && now - lastCritMs < 600;
			String text = c().hearts ? "-" + fmt(dmg / 2f) + "❤" : "-" + fmt(dmg);
			int color = crit ? 0xFFFFD24A : 0xFFFF5B5B;
			popups.add(new Popup(e.getX() + (random.nextDouble() - 0.5) * 0.4, e.getY() + e.getHeight() + 0.25,
					e.getZ() + (random.nextDouble() - 0.5) * 0.4, text, color, now, (random.nextFloat() - 0.5f) * 0.4f));
		}
		lastHealth.clear();
		lastHealth.putAll(seen);
		while (popups.size() > 40) popups.remove(0);
	}

	private static String fmt(float v) {
		return Math.abs(v - Math.round(v)) < 0.05f ? String.valueOf(Math.round(v)) : String.format("%.1f", v);
	}

	/** Рисуем поверх мира: переводим точку из мира в экран (как метки). */
	public void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientPlayerEntity p = mc.player;
		if (!isEnabled() || p == null || popups.isEmpty() || Modules.CINEMA.hidesHud()) return;
		long now = System.currentTimeMillis();
		float pd = tick.getTickProgress(false);
		Vec3d eye = p.getCameraPosVec(pd);
		double yaw = Math.toRadians(p.getYaw(pd)), pitch = Math.toRadians(p.getPitch(pd));
		double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
		double ux = -Math.sin(yaw) * Math.sin(pitch), uy = Math.cos(pitch), uz = Math.cos(yaw) * Math.sin(pitch);
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		double fov = mc.options.getFov().getValue() / Math.max(1f, Modules.ZOOM.currentZoom());
		double k = (sh / 2.0) / Math.tan(Math.toRadians(fov) / 2);

		Iterator<Popup> it = popups.iterator();
		while (it.hasNext()) {
			Popup pp = it.next();
			float age = (now - pp.start()) / 1000f;
			if (age > LIFE) { it.remove(); continue; }
			double dx = pp.x() - eye.x, dy = pp.y() + age * 0.9 - eye.y, dz = pp.z() - eye.z;
			double zc = dx * fx + dy * fy + dz * fz;
			if (zc < 0.3) continue;
			double xc = dx * rx + dz * rz, yc = dx * ux + dy * uy + dz * uz;
			float sx = (float) (sw / 2.0 + xc / zc * k) + pp.drift() * age * 30;
			float sy = (float) (sh / 2.0 - yc / zc * k);
			float scale = (float) MathHelper.clamp(6.0 / zc, 0.6, 1.6) * (age < 0.12f ? 0.6f + age / 0.12f * 0.6f : 1.2f - Math.min(0.2f, (age - 0.12f)));
			int alpha = (int) (255 * Math.min(1f, (LIFE - age) / 0.35f));
			int color = (alpha << 24) | (pp.color() & 0xFFFFFF);
			Matrix3x2fStack m = ctx.getMatrices();
			m.pushMatrix();
			m.translate(sx, sy);
			m.scale(scale, scale);
			int tw = mc.textRenderer.getWidth(pp.text());
			ctx.drawText(mc.textRenderer, pp.text(), -tw / 2, -4, color, true);
			m.popMatrix();
		}
	}
}
