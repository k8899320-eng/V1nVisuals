package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.social.CallSession;
import com.v1n41k.v1ntools.social.FriendsScreen;
import com.v1n41k.v1ntools.social.QuickChatScreen;
import com.v1n41k.v1ntools.social.SocialService;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Друзья, чат и звонки между игроками V1nVisuals (без VPN). */
public class SocialModule extends Module {
	public static KeyBinding DECLINE_KEY, QUICK_KEY, PTT_KEY;
	private final List<Setting> settings;

	public SocialModule() {
		super("Друзья и чат", "Сообщения и звонки друзьям", Category.UTIL);
		settings = List.of(
				new Setting.Action("Открыть друзей и чат", null, () -> true, () -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.setScreen(new FriendsScreen(mc.currentScreen));
				}),
				new Setting.Bind("Быстрый чат", () -> QUICK_KEY),
				new Setting.Toggle("Говорить по кнопке (рация)", () -> c().pushToTalk, v -> c().pushToTalk = v),
				new Setting.Bind("Кнопка рации", () -> PTT_KEY),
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
	@Override public List<String> infoLines() {
		return List.of("Твой ник: " + SocialService.me() + ". Друзья добавляют тебя по нему.",
				"J — быстрый чат. Звонок: Y — принять, N — отклонить.",
				"Для звонков лучше наушники — иначе будет эхо.");
	}
	@Override public List<Setting> settings() { return settings; }

	@Override
	public void tick(MinecraftClient mc) {
		SocialService.tick(mc);
		while (DECLINE_KEY != null && DECLINE_KEY.wasPressed()) {
			if (SocialService.ringingForMe()) SocialService.hangup();
		}
		while (QUICK_KEY != null && QUICK_KEY.wasPressed()) {
			if (isEnabled() && mc.currentScreen == null) mc.setScreen(new QuickChatScreen());
		}
	}

	/** Входящий звонок, идущий звонок и уведомления — сверху по центру экрана. */
	public void renderHud(DrawContext ctx) {
		if (!isEnabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		var tr = mc.textRenderer;
		int sw = ctx.getScaledWindowWidth();
		int y = 4;

		CallSession s = SocialService.session();
		String text = null;
		int bg = 0xD0141C18, color = 0xFFF1F1F4;
		if (SocialService.ringingForMe()) {
			boolean blink = (System.currentTimeMillis() / 400) % 2 == 0;
			text = "☎ Звонит " + SocialService.ringingFrom() + "   Y — принять,  N — отклонить";
			bg = blink ? 0xE0204A30 : 0xE0183824;
		} else if (s != null) {
			long sec = s.durationMs() / 1000;
			List<String> talking = s.talkingPeers();
			String who = talking.isEmpty() ? String.join(", ", SocialService.callPeers()) : "говорит: " + String.join(", ", talking);
			text = "☎ " + String.format("%d:%02d  ", sec / 60, sec % 60) + who
					+ (s.isMuted() ? "  (микрофон выкл)" : c().pushToTalk ? (s.selfTalking() ? "  ● эфир" : "  (рация)") : "");
			if (!talking.isEmpty()) color = 0xFF62E3A0;
		} else if (SocialService.calling()) {
			text = "☎ Вызываю " + SocialService.callingWho() + "…";
		} else if (SocialService.callNote() != null) {
			text = SocialService.callNote();
			bg = 0xC0101014;
			color = 0xFFB8BCCC;
		}
		if (text != null) {
			text = tr.trimToWidth(text, sw - 20);
			int w = tr.getWidth(text) + 16;
			Render2D.rect(ctx, (sw - w) / 2f, y, w, 15, 5, bg);
			ctx.drawText(tr, text, (sw - w) / 2 + 8, y + 4, color, false);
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

	/** Над головой друга, который сейчас говорит в звонке, — значок ♪. */
	public void renderTalkers(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		CallSession s = SocialService.session();
		ClientPlayerEntity p = mc.player;
		if (s == null || p == null || mc.world == null || Modules.CINEMA.hidesHud()) return;
		List<String> talking = s.talkingPeers();
		if (talking.isEmpty()) return;
		float pd = tick.getTickProgress(false);
		Vec3d eye = p.getCameraPosVec(pd);
		double yaw = Math.toRadians(p.getYaw(pd)), pitch = Math.toRadians(p.getPitch(pd));
		double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
		double ux = -Math.sin(yaw) * Math.sin(pitch), uy = Math.cos(pitch), uz = Math.cos(yaw) * Math.sin(pitch);
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		double fov = mc.options.getFov().getValue() / Math.max(1f, Modules.ZOOM.currentZoom());
		double k = (sh / 2.0) / Math.tan(Math.toRadians(fov) / 2);
		for (PlayerEntity other : mc.world.getPlayers()) {
			if (other == p || !talking.contains(other.getGameProfile().name().toLowerCase())) continue;
			Vec3d pos = other.getLerpedPos(pd).add(0, other.getHeight() + 0.75, 0);
			double dx = pos.x - eye.x, dy = pos.y - eye.y, dz = pos.z - eye.z;
			double zc = dx * fx + dy * fy + dz * fz;
			if (zc < 0.5) continue;
			double xc = dx * rx + dz * rz, yc = dx * ux + dy * uy + dz * uz;
			int sx = (int) (sw / 2.0 + xc / zc * k), sy = (int) (sh / 2.0 - yc / zc * k);
			float pulse = 0.6f + 0.4f * MathHelper.sin(System.currentTimeMillis() / 120f);
			Render2D.rect(ctx, sx - 7, sy - 6, 14, 12, 5, Render2D.fade(0xD0204A30, pulse));
			ctx.drawText(mc.textRenderer, "♪", sx - 3, sy - 4, 0xFF62E3A0, false);
		}
	}
}
