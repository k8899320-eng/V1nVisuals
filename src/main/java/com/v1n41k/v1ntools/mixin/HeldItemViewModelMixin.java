package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.module.Modules;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** «Руки»: сдвиг, размер и поворот предметов от первого лица. */
@Mixin(HeldItemRenderer.class)
public class HeldItemViewModelMixin {
	private static final String TARGET = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V";

	@Inject(method = TARGET, at = @At("HEAD"), cancellable = true, require = 0)
	private void v1ntools$pushViewModel(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
										float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
										OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
		if (Modules.CINEMA.hideHand()) {
			ci.cancel(); // кино-режим: рук не видно (push не делаем — RETURN тоже не вызовется)
			return;
		}
		matrices.push();
		Modules.VIEW_MODEL.apply(matrices, player, hand);
	}

	@Inject(method = TARGET, at = @At("RETURN"), require = 0)
	private void v1ntools$popViewModel(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
									   float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
									   OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
		matrices.pop();
	}
}
