package com.v1n41k.v1ntools.cosmetic;

import com.v1n41k.v1ntools.skin.SkinService;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Питомцы ходят по миру сами: бегут за хозяином, стоят на земле, запрыгивают на блок,
 * падают с обрыва. Летающие (дракончик, пчёлка) парят у плеча.
 */
public final class Pets {
	private Pets() {}

	private static final class Pet {
		String id;
		double x, y, z, px, py, pz;
		double vy;
		float yaw, pyaw;
		float walk, pwalk;
		float speed, pspeed;
		int age;
	}

	private static final Map<UUID, Pet> PETS = new HashMap<>();

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Pets::tick);
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(Pets::render);
	}

	private static boolean flying(String id) {
		return id.equals("dragon") || id.equals("bee");
	}

	private static void tick(MinecraftClient mc) {
		ClientWorld world = mc.world;
		if (world == null || mc.player == null) {
			PETS.clear();
			return;
		}
		Map<UUID, Boolean> seen = new HashMap<>();
		for (PlayerEntity p : world.getPlayers()) {
			if (p.isSpectator() || p.squaredDistanceTo(mc.player) > 64 * 64) continue;
			SkinService.Cosmetic c = SkinService.cosmeticsOf(p.getName().getString());
			if (c == null || c.pet().isEmpty()) continue;
			seen.put(p.getUuid(), true);
			Pet pet = PETS.computeIfAbsent(p.getUuid(), k -> spawn(p));
			if (!c.pet().equals(pet.id)) {
				Pet n = spawn(p);
				n.id = c.pet();
				PETS.put(p.getUuid(), n);
				pet = n;
			}
			pet.id = c.pet();
			step(world, p, pet);
		}
		for (Iterator<UUID> it = PETS.keySet().iterator(); it.hasNext(); ) if (!seen.containsKey(it.next())) it.remove();
	}

	private static Pet spawn(PlayerEntity p) {
		Pet pet = new Pet();
		Vec3d t = target(p, false);
		pet.x = pet.px = t.x;
		pet.y = pet.py = p.getY();
		pet.z = pet.pz = t.z;
		pet.yaw = pet.pyaw = p.getBodyYaw();
		return pet;
	}

	/** Место рядом с хозяином: чуть сбоку и сзади. */
	private static Vec3d target(PlayerEntity p, boolean fly) {
		float yaw = p.getBodyYaw() * MathHelper.RADIANS_PER_DEGREE;
		double side = fly ? 0.75 : 1.0, back = fly ? 0.35 : 0.7;
		double fx = -MathHelper.sin(yaw), fz = MathHelper.cos(yaw);
		double rx = -fz, rz = fx;
		return new Vec3d(p.getX() + rx * side - fx * back, p.getY() + (fly ? 1.0 : 0), p.getZ() + rz * side - fz * back);
	}

	private static void step(ClientWorld world, PlayerEntity owner, Pet pet) {
		pet.px = pet.x; pet.py = pet.y; pet.pz = pet.z;
		pet.pyaw = pet.yaw; pet.pwalk = pet.walk; pet.pspeed = pet.speed;
		pet.age++;
		boolean fly = flying(pet.id);
		Vec3d t = target(owner, fly);

		double dx = t.x - pet.x, dz = t.z - pet.z;
		double dist = Math.sqrt(dx * dx + dz * dz);
		if (dist > 14 || Math.abs(t.y - pet.y) > 10 || owner.isGliding()) {
			// хозяин улетел далеко — питомец догоняет «прыжком»
			pet.x = pet.px = t.x; pet.z = pet.pz = t.z; pet.y = pet.py = fly ? t.y : owner.getY();
			pet.vy = 0;
			pet.speed = 0;
			return;
		}
		double moved = 0;
		if (dist > 0.3) {
			Vec3d ov = owner.getVelocity();
			double ownerSpeed = Math.sqrt(ov.x * ov.x + ov.z * ov.z);
			double max = Math.max(0.12, ownerSpeed * 1.15 + 0.02) + Math.max(0, dist - 2.5) * 0.08;
			double stepLen = Math.min(dist - 0.25, max);
			double nx = pet.x + dx / dist * stepLen, nz = pet.z + dz / dist * stepLen;
			if (!fly && blocked(world, nx, pet.y, nz)) {
				// стена выше одного блока — пробуем обойти по одной оси
				if (!blocked(world, nx, pet.y, pet.z)) nz = pet.z;
				else if (!blocked(world, pet.x, pet.y, nz)) nx = pet.x;
				else { nx = pet.x; nz = pet.z; }
			}
			moved = Math.sqrt((nx - pet.x) * (nx - pet.x) + (nz - pet.z) * (nz - pet.z));
			if (moved > 0.01) {
				float want = (float) (MathHelper.atan2(nz - pet.z, nx - pet.x) * MathHelper.DEGREES_PER_RADIAN) - 90f;
				pet.yaw = approachAngle(pet.yaw, want, 25f);
			}
			pet.x = nx; pet.z = nz;
		} else {
			pet.yaw = approachAngle(pet.yaw, owner.getBodyYaw(), 6f);
		}

		if (fly) {
			pet.y += (t.y - pet.y) * 0.25;
		} else {
			double ground = groundBelow(world, pet.x, pet.y + 1.1, pet.z, 6);
			if (Double.isNaN(ground)) {
				pet.y += (owner.getY() - pet.y) * 0.3;
				pet.vy = 0;
			} else if (ground > pet.y) {
				pet.y = Math.min(ground, pet.y + 0.5); // запрыгнул на ступеньку
				pet.vy = 0;
			} else {
				pet.vy = Math.max(-1.5, pet.vy - 0.08);
				pet.y = Math.max(ground, pet.y + pet.vy);
				if (pet.y <= ground) pet.vy = 0;
			}
		}
		pet.speed = (float) Math.min(1.0, moved * 5.0);
		pet.walk += (float) (moved * 6.0);
	}

	private static float approachAngle(float from, float to, float maxStep) {
		float d = MathHelper.wrapDegrees(to - from);
		return from + MathHelper.clamp(d, -maxStep, maxStep);
	}

	/** Высота верха твёрдого блока под точкой, или NaN если пусто на depth блоков. */
	private static double groundBelow(ClientWorld w, double x, double y, double z, int depth) {
		BlockPos.Mutable bp = new BlockPos.Mutable();
		int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
		for (int by = MathHelper.floor(y); by >= MathHelper.floor(y) - depth; by--) {
			bp.set(bx, by, bz);
			BlockState st = w.getBlockState(bp);
			VoxelShape sh = st.getCollisionShape(w, bp);
			if (!sh.isEmpty()) {
				double top = by + sh.getMax(Direction.Axis.Y);
				if (top <= y + 0.01) return top;
			}
		}
		return Double.NaN;
	}

	/** Стена: блок на уровне головы питомца (через ступеньку в 1 блок он перешагнёт). */
	private static boolean blocked(ClientWorld w, double x, double y, double z) {
		BlockPos bp = BlockPos.ofFloored(x, y + 1.05, z);
		return !w.getBlockState(bp).getCollisionShape(w, bp).isEmpty();
	}

	private static void render(WorldRenderContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || PETS.isEmpty()) return;
		float td = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d cam = ctx.worldState().cameraRenderState.pos;
		MatrixStack ms = ctx.matrices();
		for (Pet pet : PETS.values()) {
			if (pet.id == null || pet.id.isEmpty()) continue;
			double x = MathHelper.lerp(td, pet.px, pet.x), y = MathHelper.lerp(td, pet.py, pet.y), z = MathHelper.lerp(td, pet.pz, pet.z);
			float yaw = pet.pyaw + MathHelper.wrapDegrees(pet.yaw - pet.pyaw) * td;
			float walk = MathHelper.lerp(td, pet.pwalk, pet.walk);
			float speed = MathHelper.lerp(td, pet.pspeed, pet.speed);
			int light = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(x, y + 0.3, z));
			ms.push();
			ms.translate(x - cam.x, y - cam.y, z - cam.z);
			ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - yaw));
			ms.scale(-1f, -1f, 1f);
			ms.translate(0f, -1.501f, 0f);
			ms.scale(1f / 16f, 1f / 16f, 1f / 16f);
			Draw d = new Draw(ctx.consumers(), ms, light);
			Models.pet(d, pet.id, pet.age + td, walk, speed);
			d.flush();
			ms.pop();
		}
	}
}
