package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.social.SocialService;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Creeper Save: нажал Y — разворачиваешься к ближайшему криперу, щит сам берётся в левую руку
 * (из хотбара или инвентаря) и держится поднятым, пока крипер не взорвётся или не отойдёт.
 * Срабатывает только по нажатию Y.
 */
public class CreeperSaveModule extends Module {
	public static KeyBinding KEY;
	private static final int OFFHAND_BUTTON = 40;

	private final List<Setting> settings;
	private CreeperEntity target;
	private int activeTicks, calmTicks, afterTicks;
	private boolean active;

	public CreeperSaveModule() {
		super("Creeper Save", "Y — щит против крипера", Category.UTIL);
		settings = List.of(
				new Setting.Slider("Искать крипера в радиусе", 4, 16, 1, () -> c().range, v -> c().range = v, v -> v + " бл."),
				new Setting.Toggle("Поворачиваться к криперу", () -> c().turn, v -> c().turn = v),
				new Setting.Toggle("Брать щит из инвентаря", () -> c().fromInventory, v -> c().fromInventory = v)
		);
	}

	private static Config.CreeperSaveSettings c() { return Config.INSTANCE.creeperSave; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; if (!on) stop(MinecraftClient.getInstance()); }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Y — повернуться к криперу и закрыться щитом.", "Щит держится, пока крипер не взорвётся.",
				"Если кто-то звонит и крипера нет — Y примет звонок.");
	}

	public boolean isBusy() { return active; }

	/** Для демо-режима: как будто нажали Y. */
	public void trigger(MinecraftClient mc) {
		if (mc.player != null && !active) start(mc, mc.player);
	}

	/** В начале тика: нажатие Y, поворот и удержание щита. */
	public void onStartTick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.interactionManager == null || mc.world == null) {
			active = false;
			target = null;
			return;
		}
		while (KEY != null && KEY.wasPressed()) {
			if (active) { stop(mc); continue; }      // повторное нажатие — отмена
			if (isEnabled() && start(mc, p)) continue;
			if (SocialService.ringingForMe()) SocialService.acceptCall();
			else if (isEnabled()) say(mc, "Рядом нет крипера");
		}
		if (active) tickActive(mc, p);
	}

	private boolean start(MinecraftClient mc, ClientPlayerEntity p) {
		CreeperEntity best = null;
		double bestScore = Double.MAX_VALUE;
		double r = c().range;
		for (Entity e : mc.world.getEntities()) {
			if (!(e instanceof CreeperEntity cr) || !cr.isAlive()) continue;
			double d = cr.distanceTo(p);
			if (d > r) continue;
			boolean fusing = cr.isIgnited() || cr.getFuseSpeed() > 0 || cr.getLerpedFuseTime(1f) > 0;
			double score = d - (fusing ? 100 : 0); // шипящий крипер — в первую очередь
			if (score < bestScore) { bestScore = score; best = cr; }
		}
		if (best == null) return false;

		if (!p.getOffHandStack().isOf(Items.SHIELD) && !takeShield(mc, p)) {
			say(mc, "Нет щита!");
			return true;
		}
		target = best;
		active = true;
		raiseCooldown = 0;
		activeTicks = calmTicks = afterTicks = 0;
		return true;
	}

	/** Перекладываем щит в левую руку (то же, что навести на него в инвентаре и нажать F). */
	private boolean takeShield(MinecraftClient mc, ClientPlayerEntity p) {
		var inv = p.getInventory();
		int last = c().fromInventory ? 36 : 9;
		for (int i = 0; i < last; i++) {
			ItemStack s = inv.getStack(i);
			if (!s.isOf(Items.SHIELD)) continue;
			int screenSlot = i < 9 ? 36 + i : i;
			mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, screenSlot, OFFHAND_BUTTON, SlotActionType.SWAP, p);
			return true;
		}
		return false;
	}

	private void tickActive(MinecraftClient mc, ClientPlayerEntity p) {
		activeTicks++;

		// цель взорвалась или исчезла — ищем следующего шипящего крипера рядом
		if (target == null || target.isRemoved() || !target.isAlive()) {
			CreeperEntity next = findFusing(mc, p);
			if (next != null) {
				target = next;
				afterTicks = 0;
			} else {
				// держим щит ещё полсекунды после взрыва (осколки, второй взрыв), потом опускаем
				holdShield(mc, p);
				if (++afterTicks > 10) stop(mc);
				return;
			}
		}
		CreeperEntity cr = target;
		boolean fusing = isFusing(cr);
		calmTicks = fusing ? 0 : calmTicks + 1;
		// крипер передумал взрываться (отошёл) — ждём 3 секунды, вдруг снова зашипит
		if (calmTicks > 60) {
			CreeperEntity next = findFusing(mc, p);
			if (next == null) { stop(mc); return; }
			target = cr = next;
			calmTicks = 0;
		}
		if (activeTicks > 300 || cr.distanceTo(p) > c().range + 10) {
			stop(mc);
			return;
		}

		if (c().turn) aimAt(p, cr);
		holdShield(mc, p);
	}

	private static boolean isFusing(CreeperEntity cr) {
		return cr.isIgnited() || cr.getFuseSpeed() > 0 || cr.getLerpedFuseTime(1f) > 0;
	}

	/** Ближайший шипящий крипер рядом (или null). */
	private CreeperEntity findFusing(MinecraftClient mc, ClientPlayerEntity p) {
		CreeperEntity best = null;
		double bd = c().range + 4;
		for (Entity e : mc.world.getEntities()) {
			if (e instanceof CreeperEntity cr && cr.isAlive() && isFusing(cr) && cr.distanceTo(p) < bd) {
				bd = cr.distanceTo(p);
				best = cr;
			}
		}
		return best;
	}

	/** Щит заблокирован поднятым: опустить его может только сам Creeper Save (или повторное Y). */
	public boolean locksShield(net.minecraft.entity.player.PlayerEntity player) {
		return active && player == MinecraftClient.getInstance().player;
	}

	private int raiseCooldown;

	private void holdShield(MinecraftClient mc, ClientPlayerEntity p) {
		// пока ПКМ «зажата», игра сама щит не опускает
		mc.options.useKey.setPressed(true);
		if (!p.getOffHandStack().isOf(Items.SHIELD)) return;
		boolean shieldUp = p.isUsingItem() && p.getActiveItem().isOf(Items.SHIELD);
		if (raiseCooldown > 0) raiseCooldown--;
		if (!shieldUp && raiseCooldown == 0) {
			// щит опустился (урон, сервер, ел что-то) — поднимаем снова, но не чаще раза в 5 тиков
			if (p.isUsingItem()) {
				active = false;               // чтобы наша же блокировка не мешала прервать еду
				mc.interactionManager.stopUsingItem(p);
				active = true;
			}
			mc.interactionManager.interactItem(p, Hand.OFF_HAND);
			raiseCooldown = 5;
		}
	}

	private void aimAt(ClientPlayerEntity p, CreeperEntity cr) {
		Vec3d eye = p.getEyePos();
		Vec3d to = cr.getBoundingBox().getCenter();
		double dx = to.x - eye.x, dy = to.y - eye.y, dz = to.z - eye.z;
		double h = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, h));
		if (com.v1n41k.v1ntools.cinema.CinemaCamera.active()) {
			// кино-режим: поворачиваем через плавную камеру
			float cy0 = com.v1n41k.v1ntools.cinema.CinemaCamera.targetYaw();
			com.v1n41k.v1ntools.cinema.CinemaCamera.setTarget(cy0 + MathHelper.wrapDegrees(yaw - cy0), pitch);
			return;
		}
		// плавно, но быстро: за 2–3 тика
		float cy = p.getYaw();
		float ny = cy + MathHelper.wrapDegrees(yaw - cy) * 0.6f;
		float np = p.getPitch() + (pitch - p.getPitch()) * 0.6f;
		p.setYaw(ny);
		p.setPitch(MathHelper.clamp(np, -90f, 90f));
		p.setHeadYaw(ny);
	}

	private void stop(MinecraftClient mc) {
		if (!active) return;
		active = false;
		target = null;
		ClientPlayerEntity p = mc.player;
		boolean physical = physicallyPressed(mc, mc.options.useKey);
		mc.options.useKey.setPressed(physical);
		if (p != null && mc.interactionManager != null && !physical && p.isUsingItem() && p.getActiveHand() == Hand.OFF_HAND) {
			mc.interactionManager.stopUsingItem(p);
		}
	}

	/** Зажата ли на самом деле кнопка (мыши или клавиатуры), назначенная на действие. */
	private static boolean physicallyPressed(MinecraftClient mc, KeyBinding kb) {
		InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(kb);
		long h = mc.getWindow().getHandle();
		if (key.getCategory() == InputUtil.Type.MOUSE) return GLFW.glfwGetMouseButton(h, key.getCode()) == GLFW.GLFW_PRESS;
		if (key.getCategory() == InputUtil.Type.KEYSYM) return InputUtil.isKeyPressed(mc.getWindow(), key.getCode());
		return false;
	}

	private static void say(MinecraftClient mc, String text) {
		mc.inGameHud.setOverlayMessage(Text.literal(text).formatted(Formatting.YELLOW), false);
	}
}
