package com.v1n41k.v1ntools.ui;

import com.v1n41k.v1ntools.module.Module;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.HashMap;
import java.util.Map;

/** Иконка-предмет для каждой функции в меню. */
public final class ModuleIcons {
	private ModuleIcons() {}

	private static final Map<String, Item> BY_NAME = new HashMap<>();
	private static final Map<String, ItemStack> CACHE = new HashMap<>();

	static {
		put("Смерть", Items.SKELETON_SKULL);
		put("Ночной взор", Items.GOLDEN_CARROT);
		put("Броня", Items.IRON_CHESTPLATE);
		put("Мини-карта", Items.FILLED_MAP);
		put("Главное меню", Items.GRASS_BLOCK);
		put("Оптимизация", Items.REDSTONE);
		put("Быстрое перемещение", Items.HOPPER);
		put("Небо", Items.SUNFLOWER);
		put("Авто-спринт", Items.SUGAR);
		put("Предметы в руках", Items.DIAMOND_SWORD);
		put("Инвентарь на экране", Items.BUNDLE);
		put("Эффекты", Items.POTION);
		put("Комбо", Items.IRON_SWORD);
		put("Руки", Items.TORCH);
		put("Скины и косметика", Items.ARMOR_STAND);
		put("Зум", Items.SPYGLASS);
		put("Что это", Items.NAME_TAG);
		put("Наковальня", Items.ANVIL);
		put("Бэкап мира", Items.WRITABLE_BOOK);
		put("Метки и карта", Items.COMPASS);
		put("Авто-водичка", Items.WATER_BUCKET);
		put("Пробитие щита", Items.IRON_AXE);
		put("Kill Effects", Items.BLAZE_POWDER);
		put("Траектории", Items.BOW);
		put("Запись экрана", Items.OBSERVER);
		put("Друзья и чат", Items.PLAYER_HEAD);
		put("Creeper Save", Items.SHIELD);
		put("Кино-режим", Items.PAINTING);
		put("Быстрые сундуки", Items.CHEST);
		put("Elytra Swap", Items.ELYTRA);
		put("Время и погода", Items.CLOCK);
		put("Цифры урона", Items.NETHERITE_SWORD);
		put("Частицы удара", Items.FIREWORK_STAR);
		put("Анимации меню", Items.ITEM_FRAME);
		put("Мало прочности", Items.IRON_PICKAXE);
	}

	private static void put(String name, Item item) { BY_NAME.put(name, item); }

	public static ItemStack of(Module mod) {
		return CACHE.computeIfAbsent(mod.name, n -> new ItemStack(BY_NAME.getOrDefault(n, Items.BOOK)));
	}
}
