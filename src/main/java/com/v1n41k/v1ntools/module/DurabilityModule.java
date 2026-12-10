package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Предупреждение о прочности: когда у инструмента, оружия или брони остаётся мало прочности,
 * на экране появляется уведомление со звуком. Сам предмет из руки не убирается.
 */
public class DurabilityModule extends Module {
	private static final SoundEvent SOUND = SoundEvent.of(Identifier.ofVanilla("block.note_block.pling"));
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final List<Setting> settings;
	/** Для каждого слота: на каком уровне уже предупредили (чтобы не повторять каждый тик). */
	private final Map<EquipmentSlot, Integer> warned = new HashMap<>();
	private final Map<EquipmentSlot, String> lastItem = new HashMap<>();
	private String message;
	private long messageUntil;

	public DurabilityModule() {
		super("Мало прочности", "Предупреждение, когда предмет почти сломан", Category.UTIL);
		settings = List.of(
				new Setting.Slider("Предупреждать при", 5, 100, 5, () -> c().threshold, v -> c().threshold = v, v -> v + " прочности"),
				new Setting.Toggle("Звук", () -> c().sound, v -> c().sound = v)
		);
	}

	private static Config.DurabilitySettings c() { return Config.INSTANCE.durability; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Предупреждает второй раз, когда останется 5.");
	}

	@Override
	public void tick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (!isEnabled() || p == null) return;
		for (EquipmentSlot slot : SLOTS) {
			ItemStack s = p.getEquippedStack(slot);
			String id = s.isEmpty() ? "" : s.getItem().toString();
			if (!id.equals(lastItem.get(slot))) { lastItem.put(slot, id); warned.remove(slot); }
			if (s.isEmpty() || !s.isDamageable() || s.getMaxDamage() < 30) continue;
			int left = s.getMaxDamage() - s.getDamage();
			int level = left <= 5 ? 2 : left <= c().threshold ? 1 : 0;
			int was = warned.getOrDefault(slot, 0);
			if (level > was) {
				message = "Мало прочности: " + s.getName().getString() + " — осталось " + left;
				messageUntil = System.currentTimeMillis() + 3500;
				if (c().sound) mc.getSoundManager().play(PositionedSoundInstance.ui(SOUND, 0.6f, 0.9f));
			}
			warned.put(slot, level);
		}
	}

	public void renderHud(DrawContext ctx) {
		if (message == null || System.currentTimeMillis() > messageUntil || Modules.CINEMA.hidesHud()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		long left = messageUntil - System.currentTimeMillis();
		float a = Math.min(1f, left / 400f);
		int w = mc.textRenderer.getWidth(message) + 20;
		int x = (ctx.getScaledWindowWidth() - w) / 2, y = ctx.getScaledWindowHeight() / 2 + 28;
		Render2D.rect(ctx, x, y, w, 16, 5, Render2D.fade(0xE0401414, a));
		Render2D.rect(ctx, x, y + 4, 2, 8, 1, Render2D.fade(0xFFFF5B5B, a));
		ctx.drawText(mc.textRenderer, message, x + 10, y + 4, Render2D.fade(0xFFFFE0E0, a), false);
	}
}
