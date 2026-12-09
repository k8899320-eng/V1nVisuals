package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.module.Modules;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Зум: колёсико во время зума меняет силу приближения, а не слот хотбара. */
@Mixin(Mouse.class)
public class ZoomScrollMixin {
	@Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
	private void v1ntools$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (Modules.ZOOM.onScroll(vertical)) ci.cancel();
	}
}
