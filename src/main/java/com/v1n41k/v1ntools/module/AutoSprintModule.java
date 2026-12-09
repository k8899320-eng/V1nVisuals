package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/**
 * Авто-спринт: бег включается сам, как только жмёшь W.
 * Работает как постоянно зажатый Ctrl, поэтому все правила игры сохраняются:
 * при голоде 3 «окорочка» и меньше, на корточках, при еде и т. п. бег не включится.
 */
public class AutoSprintModule extends Module {
	private boolean forcing;

	public AutoSprintModule() {
		super("Авто-спринт", "Бег всегда, без Ctrl", Category.UTIL);
	}

	private static Config.SprintSettings c() { return Config.INSTANCE.sprint; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return List.of(); }

	@Override
	public List<String> infoLines() {
		return List.of("Просто жми W — бег включится сам.", "При сильном голоде бег не работает, как в игре.");
	}

	@Override
	public void tick(MinecraftClient mc) {
		boolean want = isEnabled() && mc.player != null && mc.currentScreen == null;
		if (want) {
			mc.options.sprintKey.setPressed(true);
			forcing = true;
		} else if (forcing) {
			mc.options.sprintKey.setPressed(false);
			forcing = false;
		}
	}
}
