package com.v1n41k.v1ntools.shulker;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Шалкер из инвентаря (ПКМ по нему в инвентаре). Работает в одиночной игре:
 * встроенный сервер открывает окно шалкера, а содержимое сразу записывается обратно в предмет.
 */
public class ShulkerServer implements ModInitializer {

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.playC2S().register(OpenShulkerPayload.ID, OpenShulkerPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(OpenShulkerPayload.ID,
				(payload, context) -> open(context.player(), payload.slot()));
	}

	public static boolean isShulker(ItemStack stack) {
		return !stack.isEmpty() && stack.getCount() == 1
				&& stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
	}

	private static void open(ServerPlayerEntity player, int index) {
		if (index < 0 || index > 35) return;
		ItemStack stack = player.getInventory().getStack(index);
		if (!isShulker(stack)) return;
		if (!player.currentScreenHandler.getCursorStack().isEmpty()) return;

		SimpleInventory inv = new SimpleInventory(27);
		stack.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT).copyTo(inv.getHeldStacks());
		inv.addListener(i -> save(stack, inv));
		player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
				(syncId, playerInv, p) -> new Handler(syncId, playerInv, inv, stack, index), stack.getName()));
	}

	private static void save(ItemStack stack, SimpleInventory inv) {
		stack.set(DataComponentTypes.CONTAINER, ContainerComponent.fromStacks(inv.getHeldStacks()));
	}

	/** Окно шалкера, где сам шалкер в инвентаре трогать нельзя (чтобы ничего не потерять и не задюпать). */
	private static final class Handler extends ShulkerBoxScreenHandler {
		private final SimpleInventory inv;
		private final ItemStack stack;
		private final int index;
		private final int locked;

		Handler(int syncId, PlayerInventory playerInv, SimpleInventory inv, ItemStack stack, int index) {
			super(syncId, playerInv, inv);
			this.inv = inv;
			this.stack = stack;
			this.index = index;
			// 0..26 — шалкер, 27..53 — рюкзак (слоты 9..35), 54..62 — хотбар (0..8)
			this.locked = index < 9 ? 54 + index : 27 + index - 9;
		}

		@Override
		public boolean canUse(PlayerEntity player) {
			return player.getInventory().getStack(index) == stack && !stack.isEmpty();
		}

		@Override
		public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity player) {
			if (slotIndex == locked || (actionType == SlotActionType.SWAP && index < 9 && button == index)) {
				syncState(); // вернуть картинку у игрока как было
				return;
			}
			super.onSlotClick(slotIndex, button, actionType, player);
			save(stack, inv);
		}

		@Override
		public void onClosed(PlayerEntity player) {
			super.onClosed(player);
			save(stack, inv);
		}
	}
}
