package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.ui.V1nTitleScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.TitleScreen;

import java.util.List;

/** Своё главное меню вместо ванильного. Стиль кнопок в остальных меню — во встроенном паке «интерфейс». */
public class TitleMenuModule extends Module {
	public TitleMenuModule() {
		super("Главное меню", "Своё меню при запуске игры", Category.VISUAL);
	}

	private static Config.UiSettings c() { return Config.INSTANCE.ui; }

	@Override public boolean isEnabled() { return c().customTitle; }
	@Override protected void setEnabledRaw(boolean on) { c().customTitle = on; }
	@Override public List<Setting> settings() { return List.of(); }

	@Override
	public List<String> infoLines() {
		return List.of("Кнопки во всех меню — пак «V1nVisuals: интерфейс»", "(Настройки → Наборы ресурсов, включён сам)");
	}

	public void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			// Подменяем только ванильный экран (не наследников из других модов).
			if (isEnabled() && screen.getClass() == TitleScreen.class) {
				client.send(() -> {
					if (client.currentScreen == screen) client.setScreen(new V1nTitleScreen());
				});
			}
		});
	}
}
