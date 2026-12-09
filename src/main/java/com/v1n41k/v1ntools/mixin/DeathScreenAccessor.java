package com.v1n41k.v1ntools.mixin;

import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Даёт прочитать текст причины смерти с экрана смерти. */
@Mixin(DeathScreen.class)
public interface DeathScreenAccessor {
	@Accessor("message")
	Text v1ntools$getMessage();
}
