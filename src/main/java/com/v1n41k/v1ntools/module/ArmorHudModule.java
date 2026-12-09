package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.hud.HudWidget;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Броня слева от хотбара: иконка, прочность в процентах и полоска.
 * Цвет: зелёный → жёлтый → красный. Когда осталось на пару ударов — мигает и тикает.
 */
public class ArmorHudModule extends Module implements HudWidget {
	private static final EquipmentSlot[] SLOTS = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final SoundEvent TICK_SOUND = SoundEvent.of(Identifier.ofVanilla("block.note_block.hat"));

	private static final int GREEN = 0xFF7BD389;
	private static final int YELLOW = 0xFFF2C94C;
	private static final int RED = 0xFFEB5757;

	private static final int CELL_W = 26;
	private static final int CELL_H = 30;
	private static final int GAP = 2;

	private final List<Setting> settings;

	// для звука
	private final int[] lastRemaining = {-1, -1, -1, -1};
	private final Item[] lastItem = new Item[4];
	private int secondTickIn = -1;

	public ArmorHudModule() {
		super("Броня", "Прочность надетой брони у хотбара", Category.HUD);
		settings = List.of(
				new Setting.Toggle("Проценты", () -> c().showPercent, v -> c().showPercent = v),
				new Setting.Toggle("Полоска прочности", () -> c().showBar, v -> c().showBar = v),
				new Setting.Toggle("Цветная подсветка", () -> c().glow, v -> c().glow = v),
				new Setting.Toggle("Звук, когда почти сломалась", () -> c().lowSound, v -> c().lowSound = v),
				new Setting.Action("Вернуть на место у хотбара", null, () -> true, () -> {
					h().armorX = -1f; h().armorY = -1f; h().armorScale = 1f; Config.save();
				})
		);
	}

	private static Config.ArmorSettings c() { return Config.INSTANCE.armor; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	private static int percent(ItemStack s) {
		int max = s.getMaxDamage();
		return max <= 0 ? 100 : Math.round((max - s.getDamage()) * 100f / max);
	}

	private static boolean critical(ItemStack s) {
		int max = s.getMaxDamage();
		int remaining = max - s.getDamage();
		return remaining <= Math.max(5, (int) Math.ceil(max * 0.02));
	}

	private static int colorFor(int pct) {
		if (pct > 50) return GREEN;
		if (pct > 20) return YELLOW;
		return RED;
	}

	@Override
	public void tick(MinecraftClient client) {
		ClientPlayerEntity p = client.player;
		if (!isEnabled() || p == null) return;

		if (secondTickIn >= 0 && --secondTickIn < 0) playTick(client, 1.5f);

		for (int i = 0; i < 4; i++) {
			ItemStack s = p.getEquippedStack(SLOTS[i]);
			if (s.isEmpty() || !s.isDamageable()) {
				lastRemaining[i] = -1;
				lastItem[i] = null;
				continue;
			}
			int remaining = s.getMaxDamage() - s.getDamage();
			boolean sameItem = s.getItem() == lastItem[i];
			// Тикаем, когда предмет в критической зоне потерял прочность.
			if (c().lowSound && sameItem && critical(s) && lastRemaining[i] >= 0 && remaining < lastRemaining[i]) {
				playTick(client, 1.8f);
				secondTickIn = 3;
			}
			lastRemaining[i] = remaining;
			lastItem[i] = s.getItem();
		}
	}

	private static void playTick(MinecraftClient client, float pitch) {
		client.getSoundManager().play(PositionedSoundInstance.ui(TICK_SOUND, pitch, 0.7f));
	}

	public void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.player.isSpectator()) return;
		renderHud(ctx, com.v1n41k.v1ntools.hud.HudEditor.isEditing());
	}

	// ---- HUD-элемент: можно таскать и масштабировать в чате

	private static Config.HudSettings h() { return Config.INSTANCE.hud; }

	private static int countEquipped(MinecraftClient mc) {
		if (mc.player == null) return 0;
		int n = 0;
		for (EquipmentSlot slot : SLOTS) if (!mc.player.getEquippedStack(slot).isEmpty()) n++;
		return n;
	}

	@Override public String widgetName() { return "Броня"; }
	@Override public boolean widgetVisible() { return isEnabled(); }

	@Override
	public int width(MinecraftClient mc) {
		int n = Math.max(1, countEquipped(mc));
		if (com.v1n41k.v1ntools.hud.HudEditor.isEditing()) n = 4;
		return n * CELL_W + (n - 1) * GAP;
	}

	@Override public int height(MinecraftClient mc) { return CELL_H; }
	@Override public float posX() { return h().armorX; }
	@Override public float posY() { return h().armorY; }
	@Override public void setPos(float x, float y) { h().armorX = x; h().armorY = y; }
	@Override public float scale() { return h().armorScale; }
	@Override public void setScale(float s) { h().armorScale = s; }

	private boolean auto() { return h().armorX < 0 || h().armorY < 0; }

	/** Авто-место: слева от хотбара; если не влезает (узкое окно + вторая рука) — над хотбаром. */
	private int[] autoPos(MinecraftClient mc, int sw, int sh) {
		int w = scaledWidth(mc), hh = scaledHeight(mc);
		int right = sw / 2 - 91 - 4;
		boolean offLeft = mc.player != null && !mc.player.getOffHandStack().isEmpty() && mc.player.getMainArm() == Arm.RIGHT;
		if (offLeft) right -= 29;
		int x = right - w, y = sh - hh - 1;
		if (x < 2) {
			x = Math.max(2, sw / 2 - 91);
			y = sh - 22 - 40 - hh; // над полосками здоровья и еды
		}
		return new int[]{x, y};
	}

	@Override
	public int screenX(int sw, MinecraftClient mc) {
		if (auto()) return autoPos(mc, sw, MinecraftClient.getInstance().getWindow().getScaledHeight())[0];
		return HudWidget.super.screenX(sw, mc);
	}

	@Override
	public int screenY(int sh, MinecraftClient mc) {
		if (auto()) return autoPos(mc, MinecraftClient.getInstance().getWindow().getScaledWidth(), sh)[1];
		return HudWidget.super.screenY(sh, mc);
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
		ClientPlayerEntity p = mc.player;
		ItemStack[] stacks = new ItemStack[4];
		int count = 0;
		for (int i = 0; i < 4; i++) {
			ItemStack s = p.getEquippedStack(SLOTS[i]);
			if (!s.isEmpty()) { stacks[i] = s; count++; }
		}
		if (count == 0) {
			if (preview) {
				for (int i = 0; i < 4; i++) Render2D.rect(ctx, x + i * (CELL_W + GAP), y, CELL_W, CELL_H, 4, 0x60101014);
			}
			return;
		}
		boolean blink = (System.currentTimeMillis() / 300) % 2 == 0;
		Config.ArmorSettings cfg = c();

		for (int i = 0; i < 4; i++) {
			ItemStack s = stacks[i];
			if (s == null) continue;

			boolean damageable = s.isDamageable();
			int pct = damageable ? percent(s) : 100;
			int col = colorFor(pct);
			boolean crit = damageable && critical(s);

			Render2D.rect(ctx, x, y, CELL_W, CELL_H, 4, 0xA0101014);
			if (cfg.glow && damageable) {
				int glowAlpha = crit ? (blink ? 0x70 : 0x30) : 0x26;
				Render2D.rect(ctx, x, y, CELL_W, CELL_H, 4, (glowAlpha << 24) | (col & 0xFFFFFF));
			}

			ctx.drawItem(s, x + (CELL_W - 16) / 2, y + 2);

			if (cfg.showPercent && damageable) {
				String t = pct + "%";
				var m = ctx.getMatrices();
				m.pushMatrix();
				m.translate(x + CELL_W / 2f, y + 20);
				m.scale(0.75f, 0.75f);
				ctx.drawTextWithShadow(mc.textRenderer, t, -mc.textRenderer.getWidth(t) / 2, 0, col);
				m.popMatrix();
			}
			if (cfg.showBar && damageable) {
				int bw = CELL_W - 8;
				ctx.fill(x + 4, y + CELL_H - 3, x + 4 + bw, y + CELL_H - 2, 0xFF2A2A30);
				ctx.fill(x + 4, y + CELL_H - 3, x + 4 + Math.max(1, bw * pct / 100), y + CELL_H - 2, col);
			}
			x += CELL_W + GAP;
		}
	}
}
