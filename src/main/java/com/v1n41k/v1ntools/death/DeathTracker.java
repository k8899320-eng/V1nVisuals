package com.v1n41k.v1ntools.death;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.mixin.DeathScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

import java.time.LocalTime;

/** Ловит смерть игрока, запоминает данные, ставит метку и телепортирует. */
public final class DeathTracker {
	private static DeathRecord last;
	private static boolean markActive;
	private static boolean recordedThisDeath;
	private static long respawnedAtMs;

	private static boolean pendingTeleport;
	private static int aliveTicks;

	private DeathTracker() {}

	public static DeathRecord last() { return last; }
	public static boolean isMarkActive() { return markActive && last != null; }
	public static long respawnedAtMs() { return respawnedAtMs; }

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof DeathScreen deathScreen)) return;
			if (!Config.INSTANCE.death.enabled) return;

			if (!recordedThisDeath) {
				recordedThisDeath = true;
				Text cause = ((DeathScreenAccessor) deathScreen).v1ntools$getMessage();
				record(client, cause);
			}

			if (last == null) return;
			int bw = 98;
			int y = h / 4 + 120;
			int left = w / 2 - 100;
			Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Поставить метку"), b -> {
						setMark();
						b.active = false;
					})
					.dimensions(left, y, bw, 20)
					.tooltip(Tooltip.of(Text.literal("На экране будет стрелка и расстояние до места смерти")))
					.build());
			Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Телепорт"), b -> {
						teleportAfterRespawn(client);
						b.active = false;
					})
					.dimensions(left + 102, y, bw, 20)
					.tooltip(Tooltip.of(Text.literal("Возродиться и телепортироваться. Нужны права на /tp (или читы в одиночке)")))
					.build());
		});
	}

	private static void record(MinecraftClient client, Text cause) {
		ClientPlayerEntity p = client.player;
		if (p == null || client.world == null) return;

		last = new DeathRecord(
				MathHelper.floor(p.getX()), MathHelper.floor(p.getY()), MathHelper.floor(p.getZ()),
				client.world.getRegistryKey().getValue().toString(),
				cause,
				LocalTime.now(),
				client.world.getTimeOfDay() / 24000L + 1);
		markActive = false;

		if (Config.INSTANCE.death.sendToChat) {
			client.inGameHud.getChatHud().addMessage(buildChatMessage(last));
		}
	}

	private static Text buildChatMessage(DeathRecord d) {
		Config.DeathSettings s = Config.INSTANCE.death;
		MutableText msg = Text.literal("☠ Смерть").formatted(Formatting.GOLD, Formatting.BOLD);

		if (s.showCause && d.cause() != null) {
			msg.append(Text.literal("\n  Причина: ").formatted(Formatting.GRAY))
					.append(d.cause().copy().formatted(Formatting.WHITE));
		}
		if (s.showCoords) {
			msg.append(Text.literal("\n  Место: ").formatted(Formatting.GRAY))
					.append(Text.literal(d.coordsString()).formatted(Formatting.WHITE))
					.append(Text.literal(" (" + d.dimensionName() + ") ").formatted(Formatting.DARK_GRAY))
					.append(Text.literal("[Копировать]").styled(st -> st
							.withColor(Formatting.YELLOW)
							.withClickEvent(new ClickEvent.CopyToClipboard(d.coordsString()))
							.withHoverEvent(new HoverEvent.ShowText(Text.literal("Скопировать координаты")))))
					.append(Text.literal(" "))
					.append(Text.literal("[ТП]").styled(st -> st
							.withColor(Formatting.GREEN)
							.withClickEvent(new ClickEvent.SuggestCommand("/" + d.teleportCommand()))
							.withHoverEvent(new HoverEvent.ShowText(Text.literal("Вставить команду телепорта в чат\n(нужны права на /tp)")))));
		}
		if (s.showTime) {
			msg.append(Text.literal("\n  Время: ").formatted(Formatting.GRAY))
					.append(Text.literal(d.timeString()).formatted(Formatting.WHITE));
		}
		return msg;
	}

	public static void setMark() {
		if (last != null) markActive = true;
	}

	public static void clearMark() {
		markActive = false;
	}

	/** Если игрок мёртв — сначала возрождаем, потом шлём команду. Если жив — сразу. */
	public static void teleportAfterRespawn(MinecraftClient client) {
		if (last == null || client.player == null) return;
		if (client.player.isDead()) {
			pendingTeleport = true;
			aliveTicks = 0;
			client.player.requestRespawn();
		} else {
			sendTeleport(client);
		}
	}

	private static void sendTeleport(MinecraftClient client) {
		if (client.getNetworkHandler() != null && last != null) {
			client.getNetworkHandler().sendChatCommand(last.teleportCommand());
		}
	}

	public static void tick(MinecraftClient client) {
		ClientPlayerEntity p = client.player;
		if (p == null) return;

		if (p.isAlive() && !(client.currentScreen instanceof DeathScreen)) {
			if (recordedThisDeath) {
				recordedThisDeath = false;
				respawnedAtMs = System.currentTimeMillis();
			}
			if (pendingTeleport && ++aliveTicks >= 10) {
				pendingTeleport = false;
				sendTeleport(client);
			}
		}

		// Дошёл до метки — убираем её.
		if (isMarkActive() && client.world != null
				&& client.world.getRegistryKey().getValue().toString().equals(last.dimension())) {
			double dx = last.x() + 0.5 - p.getX();
			double dz = last.z() + 0.5 - p.getZ();
			if (dx * dx + dz * dz < 9) {
				markActive = false;
				client.inGameHud.getChatHud().addMessage(
						Text.literal("☠ Ты на месте смерти, метка снята").formatted(Formatting.GRAY));
			}
		}
	}
}
