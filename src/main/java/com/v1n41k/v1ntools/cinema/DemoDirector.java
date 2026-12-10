package com.v1n41k.v1ntools.cinema;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.module.Modules;
import com.v1n41k.v1ntools.module.ZoomModule;
import com.v1n41k.v1ntools.record.Recorder;
import com.v1n41k.v1ntools.ui.ClickGuiScreen;
import com.v1n41k.v1ntools.waypoint.WorldMapScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Демо-режим: мод сам «снимает» рекламные сцены — выдаёт предметы, призывает мобов,
 * плавно ведёт камеру, сам стреляет из лука, кидает перл, включает функции.
 * Каждая сцена записывается отдельным видео (папка «Записи», имена «Демо_01_…»).
 * Нужна одиночная игра с включёнными читами.
 */
public final class DemoDirector {
	private record Step(int ticks, Runnable start, IntConsumer each) {}

	public record Scene(String id, String title, boolean hud, boolean hand, List<Step> prep, List<Step> steps, List<Step> after) {}

	private enum Phase { PREP, REC, AFTER, GAP }

	private static final List<Scene> queue = new ArrayList<>();
	private static Scene scene;
	private static Phase phase;
	private static List<Step> steps;
	private static int stepIdx, stepTick, sceneNumber, total;
	private static float baseYaw;
	/** true — снимаем обычный вид игры, без кино-эффектов. */
	private static boolean plain;
	private static final List<KeyBinding> held = new ArrayList<>();

	// что было до демо — вернём после
	private static boolean savedSky, savedGamma, savedMlg, savedCreeper, savedTraj;
	private static int savedSkyMode;

	private DemoDirector() {}

	public static boolean running() { return scene != null || !queue.isEmpty(); }
	public static boolean plain() { return plain; }
	public static boolean showHud() { return plain || scene != null && scene.hud(); }
	public static boolean showHand() { return plain || scene != null && scene.hand(); }
	public static String status() {
		if (scene == null) return null;
		return "Демо: сцена " + sceneNumber + " из " + total + " — " + scene.title() + "  (F6 — остановить)";
	}

	// ======================================================================== сцены

	/** Все сцены. yaw считается от того, куда ты смотрел при запуске. */
	public static List<Scene> allScenes() {
		List<Scene> l = new ArrayList<>();

		l.add(new Scene("01_Аврора", "Небо: Аврора", false, false,
				new B().cmd("gamemode creative").cmd("weather clear").cmd("time set 18000")
						.run(() -> { Config.INSTANCE.sky.enabled = true; Config.INSTANCE.sky.mode = 0; })
						.look(0, -35).wait(40).list(),
				new B().pan(170, 70, -5).list(), List.of()));

		l.add(new Scene("02_Звёзды", "Небо: Звёзды", false, false,
				new B().cmd("time set 18000").run(() -> { Config.INSTANCE.sky.enabled = true; Config.INSTANCE.sky.mode = 1; })
						.look(70, -30).wait(40).list(),
				new B().pan(150, -60, 10).list(), List.of()));

		l.add(new Scene("03_Ночной_взор", "Ночной взор", false, false,
				new B().cmd("time set 18000").run(() -> { Config.INSTANCE.sky.enabled = false; Modules.GAMMA.setEnabled(false); })
						.look(0, 8).wait(50).list(),
				new B().wait(40).run(() -> Modules.GAMMA.setEnabled(true)).wait(30).pan(90, 35, 0).list(),
				new B().run(() -> Modules.GAMMA.setEnabled(false)).list()));

		l.add(new Scene("04_Траектории_лук", "Траектории: лук", false, true,
				new B().cmd("time set 6000").cmd("kill @e[tag=v1ndemo]")
						.cmd("item replace entity @s weapon.mainhand with bow")
						.cmd("item replace entity @s weapon.offhand with air").look(0, 0).wait(25)
						.cmd("summon husk ^ ^ ^12 {NoAI:1b,PersistenceRequired:1b,Tags:[\"v1ndemo\"]}").wait(25).list(),
				new B().hold(() -> MinecraftClient.getInstance().options.useKey, true).run(() -> {
							MinecraftClient mc = MinecraftClient.getInstance();
							if (mc.player != null && mc.interactionManager != null && !mc.player.isUsingItem())
								mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
						})
						// показываем, как гнётся линия, потом точно наводимся на кадавра
						.pan(30, -14, -6).pan(25, 8, 3)
						.aimAtHusk().wait(28)
						.hold(() -> MinecraftClient.getInstance().options.useKey, false).wait(55).list(),
				new B().cmd("kill @e[tag=v1ndemo]").list()));

		l.add(new Scene("05_Траектории_перл", "Траектории: перл", false, true,
				new B().cmd("item replace entity @s weapon.mainhand with ender_pearl 16").look(0, -22).wait(30).list(),
				new B().pan(45, 18, -4).run(() -> {
					MinecraftClient mc = MinecraftClient.getInstance();
					if (mc.player != null && mc.interactionManager != null) mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
				}).wait(75).list(), List.of()));

		l.add(new Scene("06_Creeper_Save", "Creeper Save", false, true,
				new B().cmd("item replace entity @s weapon.mainhand with diamond_sword")
						.cmd("item replace entity @s weapon.offhand with air").cmd("give @s shield")
						.run(() -> Modules.CREEPER_SAVE.setEnabled(true)).look(0, 0).wait(30).list(),
				new B().cmd("summon creeper ^ ^ ^-4 {ignited:1b,Fuse:40,ExplosionRadius:2b,Tags:[\"v1ndemo\"]}")
						.wait(14).run(() -> Modules.CREEPER_SAVE.trigger(MinecraftClient.getInstance())).wait(75).list(),
				new B().cmd("kill @e[tag=v1ndemo]").list()));

		l.add(new Scene("07_Авто_водичка", "Авто-водичка", false, true,
				new B().cmd("gamemode survival").cmd("effect give @s resistance 25 4 true")
						.cmd("item replace entity @s weapon.mainhand with diamond_sword").cmd("give @s water_bucket")
						.run(() -> Modules.WATER_MLG.setEnabled(true)).look(0, 65).wait(30).list(),
				new B().cmd("tp @s ~ ~32 ~").wait(115).list(),
				new B().cmd("gamemode creative").list()));

		l.add(new Scene("08_Kill_Effects", "Kill Effects", false, false,
				new B().look(0, 12).wait(30).list(),
				new B().wait(10).run(() -> Modules.KILL_FX.preview()).wait(55).list(), List.of()));

		l.add(new Scene("09_Меню", "Меню на Z", true, false,
				new B().look(0, -5).wait(30).list(),
				new B().wait(10).run(() -> MinecraftClient.getInstance().setScreen(new ClickGuiScreen())).wait(90)
						.run(() -> MinecraftClient.getInstance().setScreen(null)).wait(10).list(), List.of()));

		l.add(new Scene("10_Мини_карта", "Мини-карта и карта мира", true, true,
				new B().cmd("time set 6000").look(0, 0).wait(30).list(),
				new B().hold(() -> MinecraftClient.getInstance().options.forwardKey, true).wait(60)
						.hold(() -> MinecraftClient.getInstance().options.forwardKey, false)
						.run(() -> MinecraftClient.getInstance().setScreen(new WorldMapScreen())).wait(70)
						.run(() -> MinecraftClient.getInstance().setScreen(null)).wait(10).list(), List.of()));

		l.add(new Scene("11_Зум", "Зум", false, false,
				new B().look(0, -3).wait(30).list(),
				new B().wait(15).hold(() -> ZoomModule.KEY, true).wait(55).hold(() -> ZoomModule.KEY, false).wait(20).list(),
				List.of()));

		l.add(new Scene("12_Финал", "Финал: закат", false, false,
				new B().cmd("time set 12800").look(0, -8).wait(40).list(),
				new B().pan(220, 55, 3).list(), List.of()));
		return l;
	}

	// ======================================================================== запуск

	/** Запустить выбранные сцены. Возвращает текст ошибки или null. */
	public static String start(List<Scene> scenes, boolean plainLook) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || !mc.isInSingleplayer()) return "Зайди в одиночный мир (с читами)";
		if (!com.v1n41k.v1ntools.record.FFmpeg.available()) return "Нужен ffmpeg для записи (Z → Записи)";
		if (running() || scenes.isEmpty()) return null;

		savedSky = Config.INSTANCE.sky.enabled;
		savedSkyMode = Config.INSTANCE.sky.mode;
		savedGamma = Modules.GAMMA.isEnabled();
		savedMlg = Modules.WATER_MLG.isEnabled();
		savedCreeper = Modules.CREEPER_SAVE.isEnabled();
		savedTraj = Modules.TRAJ.isEnabled();
		Modules.TRAJ.setEnabled(true);

		baseYaw = mc.player.getYaw();
		plain = plainLook;
		queue.clear();
		queue.addAll(scenes);
		total = scenes.size();
		sceneNumber = 0;
		CinemaCamera.setForcedSpeed(3.2f);
		Modules.CINEMA.applyBob(mc);
		mc.setScreen(null);
		return null;
	}

	public static void stop() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (scene != null && phase == Phase.REC) Recorder.stopRecording("Демо_" + scene.id(), null);
		queue.clear();
		scene = null;
		releaseKeys();
		CinemaCamera.setForcedSpeed(-1);

		Config.INSTANCE.sky.enabled = savedSky;
		Config.INSTANCE.sky.mode = savedSkyMode;
		Modules.GAMMA.setEnabled(savedGamma);
		Modules.WATER_MLG.setEnabled(savedMlg);
		Modules.CREEPER_SAVE.setEnabled(savedCreeper);
		Modules.TRAJ.setEnabled(savedTraj);
		Modules.CINEMA.applyBob(mc);
		Config.save();
		if (mc.player != null) {
			mc.inGameHud.getChatHud().addMessage(Text.literal("● Демо закончено. Видео — в Z → Записи (файлы «Демо_…»).").formatted(Formatting.GRAY));
		}
	}

	private static void releaseKeys() {
		for (KeyBinding k : held) k.setPressed(false);
		held.clear();
	}

	// ======================================================================== каждый тик

	public static void tick(MinecraftClient mc) {
		if (!running()) return;
		ClientPlayerEntity p = mc.player;
		if (p == null || p.isDead() || mc.currentScreen instanceof GameMenuScreen) {
			stop();
			return;
		}
		if (scene == null) {
			scene = queue.remove(0);
			sceneNumber++;
			phase = Phase.PREP;
			begin(scene.prep());
		}

		if (stepIdx < steps.size()) {
			Step s = steps.get(stepIdx);
			if (stepTick == 0 && s.start() != null) s.start().run();
			if (s.each() != null) s.each().accept(stepTick);
			stepTick++;
			if (stepTick >= Math.max(1, s.ticks())) {
				stepIdx++;
				stepTick = 0;
			}
			return;
		}

		// шаги фазы закончились — переходим к следующей
		switch (phase) {
			case PREP -> {
				Recorder.startRecording();
				phase = Phase.REC;
				begin(scene.steps());
			}
			case REC -> {
				Recorder.stopRecording("Демо_" + scene.id(), null);
				releaseKeys();
				phase = Phase.AFTER;
				begin(scene.after());
			}
			case AFTER -> {
				phase = Phase.GAP;
				begin(new B().wait(60).list()); // пауза, пока сохраняется видео
			}
			case GAP -> {
				scene = null;
				if (queue.isEmpty()) stop();
			}
		}
	}

	private static void begin(List<Step> s) {
		steps = s;
		stepIdx = 0;
		stepTick = 0;
	}

	// ======================================================================== конструктор шагов

	private interface KeySupplier { KeyBinding get(); }

	private static final class B {
		private final List<Step> s = new ArrayList<>();

		B wait(int ticks) { s.add(new Step(ticks, null, null)); return this; }

		B run(Runnable r) { s.add(new Step(1, r, null)); return this; }

		B cmd(String command) {
			return run(() -> {
				MinecraftClient mc = MinecraftClient.getInstance();
				if (mc.player != null) mc.player.networkHandler.sendChatCommand(command);
			});
		}

		/** Повернуть камеру (yaw — от начального направления). */
		B look(float yaw, float pitch) {
			return run(() -> CinemaCamera.setTarget(baseYaw + yaw, pitch));
		}

		/** Плавно повернуть на dYaw/dPitch за ticks тиков. */
		B pan(int ticks, float dYaw, float dPitch) {
			s.add(new Step(ticks, null, i -> CinemaCamera.setTarget(
					CinemaCamera.targetYaw() + dYaw / ticks, CinemaCamera.targetPitch() + dPitch / ticks)));
			return this;
		}

		/** Навестись на ближайшего кадавра с учётом падения стрелы. */
		B aimAtHusk() {
			return run(() -> {
				MinecraftClient mc = MinecraftClient.getInstance();
				if (mc.player == null || mc.world == null) return;
				net.minecraft.entity.Entity best = null;
				double bd = 30;
				for (net.minecraft.entity.Entity e : mc.world.getEntities()) {
					if (e instanceof net.minecraft.entity.mob.HuskEntity && e.distanceTo(mc.player) < bd) {
						bd = e.distanceTo(mc.player);
						best = e;
					}
				}
				if (best == null) return;
				net.minecraft.util.math.Vec3d eye = mc.player.getEyePos();
				net.minecraft.util.math.Vec3d to = best.getBoundingBox().getCenter();
				double dx = to.x - eye.x, dz = to.z - eye.z;
				double h = Math.sqrt(dx * dx + dz * dz);
				double t = h / 2.9;                         // тиков до цели (стрела ~3 бл/тик)
				double dy = to.y + 0.15 + 0.05 * t * t / 2 - (eye.y - 0.1);
				float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
				float pitch = (float) -Math.toDegrees(Math.atan2(dy, h));
				float cur = CinemaCamera.targetYaw();
				CinemaCamera.setTarget(cur + net.minecraft.util.math.MathHelper.wrapDegrees(yaw - cur), pitch);
			});
		}

		B hold(KeySupplier key, boolean on) {
			return run(() -> {
				KeyBinding k = key.get();
				if (k == null) return;
				k.setPressed(on);
				if (on) held.add(k); else held.remove(k);
			});
		}

		List<Step> list() { return List.copyOf(s); }
	}
}
