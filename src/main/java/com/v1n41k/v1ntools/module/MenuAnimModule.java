package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Плавное открытие инвентаря, сундуков, верстака и т.д.: окно чуть «выезжает» и увеличивается. */
public class MenuAnimModule extends Module {
	private final Map<Screen, Long> opened = new WeakHashMap<>();
	private final List<Setting> settings;

	public MenuAnimModule() {
		super("Анимации меню", "Плавно открываются инвентарь и сундуки", Category.VISUAL);
		settings = List.of(
				new Setting.Slider("Скорость", 80, 400, 20, () -> c().durationMs, v -> c().durationMs = v, v -> v + " мс")
		);
	}

	private static Config.MenuAnimSettings c() { return Config.INSTANCE.menuAnim; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	public void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof HandledScreen<?>)) return;
			// при смене размера окна init вызывается снова — анимацию не повторяем
			opened.putIfAbsent(screen, System.nanoTime());
			ScreenEvents.beforeRender(screen).register((s, ctx, mx, my, delta) -> {
				float t = progress(s);
				Matrix3x2fStack m = ctx.getMatrices();
				m.pushMatrix();
				if (t < 1f) {
					float e = 1f - (1f - t) * (1f - t) * (1f - t);
					float scale = 0.93f + 0.07f * e;
					float cx = s.width / 2f, cy = s.height / 2f;
					m.translate(cx, cy + (1f - e) * 10f);
					m.scale(scale, scale);
					m.translate(-cx, -cy);
				}
			});
			ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> ctx.getMatrices().popMatrix());
		});
	}

	private float progress(Screen s) {
		if (!isEnabled()) return 1f;
		Long start = opened.get(s);
		if (start == null) return 1f;
		return Math.min(1f, (System.nanoTime() - start) / (c().durationMs * 1e6f));
	}
}
