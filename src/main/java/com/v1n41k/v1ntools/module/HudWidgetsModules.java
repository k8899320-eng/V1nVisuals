package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.hud.HudWidget;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Три перетаскиваемых HUD-элемента: предметы в руках, инвентарь, эффекты. */
public final class HudWidgetsModules {
	private HudWidgetsModules() {}

	private static Config.HudSettings c() { return Config.INSTANCE.hud; }

	private static final int PANEL = 0x90101014;

	// ================================================================ Предметы в руках

	public static class HeldItems extends Module implements HudWidget {
		private static final int CELL = 22, GAP = 4;

		public HeldItems() {
			super("Предметы в руках", "Что в руках — на экране", Category.HUD);
		}

		@Override public boolean isEnabled() { return c().heldEnabled; }
		@Override protected void setEnabledRaw(boolean on) { c().heldEnabled = on; }
		@Override public List<Setting> settings() { return List.of(); }
		@Override public List<String> infoLines() {
			return List.of("Открой чат (T): перетащи мышью,", "колёсико над элементом — размер.");
		}

		@Override public String widgetName() { return name; }
		@Override public boolean widgetVisible() { return isEnabled(); }
		@Override public int width(MinecraftClient mc) { return CELL * 2 + GAP; }
		@Override public int height(MinecraftClient mc) { return CELL; }
		@Override public float posX() { return c().heldX; }
		@Override public float posY() { return c().heldY; }
		@Override public void setPos(float x, float y) { c().heldX = x; c().heldY = y; }
		@Override public float scale() { return c().heldScale; }
		@Override public void setScale(float s) { c().heldScale = s; }

		@Override
		public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
			ItemStack main = mc.player.getMainHandStack();
			ItemStack off = mc.player.getOffHandStack();
			if (!preview && main.isEmpty() && off.isEmpty()) return;
			cell(ctx, mc, off, x, y);
			cell(ctx, mc, main, x + CELL + GAP, y);
		}

		private static void cell(DrawContext ctx, MinecraftClient mc, ItemStack s, int x, int y) {
			Render2D.rect(ctx, x, y, CELL, CELL, 5, PANEL);
			if (!s.isEmpty()) {
				ctx.drawItem(s, x + 3, y + 3);
				ctx.drawStackOverlay(mc.textRenderer, s, x + 3, y + 3);
			}
		}
	}

	// ================================================================ Инвентарь

	public static class InventoryHud extends Module implements HudWidget {
		private static final int SLOT = 18, PAD = 4;

		public InventoryHud() {
			super("Инвентарь на экране", "Полупрозрачный инвентарь", Category.HUD);
		}

		@Override public boolean isEnabled() { return c().invEnabled; }
		@Override protected void setEnabledRaw(boolean on) { c().invEnabled = on; }
		@Override public List<Setting> settings() { return List.of(); }
		@Override public List<String> infoLines() {
			return List.of("27 слотов рюкзака. В чате (T) — перетащить,", "колёсико над элементом — размер.");
		}

		@Override public String widgetName() { return name; }
		@Override public boolean widgetVisible() { return isEnabled(); }
		@Override public int width(MinecraftClient mc) { return 9 * SLOT + PAD * 2; }
		@Override public int height(MinecraftClient mc) { return 3 * SLOT + PAD * 2; }
		@Override public float posX() { return c().invX; }
		@Override public float posY() { return c().invY; }
		@Override public void setPos(float x, float y) { c().invX = x; c().invY = y; }
		@Override public float scale() { return c().invScale; }
		@Override public void setScale(float s) { c().invScale = s; }

		@Override
		public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
			Render2D.rect(ctx, x, y, width(mc), height(mc), 6, 0x70101014);
			var inv = mc.player.getInventory();
			for (int row = 0; row < 3; row++) {
				for (int col = 0; col < 9; col++) {
					int sx = x + PAD + col * SLOT, sy = y + PAD + row * SLOT;
					Render2D.rect(ctx, sx + 1, sy + 1, 16, 16, 3, 0x18FFFFFF);
					ItemStack s = inv.getStack(9 + row * 9 + col);
					if (!s.isEmpty()) {
						ctx.drawItem(s, sx + 1, sy + 1);
						ctx.drawStackOverlay(mc.textRenderer, s, sx + 1, sy + 1);
					}
				}
			}
		}
	}

	// ================================================================ Эффекты

	public static class EffectsHud extends Module implements HudWidget {
		private static final int ROW_H = 24, W = 128;
		private final List<Setting> settings;

		public EffectsHud() {
			super("Эффекты", "Эффекты и сколько им осталось", Category.HUD);
			settings = List.of(
					new Setting.Toggle("Скрыть стандартные иконки", () -> c().hideVanillaEffects, v -> c().hideVanillaEffects = v)
			);
		}

		@Override public boolean isEnabled() { return c().effectsEnabled; }
		@Override protected void setEnabledRaw(boolean on) { c().effectsEnabled = on; }
		@Override public List<Setting> settings() { return settings; }

		public boolean hideVanilla() { return isEnabled() && c().hideVanillaEffects; }

		@Override public String widgetName() { return name; }
		@Override public boolean widgetVisible() { return isEnabled(); }
		@Override public int width(MinecraftClient mc) { return W; }

		@Override
		public int height(MinecraftClient mc) {
			int n = mc.player == null ? 0 : mc.player.getStatusEffects().size();
			return Math.max(2, n) * ROW_H - 2;
		}

		@Override public float posX() { return c().effectsX; }
		@Override public float posY() { return c().effectsY; }
		@Override public void setPos(float x, float y) { c().effectsX = x; c().effectsY = y; }
		@Override public float scale() { return c().effectsScale; }
		@Override public void setScale(float s) { c().effectsScale = s; }

		@Override
		public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
			Collection<StatusEffectInstance> effects = mc.player.getStatusEffects();
			if (effects.isEmpty()) {
				if (preview) {
					Render2D.rect(ctx, x, y, W, height(mc), 6, 0x50101014);
					ctx.drawTextWithShadow(mc.textRenderer, "Эффекты", x + 8, y + 8, 0xFF8C8C9A);
				}
				return;
			}
			List<StatusEffectInstance> list = new ArrayList<>(effects);
			int ry = y;
			for (StatusEffectInstance e : list) {
				RegistryEntry<StatusEffect> type = e.getEffectType();
				boolean good = type.value().isBeneficial();
				boolean ending = !e.isInfinite() && e.getDuration() < 200;
				float alpha = ending ? 0.55f + 0.45f * (float) Math.abs(Math.sin(System.currentTimeMillis() / 250.0)) : 1f;

				Render2D.rect(ctx, x, ry, W, ROW_H - 2, 6, PANEL);
				Render2D.rect(ctx, x, ry + 5, 2, ROW_H - 12, 1, good ? 0xFF7BD389 : 0xFFEB5757);
				ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(type), x + 5, ry + 2, 18, 18);

				MutableText name = type.value().getName().copy();
				if (e.getAmplifier() > 0) {
					name.append(" ").append(Text.translatable("enchantment.level." + (e.getAmplifier() + 1)));
				}
				String nm = mc.textRenderer.trimToWidth(name.getString(), W - 32);
				ctx.drawTextWithShadow(mc.textRenderer, nm, x + 27, ry + 3, Render2D.fade(0xFFF1F1F4, alpha));
				Text dur = StatusEffectUtil.getDurationText(e, 1.0f, 20f);
				ctx.drawTextWithShadow(mc.textRenderer, dur, x + 27, ry + 12, Render2D.fade(0xFF8C8C9A, alpha));
				ry += ROW_H;
			}
		}
	}
}
