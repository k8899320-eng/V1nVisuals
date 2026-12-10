package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.ui.Render2D;
import com.v1n41k.v1ntools.waypoint.WaypointStore;
import com.v1n41k.v1ntools.waypoint.WaypointStore.Waypoint;
import com.v1n41k.v1ntools.waypoint.WaypointsScreen;
import com.v1n41k.v1ntools.waypoint.WorldMapScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Метки: B — поставить метку там, где стоишь; M — карта мира.
 * Метки видны на мини-карте, на карте мира и прямо на экране (значок + название + расстояние).
 */
public class WaypointsModule extends Module {
	public static KeyBinding ADD_KEY, MAP_KEY;
	private final List<Setting> settings;

	public WaypointsModule() {
		super("Метки и карта", "B — метка, M — карта мира", Category.HUD);
		settings = List.of(
				new Setting.Action("Список меток", null, () -> MinecraftClient.getInstance().world != null, () -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.setScreen(new WaypointsScreen(mc.currentScreen));
				}),
				new Setting.Action("Открыть карту мира", null, () -> MinecraftClient.getInstance().world != null,
						() -> MinecraftClient.getInstance().setScreen(new WorldMapScreen())),
				new Setting.Toggle("Метки на экране", () -> c().onScreen, v -> c().onScreen = v),
				new Setting.Toggle("Метки на мини-карте", () -> c().onMinimap, v -> c().onMinimap = v),
				new Setting.Slider("Дальность показа", 100, 10000, 100, () -> c().maxDistance, v -> c().maxDistance = v, v -> v + " бл.")
		);
	}

	private static Config.WaypointSettings c() { return Config.INSTANCE.waypoints; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("B — метка здесь, M — карта мира.", "На карте ПКМ — метка в любом месте.");
	}

	public boolean showOnMinimap() { return isEnabled() && c().onMinimap; }

	/** Метки текущего измерения, которые нужно показывать. */
	public List<Waypoint> visibleHere(MinecraftClient mc) {
		List<Waypoint> out = new ArrayList<>();
		if (!isEnabled() || mc.world == null) return out;
		String dim = WaypointStore.dim(mc);
		for (Waypoint w : WaypointStore.all(mc)) if (w.visible && dim.equals(w.dim)) out.add(w);
		// общие метки с друзьями — сиреневые «⇄ название»
		for (var sw : com.v1n41k.v1ntools.social.SocialService.sharedHere(mc)) {
			out.add(new Waypoint("⇄ " + sw.name(), sw.x(), sw.y(), sw.z(), dim, 0xFFB48BFF));
		}
		// друзья V1nVisuals в этом же мире — зелёные метки «★ ник»
		if (Config.INSTANCE.friendsMap.enabled) {
			for (var f : com.v1n41k.v1ntools.social.SocialService.friendPositions()) {
				if (!dim.equals(f.dim())) continue;
				out.add(new Waypoint("★ " + f.name(), net.minecraft.util.math.MathHelper.floor(f.x()),
						net.minecraft.util.math.MathHelper.floor(f.y()), net.minecraft.util.math.MathHelper.floor(f.z()), f.dim(), 0xFF62E3A0));
			}
		}
		return out;
	}

	@Override
	public void tick(MinecraftClient mc) {
		if (!isEnabled() || mc.player == null) return;
		while (ADD_KEY != null && ADD_KEY.wasPressed()) {
			if (mc.currentScreen != null) continue;
			ClientPlayerEntity p = mc.player;
			Waypoint w = WaypointStore.add(mc, null, MathHelper.floor(p.getX()), MathHelper.floor(p.getY()), MathHelper.floor(p.getZ()));
			mc.inGameHud.getChatHud().addMessage(Text.literal("◆ Поставлена «" + w.name + "» (" + w.x + " " + w.y + " " + w.z
					+ "). Переименовать — в списке меток.").formatted(Formatting.GRAY));
		}
		while (MAP_KEY != null && MAP_KEY.wasPressed()) {
			if (mc.currentScreen == null) mc.setScreen(new WorldMapScreen());
		}
	}

	// ================================================================ метки на экране

	public void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientPlayerEntity p = mc.player;
		if (!isEnabled() || !c().onScreen || p == null || mc.options.hudHidden) return;
		List<Waypoint> list = visibleHere(mc);
		if (list.isEmpty()) return;

		float pd = tick.getTickProgress(false);
		double ex = MathHelper.lerp(pd, p.lastX, p.getX());
		double ey = MathHelper.lerp(pd, p.lastY, p.getY()) + p.getStandingEyeHeight();
		double ez = MathHelper.lerp(pd, p.lastZ, p.getZ());
		double yaw = Math.toRadians(p.getYaw(pd)), pitch = Math.toRadians(p.getPitch(pd));

		// базис камеры: вперёд, вправо, вверх
		double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
		double ux = -Math.sin(yaw) * Math.sin(pitch), uy = Math.cos(pitch), uz = Math.cos(yaw) * Math.sin(pitch);

		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		double fov = mc.options.getFov().getValue() / Math.max(1f, Modules.ZOOM.currentZoom());
		double k = (sh / 2.0) / Math.tan(Math.toRadians(fov) / 2);
		TextRenderer tr = mc.textRenderer;

		for (Waypoint w : list) {
			double dx = w.x + 0.5 - ex, dy = w.y + 1.0 - ey, dz = w.z + 0.5 - ez;
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (dist > c().maxDistance || dist < 2) continue;
			double xc = dx * rx + dz * rz;
			double yc = dx * ux + dy * uy + dz * uz;
			double zc = dx * fx + dy * fy + dz * fz;

			float sx, sy;
			boolean edge = false;
			if (zc > 0.1) {
				sx = (float) (sw / 2.0 + xc / zc * k);
				sy = (float) (sh / 2.0 - yc / zc * k);
			} else {
				// сзади — прижимаем к краю в нужную сторону
				double len = Math.max(1e-3, Math.hypot(xc, yc));
				sx = (float) (sw / 2.0 + xc / len * sw);
				sy = (float) (sh / 2.0 - yc / len * sh);
				edge = true;
			}
			float m = 12;
			if (sx < m || sx > sw - m || sy < m || sy > sh - m) edge = true;
			sx = Math.max(m, Math.min(sw - m, sx));
			sy = Math.max(m, Math.min(sh - m, sy));

			// ромбик
			int ix = Math.round(sx), iy = Math.round(sy);
			for (int i = 0; i < 5; i++) {
				ctx.fill(ix - i, iy - 4 + i, ix + i + 1, iy - 3 + i, 0xFF000000);
				ctx.fill(ix - i, iy + 4 - i, ix + i + 1, iy + 5 - i, 0xFF000000);
			}
			for (int i = 0; i < 4; i++) {
				ctx.fill(ix - i, iy - 3 + i, ix + i + 1, iy - 2 + i, w.color);
				ctx.fill(ix - i, iy + 3 - i, ix + i + 1, iy + 4 - i, w.color);
			}
			if (!edge) {
				String label = w.name + "  " + Math.round(dist) + " м";
				int lw = tr.getWidth(label);
				Render2D.rect(ctx, ix - lw / 2f - 4, iy - 18, lw + 8, 11, 3, 0x90101014);
				ctx.drawTextWithShadow(tr, label, ix - lw / 2, iy - 16, 0xFFF1F1F4);
			}
		}
	}
}
