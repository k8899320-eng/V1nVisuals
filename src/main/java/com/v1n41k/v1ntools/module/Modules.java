package com.v1n41k.v1ntools.module;

import net.minecraft.client.MinecraftClient;

import java.util.List;

/** Список всех модулей. Новый модуль — просто добавить сюда. */
public final class Modules {
	public static final DeathModule DEATH = new DeathModule();
	public static final GammaModule GAMMA = new GammaModule();
	public static final ArmorHudModule ARMOR_HUD = new ArmorHudModule();
	public static final MinimapModule MINIMAP = new MinimapModule();
	public static final TitleMenuModule TITLE_MENU = new TitleMenuModule();
	public static final PerformanceModule PERF = new PerformanceModule();
	public static final ItemScrollerModule SCROLLER = new ItemScrollerModule();

	public static final SkyModule SKY = new SkyModule();
	public static final AutoSprintModule SPRINT = new AutoSprintModule();
	public static final HudWidgetsModules.HeldItems HELD = new HudWidgetsModules.HeldItems();
	public static final HudWidgetsModules.InventoryHud INVENTORY = new HudWidgetsModules.InventoryHud();
	public static final HudWidgetsModules.EffectsHud EFFECTS = new HudWidgetsModules.EffectsHud();

	public static final ComboModule COMBO = new ComboModule();
	public static final ViewModelModule VIEW_MODEL = new ViewModelModule();
	public static final SkinModule SKIN = new SkinModule();
	public static final ZoomModule ZOOM = new ZoomModule();
	public static final LookAtModule LOOK = new LookAtModule();
	public static final AnvilModule ANVIL = new AnvilModule();
	public static final BackupModule BACKUP = new BackupModule();
	public static final WaypointsModule WAYPOINTS = new WaypointsModule();
	public static final WaterMlgModule WATER_MLG = new WaterMlgModule();
	public static final ShieldBreakerModule SHIELD_BREAKER = new ShieldBreakerModule();
	public static final KillEffectsModule KILL_FX = new KillEffectsModule();
	public static final TrajectoriesModule TRAJ = new TrajectoriesModule();
	public static final RecordModule RECORD = new RecordModule();
	public static final SocialModule SOCIAL = new SocialModule();
	public static final CreeperSaveModule CREEPER_SAVE = new CreeperSaveModule();
	public static final CinemaModule CINEMA = new CinemaModule();
	public static final QuickChestModule QUICK_CHEST = new QuickChestModule();
	public static final ElytraSwapModule ELYTRA_SWAP = new ElytraSwapModule();
	public static final ClockModule CLOCK = new ClockModule();
	public static final DamageNumbersModule DAMAGE = new DamageNumbersModule();
	public static final HitFxModule HIT_FX = new HitFxModule();
	public static final MenuAnimModule MENU_ANIM = new MenuAnimModule();
	public static final DurabilityModule DURABILITY = new DurabilityModule();

	public static final List<Module> ALL = List.of(
			GAMMA, SKY, CINEMA, TRAJ, DAMAGE, HIT_FX, MENU_ANIM, VIEW_MODEL, KILL_FX, SKIN, TITLE_MENU,
			MINIMAP, WAYPOINTS, CLOCK, LOOK, ARMOR_HUD, EFFECTS, COMBO, HELD, INVENTORY,
			RECORD, SOCIAL, ZOOM, SPRINT, WATER_MLG, ELYTRA_SWAP, DURABILITY, CREEPER_SAVE, SHIELD_BREAKER, QUICK_CHEST, SCROLLER, ANVIL, DEATH, BACKUP, PERF);

	private Modules() {}

	public static void tick(MinecraftClient client) {
		for (Module m : ALL) m.tick(client);
	}
}
