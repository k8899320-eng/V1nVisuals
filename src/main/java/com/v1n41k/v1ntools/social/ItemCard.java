package com.v1n41k.v1ntools.social;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Карточка предмета для чата: «смотри, какой меч выбил». Формат: id|кол-во|название|зачарования через «;». */
public final class ItemCard {
	public record Card(ItemStack icon, String name, List<String> enchants) {}

	private ItemCard() {}

	public static String encode(ItemStack stack) {
		String id = Registries.ITEM.getId(stack.getItem()).toString();
		String name = stack.getName().getString().replace("|", "/");
		List<String> ench = new ArrayList<>();
		for (var e : stack.getEnchantments().getEnchantmentEntries()) {
			ench.add(Enchantment.getName(e.getKey(), e.getIntValue()).getString().replace("|", "/").replace(";", ","));
		}
		String body = id + "|" + stack.getCount() + "|" + name + "|" + String.join(";", ench);
		return body.length() > 300 ? body.substring(0, 300) : body;
	}

	public static Card decode(String body) {
		String[] p = body.split("\\|", -1);
		if (p.length < 3) return null;
		Identifier iid = Identifier.tryParse(p[0]);
		Item item = iid != null ? Registries.ITEM.get(iid) : net.minecraft.item.Items.BARRIER;
		int count = 1;
		try { count = Math.max(1, Integer.parseInt(p[1])); } catch (NumberFormatException ignored) {}
		List<String> ench = new ArrayList<>();
		if (p.length > 3 && !p[3].isBlank()) for (String s : p[3].split(";")) ench.add(s);
		return new Card(new ItemStack(item, Math.min(count, 99)), p[2], ench);
	}
}
