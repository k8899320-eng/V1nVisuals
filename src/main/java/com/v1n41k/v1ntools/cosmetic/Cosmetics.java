package com.v1n41k.v1ntools.cosmetic;

import java.util.List;

/** Каталог косметики. id хранится на сервере, имя показывается в меню. */
public final class Cosmetics {
	private Cosmetics() {}

	public record Item(String id, String name) {}

	public static final List<Item> HATS = List.of(
			new Item("", "Без шапки"),
			new Item("ushanka", "Ушанка"),
			new Item("cat_white", "Котик белый"),
			new Item("cat_black", "Котик чёрный"),
			new Item("mouse_white", "Мышка белая"),
			new Item("mouse_black", "Мышка чёрная"),
			new Item("bunny", "Ушки зайки"),
			new Item("crown", "Корона"),
			new Item("tophat", "Цилиндр"),
			new Item("santa", "Новогодняя"),
			new Item("propeller", "С пропеллером"),
			new Item("headphones", "Наушники"),
			new Item("halo", "Нимб")
	);

	public static final List<Item> BOOTS = List.of(
			new Item("", "Без ботинок"),
			new Item("valenki", "Валенки"),
			new Item("sneakers", "Кроссовки"),
			new Item("cowboy", "Ковбойские"),
			new Item("rain", "Резиновые"),
			new Item("slippers", "Тапочки"),
			new Item("gold", "Золотые")
	);

	public static final List<Item> BACKS = List.of(
			new Item("", "Ничего"),
			new Item("backpack", "Рюкзак"),
			new Item("cat_pack", "Рюкзак-котик"),
			new Item("chest_pack", "Рюкзак-сундук"),
			new Item("jetpack", "Джетпак"),
			new Item("angel", "Крылья ангела"),
			new Item("dragon", "Крылья дракона")
	);

	public static final List<Item> PETS = List.of(
			new Item("", "Без питомца"),
			new Item("pug", "Мопс"),
			new Item("petrik", "Кролик Петрик"),
			new Item("cat", "Рыжий котик"),
			new Item("fox", "Лисёнок"),
			new Item("penguin", "Пингвин"),
			new Item("dragon", "Дракончик"),
			new Item("bee", "Пчёлка")
	);

	public static int indexOf(List<Item> list, String id) {
		for (int i = 0; i < list.size(); i++) if (list.get(i).id().equals(id == null ? "" : id)) return i;
		return 0;
	}

	public static String next(List<Item> list, String id, int dir) {
		int i = Math.floorMod(indexOf(list, id) + dir, list.size());
		return list.get(i).id();
	}

	public static String name(List<Item> list, String id) {
		return list.get(indexOf(list, id)).name();
	}
}
