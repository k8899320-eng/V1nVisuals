package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.module.Modules;
import net.minecraft.client.option.InactivityFpsLimiter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ограничивает FPS, когда окно игры не в фокусе (свернул в браузер/Discord). */
@Mixin(InactivityFpsLimiter.class)
public class InactivityFpsLimiterMixin {
	@Inject(method = "update", at = @At("RETURN"), cancellable = true)
	private void v1ntools$limitInBackground(CallbackInfoReturnable<Integer> cir) {
		int limit = Modules.PERF.backgroundLimit();
		if (limit > 0 && cir.getReturnValueI() > limit) {
			cir.setReturnValue(limit);
		}
	}
}
