package com.v1n41k.v1ntools.hud;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.death.DeathRecord;
import com.v1n41k.v1ntools.death.DeathTracker;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Панелька в левом верхнем углу: показывает последнюю смерть ~60 секунд после возрождения,
 * а пока стоит метка — стрелку и расстояние до неё.
 * Ничего не считает, если показывать нечего.
 */
public final class DeathHud {
	private static final long SHOW_MS = 60_000;
	private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

	private static final int BG = 0xC0121217;
	private static final int BORDER = 0x30FFFFFF;
	private static final int TITLE = 0xFF8A9BEA;
	private static final int LABEL = 0xFF8C8C9A;
	private static final int VALUE = 0xFFF1F1F4;

	private DeathHud() {}

	public static void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Config.DeathSettings s = Config.INSTANCE.death;
		DeathRecord d = DeathTracker.last();
		ClientPlayerEntity p = mc.player;

		if (!s.enabled || !s.showHud || d == null || p == null || mc.world == null) return;
		if (mc.options.hudHidden || mc.currentScreen instanceof DeathScreen) return;

		boolean recent = System.currentTimeMillis() - DeathTracker.respawnedAtMs() < SHOW_MS;
		boolean mark = DeathTracker.isMarkActive();
		if (!recent && !mark) return;

		List<Text[]> lines = new ArrayList<>(4);
		if (recent) {
			if (s.showCause && d.cause() != null) lines.add(row("Причина: ", d.cause()));
			if (s.showCoords) lines.add(row("Место: ", Text.literal(d.coordsString() + " · " + d.dimensionName())));
			if (s.showTime) lines.add(row("Время: ", Text.literal(d.timeString())));
		}
		if (mark) lines.add(row("Метка: ", Text.literal(markText(mc, p, d))));

		TextRenderer tr = mc.textRenderer;
		String title = "☠ Последняя смерть";
		int w = tr.getWidth(title);
		for (Text[] l : lines) w = Math.max(w, tr.getWidth(l[0]) + tr.getWidth(l[1]));
		w = Math.min(w, 260) + 10;
		int h = 6 + 11 + lines.size() * 10 + 3;

		int x = 6, y = 6 + com.v1n41k.v1ntools.module.Modules.MINIMAP.leftTopOccupied();
		Render2D.outline(ctx, x, y, w, h, 6, BORDER, BG);
		ctx.fill(x + 6, y + 15, x + w - 6, y + 16, 0x18FFFFFF);

		ctx.drawTextWithShadow(tr, Text.literal(title), x + 5, y + 4, TITLE);
		int ly = y + 19;
		for (Text[] l : lines) {
			ctx.drawTextWithShadow(tr, l[0], x + 5, ly, LABEL);
			ctx.drawTextWithShadow(tr, l[1], x + 5 + tr.getWidth(l[0]), ly, VALUE);
			ly += 10;
		}
	}

	private static Text[] row(String label, Text value) {
		return new Text[]{Text.literal(label), value};
	}

	private static String markText(MinecraftClient mc, ClientPlayerEntity p, DeathRecord d) {
		String here = mc.world.getRegistryKey().getValue().toString();
		if (!here.equals(d.dimension())) return "в другом измерении (" + d.dimensionName() + ")";

		double dx = d.x() + 0.5 - p.getX();
		double dz = d.z() + 0.5 - p.getZ();
		int dist = (int) Math.sqrt(dx * dx + dz * dz);

		float targetYaw = (float) (MathHelper.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
		float rel = MathHelper.wrapDegrees(targetYaw - p.getYaw());
		int idx = Math.floorMod(Math.round(rel / 45.0F), 8);

		int dy = d.y() - MathHelper.floor(p.getY());
		String height = dy > 2 ? "  выше на " + dy : dy < -2 ? "  ниже на " + (-dy) : "";
		return ARROWS[idx] + " " + dist + " м" + height;
	}
}
