package com.v1n41k.v1ntools.module;

import net.minecraft.client.MinecraftClient;

import java.util.List;

/** Одна функция мода: имя, описание, вкл/выкл и список настроек. */
public abstract class Module {
	public enum Category {
		VISUAL("Визуалы"), UTIL("Утилиты"), HUD("HUD");

		public final String title;
		Category(String title) { this.title = title; }
	}

	public final String name;
	public final String description;
	public final Category category;

	protected Module(String name, String description, Category category) {
		this.name = name;
		this.description = description;
		this.category = category;
	}

	public abstract boolean isEnabled();

	protected abstract void setEnabledRaw(boolean on);

	public void setEnabled(boolean on) {
		if (on == isEnabled()) return;
		setEnabledRaw(on);
		onToggle(on);
	}

	protected void onToggle(boolean on) {}

	public void tick(MinecraftClient client) {}

	public abstract List<Setting> settings();

	/** Дополнительные строки, которые показываются над настройками (например, данные последней смерти). */
	public List<String> infoLines() { return List.of(); }
}
