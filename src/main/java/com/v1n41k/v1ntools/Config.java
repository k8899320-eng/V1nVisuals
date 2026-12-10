package com.v1n41k.v1ntools;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки мода. Хранятся в config/v1ntools.json. */
public class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("v1ntools.json");

	public static Config INSTANCE = new Config();

	/** Версия настроек — чтобы при обновлении мода поменять старые значения на новые стандартные. */
	public int version = 0;
	private static final int CURRENT_VERSION = 6;

	public DeathSettings death = new DeathSettings();
	public GammaSettings gamma = new GammaSettings();
	public ArmorSettings armor = new ArmorSettings();
	public UiSettings ui = new UiSettings();
	public MinimapSettings minimap = new MinimapSettings();
	public PerfSettings perf = new PerfSettings();
	public ScrollerSettings scroller = new ScrollerSettings();
	public SkySettings sky = new SkySettings();
	public SprintSettings sprint = new SprintSettings();
	public GlowSettings glow = new GlowSettings();
	public HudSettings hud = new HudSettings();
	public KillFxSettings killfx = new KillFxSettings();
	public ViewModelSettings viewmodel = new ViewModelSettings();
	public SkinSettings skin = new SkinSettings();
	public ZoomSettings zoom = new ZoomSettings();
	public LookSettings look = new LookSettings();
	public AnvilSettings anvil = new AnvilSettings();
	public BackupSettings backup = new BackupSettings();
	public WaypointSettings waypoints = new WaypointSettings();
	public MlgSettings mlg = new MlgSettings();
	public ShieldBreakSettings shieldBreak = new ShieldBreakSettings();
	public TrajSettings traj = new TrajSettings();
	public RecordSettings rec = new RecordSettings();
	public SocialSettings social = new SocialSettings();
	public CreeperSaveSettings creeperSave = new CreeperSaveSettings();
	public CinemaSettings cinema = new CinemaSettings();
	public QuickChestSettings quickChest = new QuickChestSettings();
	public ElytraSwapSettings elytraSwap = new ElytraSwapSettings();
	public ClockSettings clock = new ClockSettings();
	public DamageSettings damage = new DamageSettings();
	public HitFxSettings hitFx = new HitFxSettings();
	public MenuAnimSettings menuAnim = new MenuAnimSettings();
	public DurabilitySettings durability = new DurabilitySettings();
	public FriendsMapSettings friendsMap = new FriendsMapSettings();

	public static class DeathSettings {
		public boolean enabled = true;
		public boolean showCoords = true;
		public boolean showCause = true;
		public boolean showTime = true;
		public boolean showHud = true;
		public boolean sendToChat = true;
	}

	public static class GammaSettings {
		public boolean enabled = false;
		public int level = 1500;     // в процентах, как в настройке «Яркость»
		public boolean smooth = true;
	}

	public static class ArmorSettings {
		public boolean enabled = true;
		public boolean showPercent = true;
		public boolean showBar = true;
		public boolean glow = true;
		public boolean lowSound = true;
	}

	public static class UiSettings {
		public boolean customTitle = true;
	}

	public static class MinimapSettings {
		public boolean enabled = true;
		public int size = 64;
		public int zoom = 2;          // 1..4 настоящих пикселя экрана на блок
		public boolean rotate = false;
		public boolean coords = true;
		public boolean biome = true;
		public boolean players = false;
		public boolean mobs = false;
		public boolean names = true;
		public boolean left = true;   // true = левый верхний угол
	}

	public static class PerfSettings {
		public boolean enabled = true;
		public int backgroundFps = 30;
	}

	public static class ScrollerSettings {
		public boolean enabled = true;
		public boolean shiftDrag = true;
		public boolean wheel = true;
	}

	public static class SkySettings {
		public boolean enabled = false;
		public int mode = 0;            // 0 = Аврора, 1 = Звёзды
		public int brightness = 80;     // %
		public boolean daytime = false; // показывать и днём
	}

	public static class SprintSettings {
		public boolean enabled = false;
	}

	public static class GlowSettings {
		public boolean enabled = false;
		public int hue = 210;           // старое поле, больше не используется
		public int color = 0;           // индекс в списке цветов
		public boolean groundItems = true; // теперь: контур предмета в руке
		public int radius = 2;          // толщина контура 1..5
		public boolean heldItems = true;
	}

	/** HUD-элементы, которые можно двигать мышью в чате. Позиции — доли экрана 0..1. */
	public static class HudSettings {
		public boolean heldEnabled = false;
		public float heldX = 0.82f, heldY = 0.62f;
		public boolean invEnabled = false;
		public float invX = 0.01f, invY = 0.45f;
		public boolean effectsEnabled = true;
		public boolean hideVanillaEffects = true;
		public float effectsX = 0.99f, effectsY = 0.30f;
		public float heldScale = 1f, invScale = 0.75f, effectsScale = 0.8f;
		public boolean comboEnabled = true;
		public float comboX = 0.5f, comboY = 0.62f, comboScale = 1f;
		public float armorX = -1f, armorY = -1f, armorScale = 1f;   // -1 = авто (слева от хотбара)
	}

	/** Положение предметов в руках от первого лица. Смещения в сотых долях блока, поворот в градусах. */
	public static class ViewModelSettings {
		public boolean enabled = false;
		public int rightX = 0, rightY = 0, rightZ = 0, rightScale = 100, rightRot = 0;
		public int leftX = 0, leftY = 0, leftZ = 0, leftScale = 100, leftRot = 0;
	}

	/** Свой скин и плащ (видят игроки с V1nVisuals). */
	public static class SkinSettings {
		public boolean enabled = true;
		public boolean slim = false;
		public int cape = 0;
		public String uploadedPath = "";
		public String hat = "";
		public String boots = "";
		public String back = "";
		public String pet = "";
	}

	public static class ZoomSettings {
		public boolean enabled = true;
		public int level = 4;          // во сколько раз приближать
		public boolean smooth = true;
		public boolean slowMouse = true;
	}

	/** «Что это»: подсказка о блоке/мобе под прицелом. */
	public static class LookSettings {
		public boolean enabled = true;
		public boolean tool = true;
		public boolean growth = true;
		public boolean mobHealth = true;
		public float x = 0.5f, y = 0.01f, scale = 1f;
	}

	public static class AnvilSettings {
		public boolean enabled = true;
	}

	public static class BackupSettings {
		public boolean enabled = true;
		public boolean auto = false;
		public int autoMinutes = 30;
		public int keep = 5;
	}

	public static class WaypointSettings {
		public boolean enabled = true;
		public boolean onScreen = true;
		public boolean onMinimap = true;
		public int maxDistance = 2000;
	}

	public static class MlgSettings {
		public boolean enabled = false;
		public int minFall = 10;
		public boolean fromInventory = true;
		public boolean pickup = true;
	}

	public static class ShieldBreakSettings {
		public boolean enabled = false;
		public boolean onlyBlocking = true;
		public boolean fromInventory = true;
	}

	public static class KillFxSettings {
		public boolean enabled = true;
		public int effect = 0;          // 0 = Разбитое сердце
		public boolean onlyMine = true; // только игроки, которых убил ты
	}

	public static class TrajSettings {
		public boolean enabled = true;
		public boolean own = true;
		public boolean others = true;
		public boolean othersThrowables = false;
		public boolean flying = true;
		public int width = 2;
	}

	public static class RecordSettings {
		public boolean enabled = true;     // повтор F9 (запись последних секунд в фоне)
		public int quality = 1;            // 0 — как экран, 1 — половина, 2 — четверть
		public int fps = 30;
		public int replaySeconds = 30;
		public boolean audio = true;
		public boolean showIndicator = true;
		public String audioDevice = "";    // пусто — найти самому
		public boolean watermark = true;   // «V1nVisuals» в углу видео
		public boolean watermarkNick = true;
	}

	public static class ClockSettings {
		public boolean enabled = true;
		public boolean nightWarn = true;
		public float x = 0.99f, y = 0.01f, scale = 1f;
	}

	public static class DamageSettings {
		public boolean enabled = true;
		public boolean onlyMine = true;
		public boolean hearts = false;
	}

	public static class HitFxSettings {
		public boolean enabled = true;
		public int amount = 100;
	}

	public static class MenuAnimSettings {
		public boolean enabled = true;
		public int durationMs = 160;
	}

	public static class DurabilitySettings {
		public boolean enabled = true;
		public int threshold = 20;
		public boolean sound = true;
	}

	public static class FriendsMapSettings {
		public boolean enabled = true;
		public boolean onMinimap = true;
		public boolean onScreen = true;
	}

	public static class ElytraSwapSettings {
		public boolean enabled = true;
		public boolean autoFly = true;
		public boolean fireworks = true;
	}

	public static class QuickChestSettings {
		public boolean enabled = true;
		public boolean includeHotbar = true;
	}

	public static class CinemaSettings {
		public boolean enabled = false;
		public boolean smoothCamera = true;
		public int smoothness = 4;
		public int bars = 1;
		public boolean vignette = true;
		public boolean grain = true;
		public int tone = 1;
		public boolean hideHud = true;
		public boolean hideHand = true;
		public boolean noBob = true;
	}

	public static class CreeperSaveSettings {
		public boolean enabled = true;
		public int range = 8;
		public boolean turn = true;
		public boolean fromInventory = true;
	}

	public static class SocialSettings {
		public boolean enabled = true;
		public boolean notify = true;
		public boolean sounds = true;
		public int callVolume = 100;
		public boolean pushToTalk = false;
		public int micVolume = 100;
	}

	public static void load() {
		try {
			if (!Files.exists(FILE)) {
				INSTANCE.version = CURRENT_VERSION;
			} else {
				try (Reader r = Files.newBufferedReader(FILE)) {
					Config c = GSON.fromJson(r, Config.class);
					if (c != null) {
						if (c.death == null) c.death = new DeathSettings();
						if (c.gamma == null) c.gamma = new GammaSettings();
						if (c.armor == null) c.armor = new ArmorSettings();
						if (c.ui == null) c.ui = new UiSettings();
						if (c.minimap == null) c.minimap = new MinimapSettings();
						if (c.perf == null) c.perf = new PerfSettings();
						if (c.scroller == null) c.scroller = new ScrollerSettings();
						if (c.sky == null) c.sky = new SkySettings();
						if (c.sprint == null) c.sprint = new SprintSettings();
						if (c.glow == null) c.glow = new GlowSettings();
						if (c.hud == null) c.hud = new HudSettings();
						if (c.killfx == null) c.killfx = new KillFxSettings();
						if (c.viewmodel == null) c.viewmodel = new ViewModelSettings();
						if (c.skin == null) c.skin = new SkinSettings();
						if (c.zoom == null) c.zoom = new ZoomSettings();
						if (c.look == null) c.look = new LookSettings();
						if (c.anvil == null) c.anvil = new AnvilSettings();
						if (c.backup == null) c.backup = new BackupSettings();
						if (c.waypoints == null) c.waypoints = new WaypointSettings();
						if (c.mlg == null) c.mlg = new MlgSettings();
						if (c.shieldBreak == null) c.shieldBreak = new ShieldBreakSettings();
						if (c.traj == null) c.traj = new TrajSettings();
						if (c.rec == null) c.rec = new RecordSettings();
						if (c.social == null) c.social = new SocialSettings();
						if (c.creeperSave == null) c.creeperSave = new CreeperSaveSettings();
						if (c.cinema == null) c.cinema = new CinemaSettings();
						if (c.quickChest == null) c.quickChest = new QuickChestSettings();
						if (c.elytraSwap == null) c.elytraSwap = new ElytraSwapSettings();
						if (c.clock == null) c.clock = new ClockSettings();
						if (c.damage == null) c.damage = new DamageSettings();
						if (c.hitFx == null) c.hitFx = new HitFxSettings();
						if (c.menuAnim == null) c.menuAnim = new MenuAnimSettings();
						if (c.durability == null) c.durability = new DurabilitySettings();
						if (c.friendsMap == null) c.friendsMap = new FriendsMapSettings();
						if (c.version < 5) {
							// HUD-элементы стали меньше по умолчанию
							c.hud.invScale = 0.75f;
							c.hud.effectsScale = 0.8f;
							c.hud.heldScale = 1f;
							c.hud.comboScale = 1f;
						}
						if (c.version < 6) {
							// «Подсветка предметов» теперь — контур в руке; radius = толщина 1..5
							c.glow.radius = 2;
							c.glow.groundItems = true;
						}
						if (c.version < 4) {
							// мини-карта по умолчанию стала 64 px в левом верхнем углу
							c.minimap.size = 64;
							c.minimap.zoom = 2;
							c.minimap.left = true;
							c.minimap.names = true;
						}
						c.version = CURRENT_VERSION;
						INSTANCE = c;
					}
				}
			}
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("Не удалось прочитать конфиг, беру стандартный", e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE)) {
				GSON.toJson(INSTANCE, w);
			}
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("Не удалось сохранить конфиг", e);
		}
	}
}
