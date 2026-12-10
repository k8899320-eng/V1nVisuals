package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.mixin.HandledScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Быстрые сундуки: рядом с сундуком, бочкой, шалкером, воронкой, раздатчиком —
 * две кнопки: «Забрать всё» (всё из хранилища в инвентарь) и «Сложить всё» (весь инвентарь в хранилище).
 */
public class QuickChestModule extends Module {
	private final List<Setting> settings;

	public QuickChestModule() {
		super("Быстрые сундуки", "Забрать/сложить всё одной кнопкой", Category.UTIL);
		settings = List.of(
				new Setting.Toggle("Сложить и хотбар тоже", () -> c().includeHotbar, v -> c().includeHotbar = v)
		);
	}

	private static Config.QuickChestSettings c() { return Config.INSTANCE.quickChest; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Открой сундук, бочку или шалкер —", "справа появятся кнопки «Забрать всё» и «Сложить всё».");
	}

	private static boolean isStorage(Screen s) {
		return s instanceof GenericContainerScreen || s instanceof ShulkerBoxScreen
				|| s instanceof HopperScreen || s instanceof Generic3x3ContainerScreen;
	}

	public void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!isEnabled() || !isStorage(screen)) return;
			HandledScreen<?> hs = (HandledScreen<?>) screen;
			HandledScreenAccessor acc = (HandledScreenAccessor) hs;
			int bw = 82, bh = 18;
			int x = acc.v1ntools$getX() + acc.v1ntools$getBackgroundWidth() + 4;
			if (x + bw > w - 2) x = Math.max(2, acc.v1ntools$getX() - bw - 4); // не влезает справа — ставим слева
			int y = acc.v1ntools$getY() + 4;
			Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("⬇ Забрать всё"), b -> move(client, hs, true))
					.dimensions(x, y, bw, bh).build());
			Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("⬆ Сложить всё"), b -> move(client, hs, false))
					.dimensions(x, y + bh + 3, bw, bh).build());
		});
	}

	/** take = true: из хранилища в инвентарь; false: из инвентаря в хранилище. Как Shift+клик по каждому слоту. */
	private static void move(MinecraftClient mc, HandledScreen<?> hs, boolean take) {
		if (mc.player == null || mc.interactionManager == null) return;
		ScreenHandler h = hs.getScreenHandler();
		for (Slot slot : h.slots) {
			if (!slot.hasStack()) continue;
			boolean playerSlot = slot.inventory instanceof PlayerInventory;
			if (take == playerSlot) continue;
			if (!take && !c().includeHotbar && slot.getIndex() < 9) continue; // хотбар (0–8) не трогаем
			mc.interactionManager.clickSlot(h.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
		}
	}
}
