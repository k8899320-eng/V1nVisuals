package com.v1n41k.v1ntools.shulker;

import com.v1n41k.v1ntools.mixin.HandledScreenAccessor;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;

/** ПКМ по шалкеру в инвентаре — открыть его, не ставя на землю. Всегда включено. */
public final class ShulkerClient {
	private ShulkerClient() {}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof HandledScreen<?> hs) || screen instanceof CreativeInventoryScreen) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !tryOpen(client, hs, click.button()));
		});
	}

	private static boolean tryOpen(MinecraftClient mc, HandledScreen<?> hs, int button) {
		if (button != 1 || mc.player == null) return false;
		Slot slot = ((HandledScreenAccessor) hs).v1ntools$getFocusedSlot();
		if (slot == null || !(slot.inventory instanceof PlayerInventory)) return false;
		int idx = slot.getIndex();
		if (idx < 0 || idx > 35) return false;
		if (!ShulkerServer.isShulker(slot.getStack())) return false;
		if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) return false;
		if (!ClientPlayNetworking.canSend(OpenShulkerPayload.ID)) return false;
		ClientPlayNetworking.send(new OpenShulkerPayload(idx));
		return true;
	}
}
