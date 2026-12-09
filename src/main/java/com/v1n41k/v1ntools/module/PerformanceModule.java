package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/**
 * Оптимизация без изменения картинки: когда окно не в фокусе, игра не жжёт видеокарту
 * на сотнях FPS. Сам мод тоже написан экономно (карта по кусочкам, HUD без лишних расчётов).
 */
public class PerformanceModule extends Module {
	private final List<Setting> settings;

	public PerformanceModule() {
		super("Оптимизация", "Меньше нагрузки, картинка та же", Category.UTIL);
		settings = List.of(
				new Setting.Slider("FPS в фоне", 5, 60, 5, () -> c().backgroundFps, v -> c().backgroundFps = v, v -> v + " FPS")
		);
	}

	private static Config.PerfSettings c() { return Config.INSTANCE.perf; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Когда игра свёрнута или не в фокусе,", "FPS ограничивается, ПК не греется зря.");
	}

	/** Лимит FPS сейчас или 0, если ограничивать не нужно. */
	public int backgroundLimit() {
		if (!isEnabled()) return 0;
		MinecraftClient mc = MinecraftClient.getInstance();
		return mc.isWindowFocused() ? 0 : c().backgroundFps;
	}
}
