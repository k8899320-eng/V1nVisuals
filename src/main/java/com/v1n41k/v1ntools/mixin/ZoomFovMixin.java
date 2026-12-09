package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.module.Modules;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Зум: уменьшаем угол обзора. */
@Mixin(GameRenderer.class)
public class ZoomFovMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void v1ntools$zoomFov(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		float d = Modules.ZOOM.fovDivisor();
		if (d > 1.001f) cir.setReturnValue(cir.getReturnValue() / d);
	}
}
