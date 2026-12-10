package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.cinema.CinemaCamera;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Кино-режим: мышь задаёт, куда плавно повернуть камеру, а не поворачивает её сразу. */
@Mixin(Entity.class)
public class CinemaLookMixin {
	@Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true, require = 0)
	private void v1ntools$smoothLook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		if (CinemaCamera.onLook((Entity) (Object) this, cursorDeltaX, cursorDeltaY)) ci.cancel();
	}
}
