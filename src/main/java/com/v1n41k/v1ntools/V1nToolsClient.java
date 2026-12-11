package com.v1n41k.v1ntools;

import com.v1n41k.v1ntools.death.DeathTracker;
import com.v1n41k.v1ntools.hud.DeathHud;
import com.v1n41k.v1ntools.hud.HudEditor;
import java.util.List;
import com.v1n41k.v1ntools.module.Modules;
import com.v1n41k.v1ntools.module.CinemaModule;
import com.v1n41k.v1ntools.module.ElytraSwapModule;
import com.v1n41k.v1ntools.module.CreeperSaveModule;
import com.v1n41k.v1ntools.module.RecordModule;
import com.v1n41k.v1ntools.module.SocialModule;
import com.v1n41k.v1ntools.record.FFmpeg;
import com.v1n41k.v1ntools.record.Recorder;
import com.v1n41k.v1ntools.social.SocialService;
import com.v1n41k.v1ntools.module.WaypointsModule;
import com.v1n41k.v1ntools.module.ZoomModule;
import com.v1n41k.v1ntools.ui.ClickGuiScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.text.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class V1nToolsClient implements ClientModInitializer {
	public static final String MOD_ID = "v1ntools";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static KeyBinding OPEN_MENU;

	@SuppressWarnings("unchecked")
	private static net.minecraft.client.render.entity.feature.FeatureRendererContext<
			net.minecraft.client.render.entity.state.PlayerEntityRenderState,
			net.minecraft.client.render.entity.model.PlayerEntityModel> castCtx(Object renderer) {
		return (net.minecraft.client.render.entity.feature.FeatureRendererContext<
				net.minecraft.client.render.entity.state.PlayerEntityRenderState,
				net.minecraft.client.render.entity.model.PlayerEntityModel>) renderer;
	}

	@Override
	public void onInitializeClient() {
		Config.load();

		com.v1n41k.v1ntools.shulker.ShulkerClient.register();

		// косметика V1nVisuals на игроках
		net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
				(type, renderer, helper, ctx) -> {
					if (renderer instanceof net.minecraft.client.render.entity.PlayerEntityRenderer) {
						helper.register(new com.v1n41k.v1ntools.cosmetic.CosmeticsFeature(castCtx(renderer)));
					}
				});

		KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
		OPEN_MENU = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, category));

		ZoomModule.KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.zoom", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, category));
		WaypointsModule.ADD_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.waypoint", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, category));
		WaypointsModule.MAP_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.worldmap", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, category));

		RecordModule.RECORD_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.record", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, category));
		RecordModule.REPLAY_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.replay", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F9, category));
		CreeperSaveModule.KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.creeper_save", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, category));
		SocialModule.QUICK_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.quick_chat", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
		SocialModule.PTT_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.ptt", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, category));
		SocialModule.DECLINE_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.call_decline", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, category));
		com.v1n41k.v1ntools.record.CleanShot.KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.clean_shot", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F12, category));
		ElytraSwapModule.KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.elytra_swap", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, category));
		CinemaModule.KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.cinema", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F6, category));
		FFmpeg.detectAsync();

		ClientTickEvents.START_CLIENT_TICK.register(Modules.SHIELD_BREAKER::onStartTick);
		ClientTickEvents.START_CLIENT_TICK.register(Modules.CREEPER_SAVE::onStartTick);
		ClientTickEvents.START_CLIENT_TICK.register(Modules.ELYTRA_SWAP::onStartTick);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (OPEN_MENU.wasPressed()) {
				if (client.currentScreen == null) {
					client.setScreen(new ClickGuiScreen());
				}
			}
			Modules.tick(client);
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			Modules.ZOOM.restore(client);
			Modules.GAMMA.restoreOnExit(client);
			Recorder.shutdown();
			SocialService.shutdown();
		});

		DeathTracker.register();
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
				(handler, sender, client) -> com.v1n41k.v1ntools.skin.SkinService.onJoin());
		Modules.TITLE_MENU.register();
		Modules.SCROLLER.register();
		Modules.SKY.register();
		Modules.COMBO.register();
		Modules.ANVIL.register();
		Modules.KILL_FX.register();
		Modules.TRAJ.register();
		Modules.QUICK_CHEST.register();
		Modules.HIT_FX.register();
		Modules.MENU_ANIM.register();
		HudEditor.register(List.of(Modules.CLOCK, Modules.EFFECTS, Modules.COMBO, Modules.HELD, Modules.INVENTORY, Modules.ARMOR_HUD, Modules.LOOK));
		registerPacks();

		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "waypoints"), (ctx, tick) -> { if (!hud()) Modules.WAYPOINTS.render(ctx, tick); });
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "minimap"), (ctx, tick) -> { if (!hud()) Modules.MINIMAP.render(ctx, tick); });
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
				Identifier.of(MOD_ID, "armor_hud"), (ctx, tick) -> { if (!hud()) Modules.ARMOR_HUD.render(ctx, tick); });
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.of(MOD_ID, "death_panel"), (ctx, tick) -> { if (!hud()) DeathHud.render(ctx, tick); });
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.of(MOD_ID, "widgets"), (ctx, tick) -> {
					if (hud()) return;
					boolean edit = HudEditor.isEditing();
					Modules.EFFECTS.renderHud(ctx, edit);
					Modules.HELD.renderHud(ctx, edit);
					Modules.INVENTORY.renderHud(ctx, edit);
					Modules.COMBO.renderHud(ctx, edit);
					Modules.LOOK.renderLookAt(ctx, edit);
					Modules.CLOCK.renderHud(ctx, edit);
					Modules.DURABILITY.renderHud(ctx);
				});
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "damage_numbers"), (ctx, tick) -> Modules.DAMAGE.render(ctx, tick));
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "voice_talkers"), (ctx, tick) -> Modules.SOCIAL.renderTalkers(ctx, tick));
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.of(MOD_ID, "record_social"), (ctx, tick) -> {
					if (hud()) return;
					Modules.RECORD.renderHud(ctx);
					Modules.SOCIAL.renderHud(ctx);
				});
		// Ванильные иконки эффектов прячем, если включён наш список эффектов
		HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, original -> (ctx, tick) -> {
			if (!Modules.EFFECTS.hideVanilla()) original.render(ctx, tick);
		});

		// Кино-режим: картинка (полосы, затемнение, зерно) — самым первым слоем, под всем интерфейсом
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "cinema"), (ctx, tick) -> Modules.CINEMA.renderOverlay(ctx));
		// и прячем весь обычный интерфейс игры
		for (Identifier id : List.of(VanillaHudElements.CROSSHAIR, VanillaHudElements.SPECTATOR_MENU, VanillaHudElements.HOTBAR,
				VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR,
				VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
				VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP, VanillaHudElements.STATUS_EFFECTS,
				VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD, VanillaHudElements.OVERLAY_MESSAGE,
				VanillaHudElements.TITLE_AND_SUBTITLE, VanillaHudElements.PLAYER_LIST, VanillaHudElements.SUBTITLES)) {
			HudElementRegistry.replaceElement(id, original -> (ctx, tick) -> {
				if (!hud()) original.render(ctx, tick);
			});
		}
		HudElementRegistry.replaceElement(VanillaHudElements.CHAT, original -> (ctx, tick) -> {
			// чат прячем, только пока он не открыт
			if (!hud() || net.minecraft.client.MinecraftClient.getInstance().currentScreen != null) original.render(ctx, tick);
		});
	}

	/** true — интерфейс сейчас спрятан кино-режимом. */
	private static boolean hud() {
		return Modules.CINEMA.hidesHud();
	}

	/** Встроенные наборы ресурсов: включены по умолчанию, их можно выключить в «Наборах ресурсов». */
	private static void registerPacks() {
		ModContainer mod = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow();
		ResourceLoader.registerBuiltinPack(Identifier.of(MOD_ID, "vanilla_plus"), mod,
				Text.literal("Vanilla+ (V1nVisuals)"), PackActivationType.DEFAULT_ENABLED);
		ResourceLoader.registerBuiltinPack(Identifier.of(MOD_ID, "mini_items"), mod,
				Text.literal("Mini Items (V1nVisuals)"), PackActivationType.DEFAULT_ENABLED);
		ResourceLoader.registerBuiltinPack(Identifier.of(MOD_ID, "v1n_ui"), mod,
				Text.literal("V1nVisuals: интерфейс"), PackActivationType.DEFAULT_ENABLED);
	}
}
