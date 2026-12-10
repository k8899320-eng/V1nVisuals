package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.module.Modules;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Creeper Save: пока крипер не взорвался, щит нельзя опустить (ни отпусканием ПКМ, ни чем-то ещё). */
@Mixin(ClientPlayerInteractionManager.class)
public class ShieldLockMixin {
	@Inject(method = "stopUsingItem", at = @At("HEAD"), cancellable = true, require = 0)
	private void v1ntools$lockShield(PlayerEntity player, CallbackInfo ci) {
		if (Modules.CREEPER_SAVE.locksShield(player)) ci.cancel();
	}
}
