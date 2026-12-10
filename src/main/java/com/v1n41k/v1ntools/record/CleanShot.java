package com.v1n41k.v1ntools.record;

import com.v1n41k.v1ntools.V1nToolsClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Чистый скриншот: один кадр без интерфейса и руки в полном разрешении экрана, PNG без потерь.
 * Сохраняется в v1nvisuals/screenshots — удобно для обложек.
 */
public final class CleanShot {
	public static KeyBinding KEY;
	private static int pending;   // 0 — нет, 1 — ждём кадр без интерфейса
	private static boolean savedHud;

	private CleanShot() {}

	public static Path dir() {
		return MinecraftClient.getInstance().runDirectory.toPath().resolve("v1nvisuals").resolve("screenshots");
	}

	public static void tick(MinecraftClient mc) {
		while (KEY != null && KEY.wasPressed()) {
			if (mc.world == null || mc.currentScreen != null || pending != 0) continue;
			savedHud = mc.options.hudHidden;
			mc.options.hudHidden = true;
			pending = 1;
		}
	}

	/** В конце кадра (миксин GameRenderer). */
	public static void onFrameEnd(MinecraftClient mc) {
		if (pending == 0) return;
		if (++pending < 3) return; // пропускаем один кадр, чтобы интерфейс точно исчез
		pending = 0;
		boolean restore = savedHud;
		try {
			Files.createDirectories(dir());
			String name = "V1nVisuals_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".png";
			Path out = dir().resolve(name);
			ScreenshotRecorder.takeScreenshot(mc.getFramebuffer(), img -> {
				try (img) {
					img.writeTo(out);
					mc.execute(() -> {
						if (mc.player != null) mc.inGameHud.getChatHud().addMessage(
								Text.literal("● Скриншот сохранён: " + name + " (Z → Записи → «Скриншоты»)").formatted(Formatting.GRAY));
					});
				} catch (Exception e) {
					V1nToolsClient.LOGGER.warn("V1nVisuals: скриншот не сохранён", e);
				}
			});
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("V1nVisuals: скриншот", e);
		} finally {
			mc.options.hudHidden = restore;
		}
	}
}
