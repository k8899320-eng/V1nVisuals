package com.v1n41k.v1ntools.waypoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.v1n41k.v1ntools.V1nToolsClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.WorldSavePath;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Метки игрока. Хранятся отдельно для каждого мира/сервера в config/v1nvisuals/waypoints.json. */
public final class WaypointStore {
	public static final int[] COLORS = {0xFF5BC8FF, 0xFFFF6B6B, 0xFF7BD389, 0xFFF2C94C, 0xFFA45BFF, 0xFFFF9A3C, 0xFFFF6BC1, 0xFFFFFFFF};

	public static class Waypoint {
		public String name;
		public int x, y, z;
		public String dim;
		public int color;
		public boolean visible = true;

		public Waypoint() {}

		public Waypoint(String name, int x, int y, int z, String dim, int color) {
			this.name = name; this.x = x; this.y = y; this.z = z; this.dim = dim; this.color = color;
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("v1nvisuals").resolve("waypoints.json");
	private static Map<String, List<Waypoint>> data = new HashMap<>();
	private static boolean loaded;

	private WaypointStore() {}

	private static void load() {
		if (loaded) return;
		loaded = true;
		try {
			if (Files.exists(FILE)) {
				try (Reader r = Files.newBufferedReader(FILE)) {
					Map<String, List<Waypoint>> m = GSON.fromJson(r, new TypeToken<Map<String, List<Waypoint>>>() {}.getType());
					if (m != null) data = new HashMap<>(m);
				}
			}
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("Не удалось прочитать метки", e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE)) {
				GSON.toJson(data, w);
			}
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("Не удалось сохранить метки", e);
		}
	}

	/** Ключ текущего мира: папка одиночного мира или адрес сервера. */
	public static String worldKey(MinecraftClient mc) {
		IntegratedServer server = mc.getServer();
		if (server != null) {
			Path p = server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize();
			return "sp:" + p.getFileName();
		}
		ServerInfo info = mc.getCurrentServerEntry();
		if (info != null) return "mp:" + info.address.toLowerCase();
		return "other";
	}

	public static String dim(MinecraftClient mc) {
		return mc.world == null ? "" : mc.world.getRegistryKey().getValue().toString();
	}

	/** Все метки текущего мира (изменяемый список). */
	public static List<Waypoint> all(MinecraftClient mc) {
		load();
		return data.computeIfAbsent(worldKey(mc), k -> new ArrayList<>());
	}

	public static Waypoint add(MinecraftClient mc, String name, int x, int y, int z) {
		List<Waypoint> list = all(mc);
		int color = COLORS[list.size() % COLORS.length];
		if (name == null || name.isBlank()) name = "Метка " + (list.size() + 1);
		Waypoint w = new Waypoint(name.trim(), x, y, z, dim(mc), color);
		list.add(w);
		save();
		return w;
	}

	public static void remove(MinecraftClient mc, Waypoint w) {
		all(mc).remove(w);
		save();
	}
}
