package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.component.ComponentType;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Наковальня: в подсказке к предмету видно, сколько раз его уже чинили/зачаровывали на наковальне
 * и сколько ещё можно, пока игра не скажет «Слишком дорого!».
 *
 * Как считает игра: каждый раз на наковальне «штраф» предмета растёт как 0, 1, 3, 7, 15, 31...
 * Если штраф двух предметов + стоимость работы ≥ 40 уровней — «Слишком дорого!».
 */
public class AnvilModule extends Module {
	private static ComponentType<?> repairCost;

	public AnvilModule() {
		super("Наковальня", "Штраф ремонта в подсказке предмета", Category.UTIL);
	}

	private static Config.AnvilSettings c() { return Config.INSTANCE.anvil; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return List.of(); }

	@Override
	public List<String> infoLines() {
		return List.of("Наведи на вещь в инвентаре — внизу подсказки", "будет «Наковальня: использовано N раз».");
	}

	public void register() {
		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			if (isEnabled()) addLines(stack, lines);
		});
	}

	private static int penalty(ItemStack stack) {
		if (repairCost == null) repairCost = Registries.DATA_COMPONENT_TYPE.get(Identifier.ofVanilla("repair_cost"));
		if (repairCost == null) return 0;
		Object v = stack.get(repairCost);
		return v instanceof Integer i ? i : 0;
	}

	private static void addLines(ItemStack stack, List<Text> lines) {
		if (stack.isEmpty() || !(stack.isDamageable() || stack.hasEnchantments())) return;
		int p = penalty(stack);
		int uses = 0;
		while ((1 << uses) - 1 < p && uses < 31) uses++;
		// следующая операция сделает штраф таким:
		int next = p * 2 + 1;
		Formatting color;
		String hint;
		if (p >= 39) { color = Formatting.RED; hint = "уже «Слишком дорого!»"; }
		else if (next >= 39 || p >= 15) { color = Formatting.GOLD; hint = "осталось 1–2 раза, потом «Слишком дорого!»"; }
		else { color = Formatting.GREEN; hint = "можно ещё чинить"; }
		lines.add(Text.literal("Наковальня: использовано " + uses + " раз, штраф " + p + " ур.").formatted(Formatting.GRAY));
		lines.add(Text.literal("  " + hint).formatted(color));
	}
}
