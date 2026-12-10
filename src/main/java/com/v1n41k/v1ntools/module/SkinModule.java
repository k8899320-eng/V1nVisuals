package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.skin.SkinScreen;
import com.v1n41k.v1ntools.skin.SkinService;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/** Скины и плащи V1nVisuals — видят все, у кого стоит мод. */
public class SkinModule extends Module {
	private final List<Setting> settings;

	public SkinModule() {
		super("Скины и косметика", "Скин, плащи, шапки, ботинки, рюкзаки, питомцы", Category.VISUAL);
		settings = List.of(
				new Setting.Action("Открыть меню скинов", null, () -> true, () -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.setScreen(new SkinScreen(mc.currentScreen));
				})
		);
	}

	private static Config.SkinSettings c() { return Config.INSTANCE.skin; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Скин, 15 плащей, 12 шапок, ботинки, рюкзаки и крылья, 7 питомцев.", "Видят игроки с V1nVisuals, работает на пиратке.");
	}

	@Override
	public void tick(MinecraftClient mc) {
		if (isEnabled()) SkinService.tick(mc);
	}
}
