package com.v1n41k.v1ntools.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Слот под курсором и «клик по слоту» так, как его делает сам экран (работает и в творческом). */
@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
	@Accessor("focusedSlot")
	Slot v1ntools$getFocusedSlot();

	@Accessor("x")
	int v1ntools$getX();

	@Accessor("y")
	int v1ntools$getY();

	@Accessor("backgroundWidth")
	int v1ntools$getBackgroundWidth();

	@Invoker("onMouseClick")
	void v1ntools$onMouseClick(Slot slot, int slotId, int button, SlotActionType actionType);
}
