package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.mixin.PersistentProjectileAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ChargedProjectilesComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.ExperienceBottleEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.EggItem;
import net.minecraft.item.EnderPearlItem;
import net.minecraft.item.ExperienceBottleItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SnowballItem;
import net.minecraft.item.ThrowablePotionItem;
import net.minecraft.item.TridentItem;
import net.minecraft.item.WindChargeItem;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Траектории: куда полетит стрела, трезубец, перл, снежок, яйцо, зелье, бутылёк опыта, заряд ветра.
 * Показывает свои броски, прицел других игроков (лук, арбалет, трезубец) и уже летящие снаряды.
 * Считается та же физика, что и в игре: скорость, гравитация, сопротивление воздуха и воды.
 */
public class TrajectoriesModule extends Module {
	private static final int OWN = 0xFF8A9BEA, ENEMY = 0xFFFF6B6B, FLYING = 0xFFFFD36B;
	private static final int MAX_STEPS = 400;

	private final List<Setting> settings;

	/** Параметры полёта: скорость, сдвиг угла вверх, гравитация, сопротивление. */
	private record Ballistics(double speed, float pitchOffset, double gravity, double drag, double waterDrag, double size) {}

	public TrajectoriesModule() {
		super("Траектории", "Куда полетит стрела, перл и т.д.", Category.VISUAL);
		settings = List.of(
				new Setting.Toggle("Мои броски", () -> c().own, v -> c().own = v),
				new Setting.Toggle("Прицел других игроков", () -> c().others, v -> c().others = v),
				new Setting.Toggle("Перлы и снежки в руках у других", () -> c().othersThrowables, v -> c().othersThrowables = v),
				new Setting.Toggle("Летящие снаряды", () -> c().flying, v -> c().flying = v),
				new Setting.Slider("Толщина линии", 1, 5, 1, () -> c().width, v -> c().width = v, v -> String.valueOf(v))
		);
	}

	private static Config.TrajSettings c() { return Config.INSTANCE.traj; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Синяя линия — твой бросок, красная — прицел", "других игроков, жёлтая — летящие снаряды.");
	}

	public void register() {
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(this::render);
	}

	// ================================================================ какое оружие

	private static Ballistics forItem(ItemStack stack, LivingEntity user, Hand hand) {
		Item item = stack.getItem();
		if (item instanceof BowItem) {
			if (!user.isUsingItem() || user.getActiveHand() != hand) return null;
			float pull = BowItem.getPullProgress(user.getItemUseTime());
			if (pull < 0.1f) return null;
			return new Ballistics(pull * 3.0, 0, 0.05, 0.99, 0.6, 0.5);
		}
		if (item instanceof CrossbowItem) {
			if (!CrossbowItem.isCharged(stack)) return null;
			ChargedProjectilesComponent charged = stack.get(DataComponentTypes.CHARGED_PROJECTILES);
			if (charged != null && charged.contains(Items.FIREWORK_ROCKET)) return new Ballistics(1.6, 0, 0, 1.0, 1.0, 0.25);
			return new Ballistics(3.15, 0, 0.05, 0.99, 0.6, 0.5);
		}
		if (item instanceof TridentItem) {
			if (!user.isUsingItem() || user.getActiveHand() != hand || user.getItemUseTime() < 10) return null;
			return new Ballistics(2.5, 0, 0.05, 0.99, 0.99, 0.5);
		}
		if (item instanceof EnderPearlItem || item instanceof SnowballItem || item instanceof EggItem)
			return new Ballistics(1.5, 0, 0.03, 0.99, 0.8, 0.25);
		if (item instanceof ThrowablePotionItem) return new Ballistics(0.5, -20, 0.05, 0.99, 0.8, 0.25);
		if (item instanceof ExperienceBottleItem) return new Ballistics(0.7, -20, 0.07, 0.99, 0.8, 0.25);
		if (item instanceof WindChargeItem) return new Ballistics(1.5, 0, 0, 1.0, 1.0, 0.3125);
		return null;
	}

	private static boolean isThrowable(Item item) {
		return item instanceof EnderPearlItem || item instanceof SnowballItem || item instanceof EggItem
				|| item instanceof ThrowablePotionItem || item instanceof ExperienceBottleItem || item instanceof WindChargeItem;
	}

	private static Ballistics forEntity(Entity e) {
		if (e instanceof PersistentProjectileEntity a && ((PersistentProjectileAccessor) a).v1n$isInGround()) return null;
		if (e instanceof TridentEntity) return new Ballistics(0, 0, 0.05, 0.99, 0.99, 0.5);
		if (e instanceof PersistentProjectileEntity) return new Ballistics(0, 0, 0.05, 0.99, 0.6, 0.5);
		if (e instanceof PotionEntity) return new Ballistics(0, 0, 0.05, 0.99, 0.8, 0.25);
		if (e instanceof ExperienceBottleEntity) return new Ballistics(0, 0, 0.07, 0.99, 0.8, 0.25);
		if (e instanceof ThrownEntity) return new Ballistics(0, 0, 0.03, 0.99, 0.8, 0.25);
		return null;
	}

	// ================================================================ физика

	private record Path(List<Vec3d> points, HitResult hit) {}

	// путь пересчитываем, только если прицел/позиция заметно изменились (или прошёл тик)
	private static final java.util.Map<Integer, Object[]> CACHE = new java.util.HashMap<>();

	private static Path cached(World world, Entity shooter, Vec3d pos, Vec3d vel, Ballistics b) {
		Object[] c = CACHE.get(shooter.getId());
		long tick = world.getTime();
		if (c != null && (long) c[3] == tick && ((Vec3d) c[0]).squaredDistanceTo(pos) < 1e-4 && ((Vec3d) c[1]).squaredDistanceTo(vel) < 1e-6)
			return (Path) c[2];
		Path p = simulate(world, shooter, pos, vel, b);
		if (CACHE.size() > 64) CACHE.clear();
		CACHE.put(shooter.getId(), new Object[]{pos, vel, p, tick});
		return p;
	}

	private static Path simulate(World world, Entity shooter, Vec3d pos, Vec3d vel, Ballistics b) {
		List<Vec3d> pts = new ArrayList<>();
		pts.add(pos);
		HitResult hit = null;
		for (int i = 0; i < MAX_STEPS; i++) {
			Vec3d next = pos.add(vel);
			BlockHitResult bh = world.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER,
					RaycastContext.FluidHandling.NONE, shooter));
			Vec3d end = bh.getType() != HitResult.Type.MISS ? bh.getPos() : next;

			Box box = new Box(pos, end).expand(1.0 + b.size());
			EntityHitResult eh = ProjectileUtil.raycast(shooter, pos, end, box,
					e -> !e.isSpectator() && e.canHit() && e != shooter && !(e instanceof ProjectileEntity),
					pos.squaredDistanceTo(end) + 1);
			if (eh != null) { pts.add(eh.getPos()); hit = eh; break; }
			if (bh.getType() != HitResult.Type.MISS) { pts.add(bh.getPos()); hit = bh; break; }

			pts.add(next);
			pos = next;
			boolean water = !world.getFluidState(net.minecraft.util.math.BlockPos.ofFloored(pos)).isEmpty();
			vel = vel.multiply(water ? b.waterDrag() : b.drag()).add(0, -b.gravity(), 0);
			if (pos.y < world.getBottomY() - 64) break;
		}
		return new Path(pts, hit);
	}

	/** Направление броска, как считает игра (ProjectileEntity.setVelocity). */
	private static Vec3d direction(float pitch, float yaw) {
		double p = Math.toRadians(pitch), y = Math.toRadians(yaw);
		return new Vec3d(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
	}

	// ================================================================ отрисовка

	private void render(WorldRenderContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!isEnabled() || mc.world == null || mc.player == null) return;
		float td = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d cam = ctx.worldState().cameraRenderState.pos;
		Matrix4f m = ctx.matrices().peek().getPositionMatrix();
		VertexConsumer vc = ctx.consumers().getBuffer(RenderLayers.debugQuads());
		float w = 0.012f * c().width;

		for (PlayerEntity p : mc.world.getPlayers()) {
			boolean self = p == mc.player;
			if (self ? !c().own : !c().others) continue;
			if (!self && (p.isSpectator() || p.squaredDistanceTo(mc.player) > 96 * 96)) continue;
			for (Hand hand : Hand.values()) {
				ItemStack stack = p.getStackInHand(hand);
				if (stack.isEmpty()) continue;
				if (!self && isThrowable(stack.getItem()) && !c().othersThrowables) continue;
				Ballistics b = forItem(stack, p, hand);
				if (b == null) continue;
				drawShot(mc, vc, m, cam, p, hand, b, td, self, w);
				break; // один бросок на игрока — как и в игре
			}
		}

		if (c().flying) {
			for (Entity e : mc.world.getEntities()) {
				if (!(e instanceof ProjectileEntity) || e.squaredDistanceTo(mc.player) > 128 * 128) continue;
				Ballistics b = forEntity(e);
				if (b == null || e.getVelocity().lengthSquared() < 1e-4) continue;
				Entity owner = ((ProjectileEntity) e).getOwner();
				Path path = simulate(mc.world, owner != null ? owner : e, e.getLerpedPos(td), e.getVelocity(), b);
				drawPath(vc, m, cam, path, null, FLYING, w);
			}
		}
	}

	private static void drawShot(MinecraftClient mc, VertexConsumer vc, Matrix4f m, Vec3d cam, PlayerEntity p,
								 Hand hand, Ballistics b, float td, boolean self, float w) {
		float pitch = p.getPitch(td), yaw = p.getYaw(td);
		Vec3d start = p.getCameraPosVec(td).subtract(0, 0.1, 0);
		Vec3d vel = direction(pitch + b.pitchOffset(), yaw).multiply(b.speed());
		if (self) {
			// игра добавляет к снаряду скорость самого игрока (по вертикали — только в полёте)
			Vec3d mv = p.getVelocity();
			vel = vel.add(mv.x, p.isOnGround() ? 0 : mv.y, mv.z);
		}
		Path path = cached(mc.world, p, start, vel, b);

		// в первом лице линия «выходит из руки», а не из глаз
		Vec3d handOffset = null;
		if (self && mc.options.getPerspective().isFirstPerson()) {
			boolean right = (p.getMainArm() == Arm.RIGHT) == (hand == Hand.MAIN_HAND);
			Vec3d fwd = direction(pitch, yaw);
			Vec3d side = direction(0, yaw + 90);
			Vec3d up = fwd.crossProduct(side).normalize();
			handOffset = side.multiply(right ? -0.22 : 0.22).add(up.multiply(-0.12)).add(fwd.multiply(0.3));
		}
		drawPath(vc, m, cam, path, handOffset, self ? OWN : ENEMY, w);
	}

	private static void drawPath(VertexConsumer vc, Matrix4f m, Vec3d cam, Path path, Vec3d handOffset, int color, float w) {
		List<Vec3d> pts = path.points();
		if (pts.size() < 2) return;
		int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, bl = color & 0xFF;
		Vec3d origin = pts.get(0);
		double travelled = 0;
		Vec3d prev = shifted(pts.get(0), origin, handOffset, 0);
		for (int i = 1; i < pts.size(); i++) {
			travelled += pts.get(i).distanceTo(pts.get(i - 1));
			Vec3d cur = shifted(pts.get(i), origin, handOffset, travelled);
			// совсем рядом с камерой линию не рисуем: там она раздувается на пол-экрана
			double near = Math.min(prev.distanceTo(cam), cur.distanceTo(cam));
			if (near > 1.2) {
				int a = Math.min(220, 40 + (int) ((near - 1.2) * 60)); // у руки линия прозрачнее
				// вдали линию делаем толще, чтобы её было видно так же хорошо, как вблизи
				float ww = w * (float) Math.max(1.0, Math.min(6.0, near / 3.0));
				ribbon(vc, m, cam, prev, cur, ww, r, g, bl, a);
			}
			prev = cur;
		}
		// отметка, куда попадёт
		HitResult hit = path.hit();
		if (hit instanceof BlockHitResult bh) {
			marker(vc, m, cam, bh.getPos(), bh.getSide(), r, g, bl);
		} else if (hit instanceof EntityHitResult eh) {
			Box box = eh.getEntity().getBoundingBox();
			boxOutline(vc, m, cam, box.expand(0.05), w, 255, 80, 80);
		}
	}

	/** Сдвиг точки к руке: у самого начала полный, через 4 блока — исчезает. */
	private static Vec3d shifted(Vec3d p, Vec3d origin, Vec3d handOffset, double travelled) {
		if (handOffset == null) return p;
		double k = Math.max(0, 1 - travelled / 4.0);
		return p.add(handOffset.multiply(k));
	}

	/** Отрезок-«лента», всегда повёрнутый к камере. */
	private static void ribbon(VertexConsumer vc, Matrix4f m, Vec3d cam, Vec3d a, Vec3d b, float w, int r, int g, int bl, int al) {
		Vec3d dir = b.subtract(a);
		if (dir.lengthSquared() < 1e-8) return;
		Vec3d toCam = a.subtract(cam);
		Vec3d side = dir.crossProduct(toCam);
		if (side.lengthSquared() < 1e-10) return;
		side = side.normalize().multiply(w);
		quad(vc, m, cam, a.add(side), b.add(side), b.subtract(side), a.subtract(side), r, g, bl, al);
	}

	private static void marker(VertexConsumer vc, Matrix4f m, Vec3d cam, Vec3d at, Direction face, int r, int g, int bl) {
		Vec3d n = new Vec3d(face.getOffsetX(), face.getOffsetY(), face.getOffsetZ());
		Vec3d u = Math.abs(n.y) > 0.5 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
		Vec3d v = n.crossProduct(u);
		Vec3d c = at.add(n.multiply(0.01));
		double s = 0.22, t = 0.05;
		// рамка-квадрат
		for (int k = 0; k < 4; k++) {
			double ang = k * Math.PI / 2;
			Vec3d dx = u.multiply(Math.cos(ang)).add(v.multiply(Math.sin(ang)));
			Vec3d dy = u.multiply(-Math.sin(ang)).add(v.multiply(Math.cos(ang)));
			Vec3d o1 = c.add(dx.multiply(s)).add(dy.multiply(-s - t));
			Vec3d o2 = c.add(dx.multiply(s)).add(dy.multiply(s + t));
			Vec3d i2 = c.add(dx.multiply(s - t)).add(dy.multiply(s + t));
			Vec3d i1 = c.add(dx.multiply(s - t)).add(dy.multiply(-s - t));
			quad(vc, m, cam, o1, o2, i2, i1, r, g, bl, 230);
		}
		// точка в центре
		double d = 0.05;
		quad(vc, m, cam, c.add(u.multiply(-d)).add(v.multiply(-d)), c.add(u.multiply(d)).add(v.multiply(-d)),
				c.add(u.multiply(d)).add(v.multiply(d)), c.add(u.multiply(-d)).add(v.multiply(d)), 255, 255, 255, 230);
	}

	private static void boxOutline(VertexConsumer vc, Matrix4f m, Vec3d cam, Box b, float w, int r, int g, int bl) {
		double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
		for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
			ribbon(vc, m, cam, new Vec3d(xs[0], ys[i], zs[j]), new Vec3d(xs[1], ys[i], zs[j]), w, r, g, bl, 230);
			ribbon(vc, m, cam, new Vec3d(xs[i], ys[0], zs[j]), new Vec3d(xs[i], ys[1], zs[j]), w, r, g, bl, 230);
			ribbon(vc, m, cam, new Vec3d(xs[i], ys[j], zs[0]), new Vec3d(xs[i], ys[j], zs[1]), w, r, g, bl, 230);
		}
	}

	/** Четырёхугольник с обеих сторон, чтобы был виден под любым углом. */
	private static void quad(VertexConsumer vc, Matrix4f m, Vec3d cam, Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3,
							 int r, int g, int b, int a) {
		v(vc, m, cam, p0, r, g, b, a); v(vc, m, cam, p1, r, g, b, a); v(vc, m, cam, p2, r, g, b, a); v(vc, m, cam, p3, r, g, b, a);
		v(vc, m, cam, p3, r, g, b, a); v(vc, m, cam, p2, r, g, b, a); v(vc, m, cam, p1, r, g, b, a); v(vc, m, cam, p0, r, g, b, a);
	}

	private static void v(VertexConsumer vc, Matrix4f m, Vec3d cam, Vec3d p, int r, int g, int b, int a) {
		vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(r, g, b, a);
	}
}
