package com.v1n41k.v1ntools.module;

import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Настройки модулей. Три вида: переключатель, ползунок, кнопка-действие. */
public sealed interface Setting {
	String label();

	record Toggle(String label, Supplier<Boolean> get, Consumer<Boolean> set) implements Setting {}

	record Slider(String label, int min, int max, int step,
				  IntSupplier get, Consumer<Integer> set, IntFunction<String> format) implements Setting {}

	/** Выбор одного варианта из списка, кликом по кнопке листается. */
	record Choice(String label, String[] options, IntSupplier get, Consumer<Integer> set) implements Setting {
		public String current() {
			int i = get.getAsInt();
			return options[Math.floorMod(i, options.length)];
		}
		public void next() { set.accept(Math.floorMod(get.getAsInt() + 1, options.length)); }
	}

	/** Клавиша: кликнул — нажми любую кнопку клавиатуры или мыши. */
	record Bind(String label, Supplier<net.minecraft.client.option.KeyBinding> key) implements Setting {}

	record Action(String label, Supplier<String> dynamicLabel, Supplier<Boolean> active, Runnable run) implements Setting {
		public String text() { return dynamicLabel != null ? dynamicLabel.get() : label; }
	}
}
