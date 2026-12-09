package com.v1n41k.v1ntools.mixin;

import net.minecraft.client.option.SimpleOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Прямой доступ к значению настройки. Нужен для «Ночного взора»:
 * обычный setValue не даёт поставить яркость выше 100%.
 */
@Mixin(SimpleOption.class)
public interface SimpleOptionAccessor {
	@Accessor("value")
	void v1ntools$setValue(Object value);
}
