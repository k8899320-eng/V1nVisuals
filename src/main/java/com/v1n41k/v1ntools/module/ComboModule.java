package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.hud.HudWidget;
import com.v1n41k.v1ntools.ui.Render2D;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.UUID;

/**
 * Счётчик комбо: сколько ударов подряд по одной цели.
 * Сменил цель или не бил 3 секунды — комбо сбрасывается.
 */
public class ComboModule extends Module implements HudWidget {
	private static final long RESET_MS = 3000;
	private static final int W = 84, H = 28;

	private UUID target;
	private int combo;
	private long lastHit;

	public ComboModule() {
		super("Комбо", "Счётчик ударов подряд", Category.HUD);
	}

	private static Config.HudSettings c() { return Config.INSTANCE.hud; }

	@Override public boolean isEnabled() { return c().comboEnabled; }
	@Override protected void setEnabledRaw(boolean on) { c().comboEnabled = on; }
	@Override public List<Setting> settings() { return List.of(); }

	@Override
	public List<String> infoLines() {
		return List.of("Бей одну цель — счётчик растёт.", "3 секунды без удара — сброс. В чате (T) двигается.");
	}

	public void register() {
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (player == MinecraftClient.getInstance().player) onHit(entity);
			return ActionResult.PASS;
		});
	}

	private void onHit(Entity e) {
		if (!(e instanceof LivingEntity)) return;
		long now = System.currentTimeMillis();
		if (e.getUuid().equals(target) && now - lastHit < RESET_MS) combo++;
		else combo = 1;
		target = e.getUuid();
		lastHit = now;
	}

	// ---- HUD
	@Override public String widgetName() { return name; }
	@Override public boolean widgetVisible() { return isEnabled(); }
	@Override public int width(MinecraftClient mc) { return W; }
	@Override public int height(MinecraftClient mc) { return H; }
	@Override public float posX() { return c().comboX; }
	@Override public float posY() { return c().comboY; }
	@Override public void setPos(float x, float y) { c().comboX = x; c().comboY = y; }
	@Override public float scale() { return c().comboScale; }
	@Override public void setScale(float s) { c().comboScale = s; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
		long since = System.currentTimeMillis() - lastHit;
		boolean active = combo > 0 && since < RESET_MS;
		if (!active && !preview) return;

		int value = active ? combo : 3;
		float alpha = active ? Math.min(1f, (RESET_MS - since) / 500f) : 0.6f;
		float pop = active ? 1f + 0.35f * (1f - Render2D.easeOut(since / 180f)) : 1f;

		int col = value >= 10 ? 0xFFFF7A45 : value >= 5 ? 0xFFF2C94C : 0xFFF1F1F4;
		String num = "x" + value;
		String label = "КОМБО";

		Render2D.rect(ctx, x, y, W, H, 7, Render2D.fade(0x90101014, alpha));
		// полоска «сколько осталось до сброса»
		if (active) {
			float left = 1f - since / (float) RESET_MS;
			Render2D.rect(ctx, x + 6, y + H - 4, (W - 12) * left, 2, 1, Render2D.fade(col, alpha * 0.8f));
		}

		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x + 26, y + H / 2f - 2);
		m.scale(1.6f * pop, 1.6f * pop);
		int nw = mc.textRenderer.getWidth(num);
		ctx.drawTextWithShadow(mc.textRenderer, num, -nw / 2, -4, Render2D.fade(col, alpha));
		m.popMatrix();
		ctx.drawTextWithShadow(mc.textRenderer, label, x + 46, y + H / 2 - 6, Render2D.fade(0xFF8C8C9A, alpha));
	}
}
