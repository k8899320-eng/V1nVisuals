package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.mixin.SimpleOptionAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;

import java.util.List;

/**
 * «Ночной взор» — поднимает яркость (gamma) выше ванильных 100%, до 1500%, как Gamma Utils.
 * Работает только пока включено; при выключении плавно возвращает твою обычную яркость.
 */
public class GammaModule extends Module {
	private final List<Setting> settings;

	/** Твоя обычная яркость из настроек игры (0.0–1.0). */
	private double base = -1;
	/** То, что сейчас реально выставлено. */
	private double current = -1;
	/** true, пока мы управляем яркостью (включено или ещё плавно возвращаемся). */
	private boolean controlling;

	public GammaModule() {
		super("Ночной взор", "Видно всё даже ночью и в пещерах", Category.VISUAL);
		settings = List.of(
				new Setting.Slider("Яркость", 100, 1500, 50,
						() -> c().level, v -> c().level = v, v -> v + "%"),
				new Setting.Toggle("Плавное включение", () -> c().smooth, v -> c().smooth = v)
		);
	}

	private static Config.GammaSettings c() { return Config.INSTANCE.gamma; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public void tick(MinecraftClient client) {
		if (client.options == null) return;
		SimpleOption<Double> opt = client.options.getGamma();

		if (!controlling) {
			if (!isEnabled()) return;
			// Начинаем: запоминаем обычную яркость игрока.
			double v = opt.getValue();
			base = v > 1.0 ? 1.0 : v;
			current = v;
			controlling = true;
		}

		double target = isEnabled() ? c().level / 100.0 : base;
		if (c().smooth) {
			current += (target - current) * 0.25;
			if (Math.abs(target - current) < 0.01) current = target;
		} else {
			current = target;
		}
		set(opt, current);

		if (!isEnabled() && current == base) {
			controlling = false;
		}
	}

	/** Перед закрытием игры возвращаем обычную яркость, чтобы в options.txt не осталось 1500%. */
	public void restoreOnExit(MinecraftClient client) {
		if (controlling && client.options != null && base >= 0) {
			set(client.options.getGamma(), base);
			client.options.write();
		}
	}

	private static void set(SimpleOption<Double> opt, double value) {
		((SimpleOptionAccessor) (Object) opt).v1ntools$setValue(value);
	}
}
