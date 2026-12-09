package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.death.DeathRecord;
import com.v1n41k.v1ntools.death.DeathTracker;
import net.minecraft.client.MinecraftClient;

import java.util.List;

public class DeathModule extends Module {
	private final List<Setting> settings;

	public DeathModule() {
		super("Смерть", "Место, причина и время смерти", Category.UTIL);
		settings = List.of(
				new Setting.Toggle("Координаты", () -> c().showCoords, v -> c().showCoords = v),
				new Setting.Toggle("Причина смерти", () -> c().showCause, v -> c().showCause = v),
				new Setting.Toggle("Время смерти", () -> c().showTime, v -> c().showTime = v),
				new Setting.Toggle("Панель на экране", () -> c().showHud, v -> c().showHud = v),
				new Setting.Toggle("Сообщение в чат", () -> c().sendToChat, v -> c().sendToChat = v),
				new Setting.Action("Метка", () -> DeathTracker.isMarkActive() ? "Убрать метку" : "Поставить метку",
						() -> DeathTracker.last() != null,
						() -> { if (DeathTracker.isMarkActive()) DeathTracker.clearMark(); else DeathTracker.setMark(); }),
				new Setting.Action("Телепорт на место смерти", null,
						() -> DeathTracker.last() != null,
						() -> {
							MinecraftClient mc = MinecraftClient.getInstance();
							mc.setScreen(null);
							DeathTracker.teleportAfterRespawn(mc);
						})
		);
	}

	private static Config.DeathSettings c() { return Config.INSTANCE.death; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public void tick(MinecraftClient client) {
		DeathTracker.tick(client);
	}

	@Override
	public List<String> infoLines() {
		DeathRecord d = DeathTracker.last();
		if (d == null) return List.of("Смертей пока не было");
		return List.of(d.coordsString() + "  ·  " + d.dimensionName(), d.timeString());
	}
}
