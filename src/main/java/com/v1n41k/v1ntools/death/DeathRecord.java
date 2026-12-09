package com.v1n41k.v1ntools.death;

import net.minecraft.text.Text;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Всё, что мы запомнили о последней смерти. */
public record DeathRecord(int x, int y, int z, String dimension, Text cause, LocalTime realTime, long gameDay) {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

	public String coordsString() {
		return x + " " + y + " " + z;
	}

	public String timeString() {
		return realTime.format(TIME) + " · день " + gameDay;
	}

	public String dimensionName() {
		return switch (dimension) {
			case "minecraft:overworld" -> "Верхний мир";
			case "minecraft:the_nether" -> "Незер";
			case "minecraft:the_end" -> "Энд";
			default -> dimension;
		};
	}

	/** Команда телепорта (без слэша). Работает только если на сервере есть права / в одиночке включены читы. */
	public String teleportCommand() {
		return "execute in " + dimension + " run tp @s " + x + ".5 " + y + " " + z + ".5";
	}
}
