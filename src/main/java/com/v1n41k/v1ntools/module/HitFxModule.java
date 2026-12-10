package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import java.util.Random;

/** Красивые частицы при ударе: искры при крите, отдельный эффект при полностью заряженном ударе. */
public class HitFxModule extends Module {
	private final List<Setting> settings;
	private final Random random = new Random();

	public HitFxModule() {
		super("Частицы удара", "Искры при крите и сильном ударе", Category.VISUAL);
		settings = List.of(
				new Setting.Slider("Количество", 25, 200, 25, () -> c().amount, v -> c().amount = v, v -> v + "%")
		);
	}

	private static Config.HitFxSettings c() { return Config.INSTANCE.hitFx; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	public void register() {
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (player != mc.player || !(entity instanceof LivingEntity)) return ActionResult.PASS;
			float charge = player.getAttackCooldownProgress(0.5f);
			boolean crit = charge > 0.9f && player.fallDistance > 0 && !player.isOnGround() && !player.isClimbing()
					&& !player.isTouchingWater() && !player.hasVehicle() && !player.isSprinting();
			Modules.DAMAGE.onPlayerAttack(entity, crit);
			if (isEnabled()) burst(world, entity, crit, charge >= 0.95f);
			return ActionResult.PASS;
		});
	}

	private void burst(net.minecraft.world.World world, Entity target, boolean crit, boolean full) {
		if (!crit && !full) return;
		Vec3d c = target.getBoundingBox().getCenter();
		int n = Math.round((crit ? 18 : 10) * c().amount / 100f);
		for (int i = 0; i < n; i++) {
			double vx = (random.nextDouble() - 0.5) * 0.6, vy = random.nextDouble() * 0.45, vz = (random.nextDouble() - 0.5) * 0.6;
			ParticleEffect type = crit ? (i % 3 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.CRIT) : ParticleTypes.ENCHANTED_HIT;
			world.addParticleClient(type, false, true, c.x + vx * 0.5, c.y + vy * 0.5, c.z + vz * 0.5, vx * 0.5, vy * 0.6, vz * 0.5);
		}
	}

	@SuppressWarnings("unused")
	private static boolean isPlayer(Entity e) { return e instanceof PlayerEntity; }
}
