package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.social.CallSession;
import com.v1n41k.v1ntools.social.FriendsScreen;
import com.v1n41k.v1ntools.social.SocialService;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

import java.util.List;

/** Друзья, чат и звонки между игроками V1nVisuals (без VPN). */
public class SocialModule extends Module {
	public static KeyBinding DECLINE_KEY;
	private final List<Setting> settings;

	public SocialModule() {
		super("Друзья и чат", "Сообщения и звонки друзьям", Category.UTIL);
		settings = List.of(
				new Setting.Action("Открыть друзей и чат", null, () -> true, () -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.setScreen(new FriendsScreen(mc.currentScreen));
				}),
				new Setting.Toggle("Друзья на мини-карте и метками", () -> Config.INSTANCE.friendsMap.enabled, v -> Config.INSTANCE.friendsMap.enabled = v),
				new Setting.Toggle("Уведомления на экране", () -> c().notify, v -> c().notify = v),
				new Setting.Toggle("Звуки", () -> c().sounds, v -> c().sounds = v),
				new Setting.Slider("Громкость собеседника", 0, 200, 10, () -> c().callVolume, v -> c().callVolume = v, v -> v + "%"),
				new Setting.Slider("Громкость микрофона", 0, 200, 10, () -> c().micVolume, v -> c().micVolume = v, v -> v + "%")
		);
	}

	private static Config.SocialSettings c() { return Config.INSTANCE.social; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Твой ник: " + SocialService.me() + ". Друзья добавляют тебя по нему.",
				"Входящий звонок: Y — принять, N — отклонить.",
				"Для звонков лучше наушники — иначе будет эхо.");
	}

	@Override
	public void tick(MinecraftClient mc) {
		SocialService.tick(mc);
		while (DECLINE_KEY != null && DECLINE_KEY.wasPressed()) {
			if (SocialService.ringingForMe()) SocialService.hangup();
		}
	}

	/** Входящий звонок, идущий звонок и уведомления — сверху по центру экрана. */
	public void renderHud(DrawContext ctx) {
		if (!isEnabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		var tr = mc.textRenderer;
		int sw = ctx.getScaledWindowWidth();
		int y = 4;

		SocialService.Call call = SocialService.call();
		if (call != null) {
			String text;
			int bg = 0xD0141C18;
			CallSession s = SocialService.session();
			if (SocialService.ringingForMe()) {
				boolean blink = (System.currentTimeMillis() / 400) % 2 == 0;
				text = "☎ Звонит " + SocialService.callPeer() + "   Y — принять,  N — отклонить";
				bg = blink ? 0xE0204A30 : 0xE0183824;
			} else if (s == null) {
				text = "☎ Вызываю " + SocialService.callPeer() + "…";
			} else {
				long sec = s.durationMs() / 1000;
				text = "☎ " + SocialService.callPeer() + String.format("  %d:%02d", sec / 60, sec % 60)
						+ (s.isMuted() ? "  (микрофон выкл)" : "");
			}
			int w = tr.getWidth(text) + 16;
			Render2D.rect(ctx, (sw - w) / 2f, y, w, 15, 5, bg);
			int color = s != null && s.peerTalking() ? 0xFF62E3A0 : 0xFFF1F1F4;
			ctx.drawText(tr, text, (sw - w) / 2 + 8, y + 4, color, false);
			y += 19;
		} else if (SocialService.callNote() != null) {
			String text = SocialService.callNote();
			int w = tr.getWidth(text) + 16;
			Render2D.rect(ctx, (sw - w) / 2f, y, w, 15, 5, 0xC0101014);
			ctx.drawText(tr, text, (sw - w) / 2 + 8, y + 4, 0xFFB8BCCC, false);
			y += 19;
		}

		String toast = SocialService.toast();
		if (toast != null && mc.currentScreen == null) {
			String t = tr.trimToWidth(toast, 260);
			int w = tr.getWidth(t) + 16;
			Render2D.rect(ctx, (sw - w) / 2f, y, w, 15, 5, 0xC0101014);
			ctx.drawText(tr, t, (sw - w) / 2 + 8, y + 4, 0xFFD4D9FF, false);
		}
	}
}
