package com.v1n41k.v1ntools.mixin;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PersistentProjectileEntity.class)
public interface PersistentProjectileAccessor {
	@Invoker("isInGround")
	boolean v1n$isInGround();
}
