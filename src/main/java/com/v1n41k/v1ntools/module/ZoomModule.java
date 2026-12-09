package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.mixin.SimpleOptionAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.SimpleOption;

import java.util.List;

/**
 * Зум: зажми C — приближение, колёсико во время зума — сильнее/слабее.
 * Чувствительность мыши на время зума снижается, чтобы прицел не прыгал.
 */
public class ZoomModule extends Module {
	public static KeyBinding KEY;

	private final List<Setting> settings;
	private float current = 1f;     // текущее (плавное) приближение
	private float wheelLevel = -1;  // приближение, изменённое колёсиком в этот раз
	private long lastNanos = System.nanoTime();
	private double savedSens = -1;

	public ZoomModule() {
		super("Зум", "Приближение на клавишу C", Category.UTIL);
		settings = List.of(
				new Setting.Slider("Приближение", 2, 10, 1, () -> c().level, v -> c().level = v, v -> "x" + v),
				new Setting.Toggle("Плавный зум", () -> c().smooth, v -> c().smooth = v),
				new Setting.Toggle("Медленнее мышь при зуме", () -> c().slowMouse, v -> c().slowMouse = v)
		);
	}

	private static Config.ZoomSettings c() { return Config.INSTANCE.zoom; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Зажми C (меняется в Управлении).", "Колёсико во время зума — сильнее/слабее.");
	}

	public boolean isZooming() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return isEnabled() && KEY != null && KEY.isPressed() && mc.currentScreen == null;
	}

	/** Текущее приближение (1 — без зума). */
	public float currentZoom() { return current; }

	/** Колёсико во время зума. true — прокрутку съели. */
	public boolean onScroll(double vertical) {
		if (!isZooming() || vertical == 0) return false;
		float base = wheelLevel > 0 ? wheelLevel : c().level;
		wheelLevel = Math.max(1.5f, Math.min(30f, base * (vertical > 0 ? 1.25f : 0.8f)));
		return true;
	}

	/** Во сколько раз уменьшить угол обзора прямо сейчас (вызывается каждый кадр). */
	public float fovDivisor() {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
		lastNanos = now;
		float target = isZooming() ? (wheelLevel > 0 ? wheelLevel : c().level) : 1f;
		if (c().smooth) {
			current += (target - current) * Math.min(1f, dt * 12f);
			if (Math.abs(target - current) < 0.01f) current = target;
		} else {
			current = target;
		}
		return current;
	}

	@Override
	public void tick(MinecraftClient mc) {
		boolean zooming = isZooming();
		if (!zooming) wheelLevel = -1;
		SimpleOption<Double> sens = mc.options.getMouseSensitivity();
		if (zooming && c().slowMouse) {
			if (savedSens < 0) savedSens = sens.getValue();
			double z = Math.max(1, current);
			((SimpleOptionAccessor) (Object) sens).v1ntools$setValue(savedSens / Math.sqrt(z));
		} else {
			restore(mc);
		}
	}

	/** Вернуть обычную чувствительность (и при выходе из игры). */
	public void restore(MinecraftClient mc) {
		if (savedSens >= 0 && mc.options != null) {
			((SimpleOptionAccessor) (Object) mc.options.getMouseSensitivity()).v1ntools$setValue(savedSens);
			savedSens = -1;
		}
	}
}
