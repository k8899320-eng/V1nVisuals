package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.cinema.DemoDirector;
import com.v1n41k.v1ntools.cinema.DemoScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Random;

/**
 * Кино-режим для съёмки роликов: плавная камера, чёрные полосы как в кино,
 * затемнение по краям, лёгкое «плёночное» зерно, цветовой тон. Интерфейс и руки прячутся.
 * F6 — включить/выключить.
 */
public class CinemaModule extends Module {
	public static KeyBinding KEY;
	private static final Identifier VIGNETTE = Identifier.of("v1ntools", "textures/gui/cinema_vignette.png");
	private static final Identifier GRAIN = Identifier.of("v1ntools", "textures/gui/cinema_grain.png");
	private static final String[] BARS = {"Нет", "2.39:1 (кино)", "2:1", "1.85:1"};
	private static final float[] RATIOS = {0, 2.39f, 2f, 1.85f};
	private static final String[] TONES = {"Обычный", "Тёплый закат", "Холодный", "Ретро"};

	private final List<Setting> settings;
	private final Random random = new Random();
	private Boolean savedBob;
	private long barsStart;

	public CinemaModule() {
		super("Кино-режим", "F6 — красиво для роликов", Category.VISUAL);
		settings = List.of(
				new Setting.Toggle("Плавная камера", () -> c().smoothCamera, v -> c().smoothCamera = v),
				new Setting.Slider("Скорость камеры", 1, 10, 1, () -> c().smoothness, v -> c().smoothness = v, v -> v <= 3 ? v + " (очень плавно)" : String.valueOf(v)),
				new Setting.Choice("Полосы кино", BARS, () -> c().bars, v -> c().bars = v),
				new Setting.Toggle("Затемнение по краям", () -> c().vignette, v -> c().vignette = v),
				new Setting.Toggle("Плёночное зерно", () -> c().grain, v -> c().grain = v),
				new Setting.Choice("Цветовой тон", TONES, () -> c().tone, v -> c().tone = v),
				new Setting.Toggle("Прятать интерфейс", () -> c().hideHud, v -> c().hideHud = v),
				new Setting.Toggle("Прятать руку", () -> c().hideHand, v -> c().hideHand = v),
				new Setting.Toggle("Без покачивания камеры", () -> c().noBob, v -> { c().noBob = v; applyBob(MinecraftClient.getInstance()); }),
				new Setting.Action("Демо-режим: снять ролик", null, () -> true, () -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.setScreen(new DemoScreen(mc.currentScreen));
				})
		);
	}

	private static Config.CinemaSettings c() { return Config.INSTANCE.cinema; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	protected void onToggle(boolean on) {
		barsStart = System.currentTimeMillis();
		applyBob(MinecraftClient.getInstance());
	}

	@Override
	public List<String> infoLines() {
		return List.of("F6 — включить/выключить. Камера плавно", "догоняет мышь, интерфейс прячется.",
				"Для настоящих теней и воды: Iris + шейдеры.");
	}

	/** Включён ли «киношный вид» прямо сейчас (сам режим или идёт демо-съёмка). */
	public boolean on() {
		if (DemoDirector.running()) return !DemoDirector.plain();
		return isEnabled();
	}

	public boolean smoothCamera() { return isEnabled() && c().smoothCamera; }

	public boolean hidesHud() {
		if (DemoDirector.running()) return !DemoDirector.showHud();
		return isEnabled() && c().hideHud;
	}

	public boolean hideHand() {
		if (DemoDirector.running()) return !DemoDirector.showHand() && c().hideHand;
		return isEnabled() && c().hideHand;
	}

	@Override
	public void tick(MinecraftClient mc) {
		while (KEY != null && KEY.wasPressed()) {
			if (DemoDirector.running()) { DemoDirector.stop(); continue; }
			setEnabled(!isEnabled());
			Config.save();
		}
		DemoDirector.tick(mc);
	}

	/** Покачивание камеры при ходьбе выключаем на время кино-режима и возвращаем после. */
	public void applyBob(MinecraftClient mc) {
		if (mc.options == null) return;
		SimpleOption<Boolean> bob = mc.options.getBobView();
		boolean want = on() && c().noBob;
		if (want && savedBob == null) {
			savedBob = bob.getValue();
			bob.setValue(false);
		} else if (!want && savedBob != null) {
			bob.setValue(savedBob);
			savedBob = null;
		}
	}

	// ======================================================================== картинка

	public void renderOverlay(DrawContext ctx) {
		if (!on()) return;
		int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();

		// цветовой тон — очень лёгкий, чтобы не «замыливать» картинку
		switch (c().tone) {
			case 1 -> ctx.fill(0, 0, w, h, 0x16FF8A3A);
			case 2 -> ctx.fill(0, 0, w, h, 0x1430A8FF);
			case 3 -> ctx.fill(0, 0, w, h, 0x1E8A6A3A);
			default -> {}
		}

		if (c().grain) {
			// зерно меняется каждый кадр, плитками 128×128 со случайным сдвигом
			int tile = 128;
			for (int y = 0; y < h; y += tile) {
				for (int x = 0; x < w; x += tile) {
					float u = random.nextInt(128), v = random.nextInt(128);
					ctx.drawTexture(RenderPipelines.GUI_TEXTURED, GRAIN, x, y, u, v, tile, tile, 256, 256);
				}
			}
		}

		if (c().vignette) {
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, VIGNETTE, 0, 0, 0f, 0f, w, h, 512, 512, 512, 512);
		}

		float ratio = RATIOS[Math.floorMod(c().bars, RATIOS.length)];
		if (ratio > 0) {
			int full = Math.max(0, Math.round((h - w / ratio) / 2f));
			// полосы плавно «въезжают» при включении
			float t = Math.min(1f, (System.currentTimeMillis() - barsStart) / 600f);
			t = 1f - (1f - t) * (1f - t) * (1f - t);
			int bar = Math.round(full * t);
			if (bar > 0) {
				ctx.fill(0, 0, w, bar, 0xFF000000);
				ctx.fill(0, h - bar, w, h, 0xFF000000);
			}
		}
	}
}
