package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * Elytra Swap: по кнопке надевается элитра (нагрудник уходит на её место), ты подпрыгиваешь
 * и сразу раскрываешь крылья, а фейерверки (если есть) берутся в левую руку.
 * Повторное нажатие — обратно надеть нагрудник.
 */
public class ElytraSwapModule extends Module {
	public static KeyBinding KEY;
	private static final int CHEST_SLOT = 6, OFFHAND_BUTTON = 40;

	private final List<Setting> settings;
	private int phase;      // 0 — ничего, 1..N — шаги взлёта
	private int phaseTicks;

	public ElytraSwapModule() {
		super("Elytra Swap", "Кнопка — элитра и сразу полёт", Category.UTIL);
		settings = List.of(
				new Setting.Bind("Кнопка", () -> KEY),
				new Setting.Toggle("Сразу взлетать", () -> c().autoFly, v -> c().autoFly = v),
				new Setting.Toggle("Фейерверки в левую руку", () -> c().fireworks, v -> c().fireworks = v)
		);
	}

	private static Config.ElytraSwapSettings c() { return Config.INSTANCE.elytraSwap; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Нажми — наденешь элитру и полетишь.", "Ещё раз — обратно нагрудник.",
				"Кнопку можно сменить ниже (любая, и мышь тоже).");
	}

	public boolean isBusy() { return phase > 0; }

	/** В начале тика, до того как игра обработает прыжок. */
	public void onStartTick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.interactionManager == null) { phase = 0; return; }

		while (KEY != null && KEY.wasPressed()) {
			if (!isEnabled() || mc.currentScreen != null) continue;
			if (p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) putChestplateBack(mc, p);
			else equipElytra(mc, p);
		}
		if (phase > 0) takeOff(mc, p);
	}

	// ======================================================================== надеть / снять

	private void equipElytra(MinecraftClient mc, ClientPlayerEntity p) {
		int slot = findSlot(p, s -> s.isOf(Items.ELYTRA) && s.getDamage() < s.getMaxDamage() - 1);
		if (slot < 0) {
			say(mc, "Нет элитры в инвентаре", Formatting.RED);
			return;
		}
		swapWithChest(mc, p, slot);
		if (c().fireworks) takeFireworks(mc, p);
		if (c().autoFly) {
			phase = 1;
			phaseTicks = 0;
		}
		say(mc, "Элитра надета", Formatting.AQUA);
	}

	private void putChestplateBack(MinecraftClient mc, ClientPlayerEntity p) {
		phase = 0;
		int slot = findSlot(p, ElytraSwapModule::isChestplate);
		if (slot < 0) {
			say(mc, "Нет нагрудника в инвентаре", Formatting.GRAY);
			return;
		}
		swapWithChest(mc, p, slot);
		say(mc, "Нагрудник надет", Formatting.GRAY);
	}

	private static boolean isChestplate(ItemStack s) {
		if (s.isEmpty() || s.isOf(Items.ELYTRA)) return false;
		EquippableComponent eq = s.get(DataComponentTypes.EQUIPPABLE);
		return eq != null && eq.slot() == EquipmentSlot.CHEST;
	}

	/** Номер слота в окне инвентаря игрока (9–35 — рюкзак, 36–44 — хотбар) или -1. */
	private static int findSlot(ClientPlayerEntity p, java.util.function.Predicate<ItemStack> test) {
		var inv = p.getInventory();
		for (int i = 0; i < 9; i++) if (test.test(inv.getStack(i))) return 36 + i;
		for (int i = 9; i < 36; i++) if (test.test(inv.getStack(i))) return i;
		return -1;
	}

	/** Меняем предмет в слоте и то, что надето на грудь: взять → положить на грудь → вернуть старое. */
	private static void swapWithChest(MinecraftClient mc, ClientPlayerEntity p, int slot) {
		int sync = p.playerScreenHandler.syncId;
		mc.interactionManager.clickSlot(sync, slot, 0, SlotActionType.PICKUP, p);
		mc.interactionManager.clickSlot(sync, CHEST_SLOT, 0, SlotActionType.PICKUP, p);
		mc.interactionManager.clickSlot(sync, slot, 0, SlotActionType.PICKUP, p);
	}

	private static void takeFireworks(MinecraftClient mc, ClientPlayerEntity p) {
		if (p.getOffHandStack().isOf(Items.FIREWORK_ROCKET)) return;
		int slot = findSlot(p, s -> s.isOf(Items.FIREWORK_ROCKET));
		if (slot < 0) return; // нет фейерверков — ничего не берём
		mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, OFFHAND_BUTTON, SlotActionType.SWAP, p);
	}

	// ======================================================================== взлёт

	/**
	 * На земле: прыжок → ждём, пока начнём падать вниз → второе нажатие прыжка (как двойной пробел),
	 * игра сама раскрывает крылья. В воздухе — сразу второе нажатие.
	 */
	private void takeOff(MinecraftClient mc, ClientPlayerEntity p) {
		KeyBinding jump = mc.options.jumpKey;
		phaseTicks++;
		switch (phase) {
			case 1 -> {
				if (p.isGliding()) { phase = 0; return; }
				if (p.isOnGround()) { jump.setPressed(true); phase = 2; }
				else { jump.setPressed(false); phase = 3; }
				phaseTicks = 0;
			}
			case 2 -> { // отпускаем прыжок и ждём верхней точки
				jump.setPressed(false);
				if (!p.isOnGround() && p.getVelocity().y < 0.15) { phase = 4; phaseTicks = 0; }
				else if (phaseTicks > 20) phase = 0;
			}
			case 3 -> { phase = 4; phaseTicks = 0; } // в воздухе: один тик «отпущено»
			case 4 -> { jump.setPressed(true); phase = 5; phaseTicks = 0; }
			case 5 -> {
				jump.setPressed(false);
				if (p.isGliding() || phaseTicks > 3) phase = 0;
			}
			default -> phase = 0;
		}
	}

	private static void say(MinecraftClient mc, String text, Formatting color) {
		mc.inGameHud.setOverlayMessage(Text.literal(text).formatted(color), false);
	}
}
