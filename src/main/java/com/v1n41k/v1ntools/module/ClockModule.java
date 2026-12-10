package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.hud.HudWidget;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.World;

import java.util.List;

/** Время и погода: «День 152 · 14:30 · Ясно» и предупреждение, что скоро ночь. */
public class ClockModule extends Module implements HudWidget {
	private final List<Setting> settings;

	public ClockModule() {
		super("Время и погода", "День, время и погода на экране", Category.HUD);
		settings = List.of(
				new Setting.Toggle("Предупреждать о ночи", () -> c().nightWarn, v -> c().nightWarn = v)
		);
	}

	private static Config.ClockSettings c() { return Config.INSTANCE.clock; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }
	@Override public List<String> infoLines() { return List.of("Открой чат (T): перетащи мышью,", "колёсико над элементом — размер."); }

	@Override public String widgetName() { return name; }
	@Override public boolean widgetVisible() { return isEnabled() && !Modules.CINEMA.hidesHud(); }
	@Override public int width(MinecraftClient mc) { return Math.max(60, mc.textRenderer.getWidth(line1(mc)) + 12); }
	@Override public int height(MinecraftClient mc) { return line2(mc) != null ? 26 : 15; }
	@Override public float posX() { return c().x; }
	@Override public float posY() { return c().y; }
	@Override public void setPos(float x, float y) { c().x = x; c().y = y; }
	@Override public float scale() { return c().scale; }
	@Override public void setScale(float s) { c().scale = s; }

	private static String line1(MinecraftClient mc) {
		World w = mc.world;
		if (w == null) return "День 1 · 06:00 · Ясно";
		String dim = w.getRegistryKey().getValue().getPath();
		if (dim.equals("the_nether")) return "Незер";
		if (dim.equals("the_end")) return "Энд";
		long t = w.getTimeOfDay();
		long day = t / 24000 + 1;
		long tod = Math.floorMod(t, 24000L);
		long hours = (tod / 1000 + 6) % 24;
		long minutes = (tod % 1000) * 60 / 1000;
		String weather = w.isThundering() ? "Гроза" : w.isRaining() ? "Дождь" : "Ясно";
		return String.format("День %d · %02d:%02d · %s", day, hours, minutes, weather);
	}

	/** «Ночь через 1:20» — если до ночи меньше 3 минут. */
	private static String line2(MinecraftClient mc) {
		if (!c().nightWarn || mc.world == null) return null;
		if (!mc.world.getRegistryKey().getValue().getPath().equals("overworld")) return null;
		long tod = Math.floorMod(mc.world.getTimeOfDay(), 24000L);
		long toNight = 12542 - tod; // с этого момента начинают появляться мобы
		if (toNight <= 0 || toNight > 3600) return null;
		long s = toNight / 20;
		return String.format("Ночь через %d:%02d", s / 60, s % 60);
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
		String a = line1(mc), b = line2(mc);
		int w = width(mc), h = height(mc);
		Render2D.rect(ctx, x, y, w, h, 5, 0x90101014);
		ctx.drawText(mc.textRenderer, a, x + 6, y + 4, 0xFFF1F1F4, false);
		if (b != null) ctx.drawText(mc.textRenderer, b, x + 6, y + 15, 0xFFFFC266, false);
	}
}
