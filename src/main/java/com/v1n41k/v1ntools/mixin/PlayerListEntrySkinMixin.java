package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.skin.SkinService;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Подставляет скин и плащ V1nVisuals вместо обычных. */
@Mixin(PlayerListEntry.class)
public class PlayerListEntrySkinMixin {
	@Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
	private void v1ntools$customSkin(CallbackInfoReturnable<SkinTextures> cir) {
		SkinTextures original = cir.getReturnValue();
		if (original == null) return;
		SkinTextures replaced = SkinService.apply((PlayerListEntry) (Object) this, original);
		if (replaced != original) cir.setReturnValue(replaced);
	}
}
