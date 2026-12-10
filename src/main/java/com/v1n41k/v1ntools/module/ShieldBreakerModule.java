package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

import java.util.List;

/**
 * Пробитие щита: держишь любой меч, наводишься на противника и жмёшь ПКМ —
 * мод на мгновение берёт топор (из хотбара или инвентаря), бьёт им (топор ломает щит)
 * и сразу возвращает меч.
 * ПКМ перехватывается только когда прицел на существе — есть/ставить щит во второй руке можно как обычно.
 */
public class ShieldBreakerModule extends Module {
	private final List<Setting> settings;

	// что вернуть на следующем тике
	private int restoreSlot = -1, swappedFrom = -1, swappedTo = -1;
	private int waitTicks;

	public ShieldBreakerModule() {
		super("Пробитие щита", "Меч + ПКМ — удар топором", Category.UTIL);
		settings = List.of(
				new Setting.Toggle("Только если щит поднят", () -> c().onlyBlocking, v -> c().onlyBlocking = v),
				new Setting.Toggle("Брать топор из инвентаря", () -> c().fromInventory, v -> c().fromInventory = v)
		);
	}

	private static Config.ShieldBreakSettings c() { return Config.INSTANCE.shieldBreak; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Держи меч, наведись на врага, жми ПКМ.", "Нужен любой топор в хотбаре или инвентаре.");
	}

	private static String id(ItemStack s) {
		return s.isEmpty() ? "" : Registries.ITEM.getId(s.getItem()).getPath();
	}

	private static boolean isSword(ItemStack s) { return id(s).endsWith("_sword"); }

	private static boolean isAxe(ItemStack s) { return id(s).endsWith("_axe"); }

	/** Вызывается в начале каждого тика — до того, как игра сама обработает нажатия. */
	public void onStartTick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.interactionManager == null) return;

		// возвращаем меч после удара
		if (restoreSlot >= 0 || swappedFrom >= 0) {
			if (--waitTicks > 0) return;
			if (swappedFrom >= 0) {
				mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, swappedFrom, swappedTo, SlotActionType.SWAP, p);
			}
			if (restoreSlot >= 0) p.getInventory().setSelectedSlot(restoreSlot);
			restoreSlot = swappedFrom = swappedTo = -1;
			return;
		}

		if (!isEnabled() || mc.currentScreen != null || Modules.WATER_MLG.isBusy() || Modules.CREEPER_SAVE.isBusy()) return;
		if (!isSword(p.getMainHandStack())) return;
		HitResult hit = mc.crosshairTarget;
		if (!(hit instanceof EntityHitResult eh) || hit.getType() != HitResult.Type.ENTITY) return;
		Entity target = eh.getEntity();
		if (!(target instanceof LivingEntity le)) return;
		if (c().onlyBlocking && !le.isBlocking()) return;
		if (!mc.options.useKey.isPressed()) return;

		PlayerInventory inv = p.getInventory();
		int axe = -1;
		for (int i = 0; i < 9; i++) if (isAxe(inv.getStack(i))) { axe = i; break; }
		int selected = inv.getSelectedSlot();

		if (axe >= 0) {
			restoreSlot = selected;
			inv.setSelectedSlot(axe);
		} else if (c().fromInventory) {
			for (int i = 9; i < 36; i++) {
				if (isAxe(inv.getStack(i))) {
					mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, i, selected, SlotActionType.SWAP, p);
					swappedFrom = i;
					swappedTo = selected;
					break;
				}
			}
			if (swappedFrom < 0) return;
		} else {
			return;
		}

		// съедаем нажатие ПКМ, чтобы игра не делала ничего другого
		while (mc.options.useKey.wasPressed()) { }
		mc.options.useKey.setPressed(false);

		mc.interactionManager.attackEntity(p, target);
		p.swingHand(Hand.MAIN_HAND);
		waitTicks = 2;
	}
}
