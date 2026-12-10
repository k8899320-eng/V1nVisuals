package com.v1n41k.v1ntools;

import com.v1n41k.v1ntools.death.DeathTracker;
import com.v1n41k.v1ntools.hud.DeathHud;
import com.v1n41k.v1ntools.hud.HudEditor;
import java.util.List;
import com.v1n41k.v1ntools.module.Modules;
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

	@Override
	public void onInitializeClient() {
		Config.load();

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
		SocialModule.DECLINE_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.v1ntools.call_decline", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, category));
		FFmpeg.detectAsync();

		ClientTickEvents.START_CLIENT_TICK.register(Modules.SHIELD_BREAKER::onStartTick);
		ClientTickEvents.START_CLIENT_TICK.register(Modules.CREEPER_SAVE::onStartTick);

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
		Modules.TITLE_MENU.register();
		Modules.SCROLLER.register();
		Modules.SKY.register();
		Modules.COMBO.register();
		Modules.ANVIL.register();
		Modules.KILL_FX.register();
		Modules.TRAJ.register();
		HudEditor.register(List.of(Modules.EFFECTS, Modules.COMBO, Modules.HELD, Modules.INVENTORY, Modules.ARMOR_HUD, Modules.LOOK));
		registerPacks();

		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "waypoints"), Modules.WAYPOINTS::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
				Identifier.of(MOD_ID, "minimap"), Modules.MINIMAP::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
				Identifier.of(MOD_ID, "armor_hud"), Modules.ARMOR_HUD::render);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.of(MOD_ID, "death_panel"), DeathHud::render);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.of(MOD_ID, "widgets"), (ctx, tick) -> {
					boolean edit = HudEditor.isEditing();
					Modules.EFFECTS.renderHud(ctx, edit);
					Modules.HELD.renderHud(ctx, edit);
					Modules.INVENTORY.renderHud(ctx, edit);
					Modules.COMBO.renderHud(ctx, edit);
					Modules.LOOK.renderLookAt(ctx, edit);
				});
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.of(MOD_ID, "record_social"), (ctx, tick) -> {
					Modules.RECORD.renderHud(ctx);
					Modules.SOCIAL.renderHud(ctx);
				});
		// Ванильные иконки эффектов прячем, если включён наш список эффектов
		HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, original -> (ctx, tick) -> {
			if (!Modules.EFFECTS.hideVanilla()) original.render(ctx, tick);
		});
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
