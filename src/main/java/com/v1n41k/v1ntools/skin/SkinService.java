package com.v1n41k.v1ntools.skin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Скины и плащи V1nVisuals. Хранятся на нашем сервере (Supabase),
 * поэтому их видят только игроки, у которых стоит мод. Работает и на пиратке.
 *
 * Защита ника: при первой загрузке мод создаёт секретный ключ (config/v1nvisuals/token.txt).
 * Поменять скин на этом нике потом можно только с этим ключом.
 */
public final class SkinService {
	// Адрес сервера и публичный ключ (его можно показывать, права ограничены на сервере)
	public static final String BASE_URL = "https://crjfdbkptnzrgcmvfjvk.supabase.co";
	public static final String ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImNyamZkYmtwdG56cmdjbXZmanZrIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY4Mzg2MjgsImV4cCI6MjExMjQxNDYyOH0.WIxrCCHDPOeq0CnvRp420Mr5PQ__huM37z1LsSS3xFU";
	private static final String BUCKET = "v1n-skins";

	public static final String[] CAPE_IDS = {"", "v1n", "aurora", "fire", "night", "snow",
			"galaxy", "rainbow", "creeper", "ice", "lava", "gold", "sakura", "ocean", "mint", "matrix"};
	public static final String[] CAPE_NAMES = {"Без плаща", "V1n", "Аврора", "Огонь", "Ночь", "Снег",
			"Галактика", "Радуга", "Крипер", "Лёд", "Лава", "Золото", "Сакура", "Океан", "Мята", "Матрица"};

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	/** Что известно про игрока. skinId == null — скина нет (или ещё не загрузился). */
	private record Profile(String skinPath, boolean slim, String cape, long fetchedAt, Identifier skinAsset,
	                       String hat, String boots, String back, String pet) {
		Profile(String skinPath, boolean slim, String cape, long fetchedAt, Identifier skinAsset) {
			this(skinPath, slim, cape, fetchedAt, skinAsset, "", "", "", "");
		}
		Profile withAsset(Identifier a) { return new Profile(skinPath, slim, cape, fetchedAt, a, hat, boots, back, pet); }
	}

	/** Косметика игрока: шапка, ботинки, спина, питомец (пустая строка — нет). */
	public record Cosmetic(String hat, String boots, String back, String pet) {
		public boolean isEmpty() { return hat.isEmpty() && boots.isEmpty() && back.isEmpty() && pet.isEmpty(); }
	}

	private static String nz(String s) { return s == null ? "" : s; }

	/** Мою косметику берём прямо из настроек (видно сразу), чужую — с сервера. */
	public static Cosmetic cosmeticsOf(String name) {
		if (!Config.INSTANCE.skin.enabled || name == null) return null;
		if (name.equalsIgnoreCase(username())) {
			var c = Config.INSTANCE.skin;
			return new Cosmetic(nz(c.hat), nz(c.boots), nz(c.back), nz(c.pet));
		}
		Profile p = cache.get(name.toLowerCase(Locale.ROOT));
		if (p == null) return null;
		return new Cosmetic(nz(p.hat()), nz(p.boots()), nz(p.back()), nz(p.pet()));
	}

	private static long cosmeticsDirtyAt = -1;

	/** Косметика поменялась в меню — отправим на сервер через секунду (чтобы не дёргать на каждый клик). */
	public static void cosmeticsChanged() {
		Config.save();
		cosmeticsDirtyAt = System.currentTimeMillis();
	}

	private static void syncCosmetics() {
		var c = Config.INSTANCE.skin;
		CompletableFuture.runAsync(() -> {
			try {
				JsonObject body = new JsonObject();
				body.addProperty("p_username", username().toLowerCase(Locale.ROOT));
				body.addProperty("p_token", token());
				body.addProperty("p_hat", nz(c.hat));
				body.addProperty("p_boots", nz(c.boots));
				body.addProperty("p_back", nz(c.back));
				body.addProperty("p_pet", nz(c.pet));
				HTTP.send(req(BASE_URL + "/rest/v1/rpc/v1n_set_cosmetics")
						.header("Content-Type", "application/json")
						.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			} catch (Exception ignored) {
			}
		});
	}

	private static final Map<String, Profile> cache = new ConcurrentHashMap<>();
	/** Для каких ников уже пробовали вернуть свой скин в этой игре. */
	private static final Map<String, Boolean> restoreTried = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> loading = new ConcurrentHashMap<>();
	private static int tickCounter;

	private SkinService() {}

	public static boolean configured() {
		return BASE_URL.startsWith("https://");
	}

	// ======================================================================== применение к игрокам

	/** Вызывается из миксина PlayerListEntry.getSkinTextures. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	public static SkinTextures apply(PlayerListEntry entry, SkinTextures original) {
		if (!Config.INSTANCE.skin.enabled || !configured()) return original;
		String name = entry.getProfile().name();
		if (name == null) return original;
		Profile p = cache.get(name.toLowerCase(Locale.ROOT));
		// свой скин: пока сервер не ответил (или нет сети) — берём сохранённый на компьютере
		if (name.equalsIgnoreCase(username()) && (p == null || p.skinAsset() == null)) {
			Identifier local = localSkinAsset();
			if (local != null) {
				String cape = CAPE_IDS[Math.floorMod(Config.INSTANCE.skin.cape, CAPE_IDS.length)];
				p = new Profile(p != null ? p.skinPath() : null, Config.INSTANCE.skin.slim,
						p != null && p.cape() != null && !p.cape().isEmpty() ? p.cape() : cape, 0, local);
			}
		}
		if (p == null) return original;
		Cosmetic cos = cosmeticsOf(name);
		boolean backWorn = cos != null && !cos.back().isEmpty();

		Optional body = p.skinAsset() != null ? Optional.of(new AssetInfo.TextureAssetInfo(p.skinAsset())) : Optional.empty();
		Optional cape = !backWorn && p.cape() != null && !p.cape().isEmpty()
				? Optional.of(new AssetInfo.TextureAssetInfo(Identifier.of("v1ntools", "capes/" + p.cape())))
				: Optional.empty();
		Optional model = p.skinAsset() != null ? Optional.of(p.slim() ? PlayerSkinType.SLIM : PlayerSkinType.WIDE) : Optional.empty();
		if (body.isEmpty() && cape.isEmpty()) return original;
		return original.withOverride(SkinTextures.SkinOverride.create(body, cape, Optional.empty(), model));
	}

	/** Раз в 2 секунды смотрим, нет ли новых игроков в табе, и спрашиваем сервер про них. */
	public static void tick(MinecraftClient mc) {
		if (!configured()) return;
		if (cosmeticsDirtyAt > 0 && System.currentTimeMillis() - cosmeticsDirtyAt > 1200) {
			cosmeticsDirtyAt = -1;
			syncCosmetics();
		}
		if (mc.getNetworkHandler() == null) return;
		if (++tickCounter % 40 != 0) return;
		long now = System.currentTimeMillis();
		List<String> ask = new ArrayList<>();
		for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
			String n = e.getProfile().name();
			if (n == null) continue;
			String key = n.toLowerCase(Locale.ROOT);
			Profile p = cache.get(key);
			long ttl = p != null && p.skinPath() == null && p.cape().isEmpty() ? 30_000 : 120_000;
			if ((p == null || now - p.fetchedAt() > ttl) && loading.putIfAbsent(key, true) == null) ask.add(key);
			if (ask.size() >= 40) break;
		}
		if (!ask.isEmpty()) fetchProfiles(mc, ask);
	}

	/** Забыть данные игрока (например, после смены своего скина), чтобы скачать заново. */
	public static void invalidate(String name) {
		cache.remove(name.toLowerCase(Locale.ROOT));
		loading.remove(name.toLowerCase(Locale.ROOT));
	}

	private static HttpRequest.Builder req(String url) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("apikey", ANON_KEY).header("Authorization", "Bearer " + ANON_KEY);
	}

	private static void fetchProfiles(MinecraftClient mc, List<String> names) {
		StringBuilder in = new StringBuilder();
		for (String n : names) {
			if (in.length() > 0) in.append(',');
			in.append('"').append(n.replace("\"", "")).append('"');
		}
		String url = BASE_URL + "/rest/v1/v1n_profiles?select=username,skin_path,slim,cape,hat,boots,back,pet&username=in.("
				+ URLEncoder.encode(in.toString(), StandardCharsets.UTF_8) + ")";
		HTTP.sendAsync(req(url).GET().build(), HttpResponse.BodyHandlers.ofString())
				.thenAccept(resp -> {
					long now = System.currentTimeMillis();
					if (resp.statusCode() != 200) {
						// сервер не ответил — спросим снова через пару секунд, «пусто» не запоминаем
						for (String n : names) loading.remove(n);
						return;
					}
					// у кого записи нет — запоминаем «пусто», чтобы не спрашивать каждую секунду
					for (String n : names) {
						cache.putIfAbsent(n, new Profile(null, false, "", now, null));
						loading.remove(n);
					}
					JsonArray arr = JsonParser.parseString(resp.body()).getAsJsonArray();
					for (var el : arr) {
						JsonObject o = el.getAsJsonObject();
						String n = o.get("username").getAsString();
						String path = o.has("skin_path") && !o.get("skin_path").isJsonNull() ? o.get("skin_path").getAsString() : null;
						boolean slim = o.has("slim") && !o.get("slim").isJsonNull() && o.get("slim").getAsBoolean();
						String cape = o.has("cape") && !o.get("cape").isJsonNull() ? o.get("cape").getAsString() : "";
						Profile old = cache.get(n);
						Identifier asset = old != null && path != null && path.equals(old.skinPath()) ? old.skinAsset() : null;
						cache.put(n, new Profile(path, slim, cape, now, asset,
								str(o, "hat"), str(o, "boots"), str(o, "back"), str(o, "pet")));
						if (path != null && asset == null) downloadSkin(mc, n, path);
					}
					restoreOwnSkin(names);
				})
				.exceptionally(ex -> {
					for (String n : names) loading.remove(n);
					return null;
				});
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	private static void downloadSkin(MinecraftClient mc, String name, String path) {
		String url = BASE_URL + "/storage/v1/object/public/" + BUCKET + "/" + path;
		HTTP.sendAsync(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),
						HttpResponse.BodyHandlers.ofByteArray())
				.thenAccept(resp -> {
					if (resp.statusCode() != 200) return;
					byte[] data = resp.body();
					mc.execute(() -> registerSkin(name, path, data));
				});
	}

	private static void registerSkin(String name, String path, byte[] png) {
		try {
			NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
			if (img.getWidth() != 64 || img.getHeight() != 64) { img.close(); return; }
			String key = path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
			Identifier asset = Identifier.of("v1ntools", "skins/" + key);
			Identifier texturePath = Identifier.of("v1ntools", "textures/skins/" + key + ".png");
			var tm = MinecraftClient.getInstance().getTextureManager();
			tm.registerTexture(texturePath, new NativeImageBackedTexture(() -> "v1nvisuals skin " + name, img));
			// на всякий случай и под коротким именем — игра может искать текстуру по любому из них
			NativeImage copy = new NativeImage(64, 64, false);
			copy.copyFrom(img);
			tm.registerTexture(asset, new NativeImageBackedTexture(() -> "v1nvisuals skin " + name, copy));
			Profile p = cache.get(name);
			if (p != null && path.equals(p.skinPath())) {
				cache.put(name, p.withAsset(asset));
			}
		} catch (Exception e) {
			V1nToolsClient.LOGGER.warn("Не удалось загрузить скин {}", name, e);
		}
	}

	private static Identifier localAsset;
	private static long localAssetMtime = -1;

	/** Свой последний скин с компьютера (config/v1nvisuals/my_skin.png) как текстура. */
	private static Identifier localSkinAsset() {
		try {
			Path f = localSkin();
			if (!Files.exists(f)) return null;
			long mt = Files.getLastModifiedTime(f).toMillis();
			if (localAsset != null && mt == localAssetMtime) return localAsset;
			NativeImage img = NativeImage.read(Files.newInputStream(f));
			if (img.getWidth() != 64 || img.getHeight() != 64) { img.close(); return null; }
			Identifier asset = Identifier.of("v1ntools", "skins/local_self");
			Identifier texturePath = Identifier.of("v1ntools", "textures/skins/local_self.png");
			var tm = MinecraftClient.getInstance().getTextureManager();
			NativeImage copy = new NativeImage(64, 64, false);
			copy.copyFrom(img);
			tm.registerTexture(texturePath, new NativeImageBackedTexture(() -> "v1nvisuals local skin", img));
			tm.registerTexture(asset, new NativeImageBackedTexture(() -> "v1nvisuals local skin", copy));
			localAsset = asset;
			localAssetMtime = mt;
			return asset;
		} catch (Exception e) {
			return null;
		}
	}

	/** При заходе в мир — сразу переспросить всех, у кого был «пустой» ответ. */
	public static void onJoin() {
		cache.entrySet().removeIf(e -> e.getValue().skinAsset() == null);
		loading.clear();
		tickCounter = 39;
	}

	// ======================================================================== скины для аватарок (друзья)

	private static final Map<String, Identifier> pathTextures = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> pathLoading = new ConcurrentHashMap<>();

	/** Текстура скина по пути на сервере (скачивается в фоне). null — ещё нет. */
	public static Identifier skinTextureByPath(String path) {
		if (path == null || path.isEmpty()) return null;
		Identifier id = pathTextures.get(path);
		if (id != null || pathLoading.putIfAbsent(path, true) != null) return id;
		String url = BASE_URL + "/storage/v1/object/public/" + BUCKET + "/" + path;
		HTTP.sendAsync(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),
						HttpResponse.BodyHandlers.ofByteArray())
				.thenAccept(resp -> {
					if (resp.statusCode() != 200) return;
					byte[] data = resp.body();
					MinecraftClient.getInstance().execute(() -> {
						try {
							NativeImage img = NativeImage.read(new ByteArrayInputStream(data));
							String key = path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
							Identifier tid = Identifier.of("v1ntools", "textures/avatars/" + key + ".png");
							MinecraftClient.getInstance().getTextureManager().registerTexture(tid, new NativeImageBackedTexture(() -> "v1n avatar " + key, img));
							pathTextures.put(path, tid);
						} catch (Exception ignored) {
						}
					});
				});
		return null;
	}

	// ======================================================================== свой скин сохраняется на компьютере

	private static Path localSkin() {
		return FabricLoader.getInstance().getConfigDir().resolve("v1nvisuals").resolve("my_skin.png");
	}

	/**
	 * Если на сервере у моего ника нет скина (новый ник, другой лаунчер, сбросилось),
	 * а на компьютере сохранён мой последний скин — тихо загружаем его заново.
	 */
	private static void restoreOwnSkin(List<String> asked) {
		String me = username().toLowerCase(Locale.ROOT);
		if (!asked.contains(me) || restoreTried.putIfAbsent(me, true) != null) return;
		Profile p = cache.get(me);
		boolean noSkin = p == null || p.skinPath() == null;
		Path local = localSkin();
		String cape = CAPE_IDS[Math.floorMod(Config.INSTANCE.skin.cape, CAPE_IDS.length)];
		boolean noCape = p == null || p.cape() == null || p.cape().isEmpty();
		var sc = Config.INSTANCE.skin;
		boolean cosDiff = p == null || !nz(sc.hat).equals(nz(p.hat())) || !nz(sc.boots).equals(nz(p.boots()))
				|| !nz(sc.back).equals(nz(p.back())) || !nz(sc.pet).equals(nz(p.pet()));
		if (cosDiff) syncCosmetics();
		if (noSkin && Files.exists(local)) {
			upload(local, Config.INSTANCE.skin.slim, cape);
		} else if (noCape && !cape.isEmpty()) {
			upload(null, Config.INSTANCE.skin.slim, cape);
		}
	}

	// ======================================================================== загрузка своего скина

	public static String username() {
		return MinecraftClient.getInstance().getSession().getUsername();
	}

	/** Секретный ключ этого компьютера для ника. Создаётся один раз. */
	public static String token() throws Exception {
		Path dir = FabricLoader.getInstance().getConfigDir().resolve("v1nvisuals");
		Path file = dir.resolve("token.txt");
		if (Files.exists(file)) return Files.readString(file).trim();
		Files.createDirectories(dir);
		byte[] b = new byte[24];
		new SecureRandom().nextBytes(b);
		String t = HexFormat.of().formatHex(b);
		Files.writeString(file, t);
		return t;
	}

	/** Проверка файла: настоящий PNG 64×64 и не больше 64 КБ. Возвращает текст ошибки или null. */
	public static String validate(Path file) {
		try {
			byte[] d = Files.readAllBytes(file);
			if (d.length > 65536) return "Файл больше 64 КБ";
			if (d.length < 24 || (d[0] & 0xFF) != 0x89 || d[1] != 'P' || d[2] != 'N' || d[3] != 'G') return "Это не PNG";
			int w = ((d[16] & 0xFF) << 24) | ((d[17] & 0xFF) << 16) | ((d[18] & 0xFF) << 8) | (d[19] & 0xFF);
			int h = ((d[20] & 0xFF) << 24) | ((d[21] & 0xFF) << 16) | ((d[22] & 0xFF) << 8) | (d[23] & 0xFF);
			if (w != 64 || h != 64) return "Нужен скин 64×64 (сейчас " + w + "×" + h + ")";
			return null;
		} catch (Exception e) {
			return "Не получилось прочитать файл";
		}
	}

	/**
	 * Загрузить скин (может быть null — тогда меняется только плащ/модель).
	 * Результат — текст для пользователя.
	 */
	public static CompletableFuture<String> upload(Path skinFile, boolean slim, String cape) {
		if (!configured()) return CompletableFuture.completedFuture("Сервер скинов ещё не настроен");
		return CompletableFuture.supplyAsync(() -> {
			try {
				String user = username().toLowerCase(Locale.ROOT);
				String path = null;
				if (skinFile != null) {
					String err = validate(skinFile);
					if (err != null) return err;
					path = user.replaceAll("[^a-z0-9_]", "_") + "-" + UUID.randomUUID() + ".png";
					HttpResponse<String> up = HTTP.send(req(BASE_URL + "/storage/v1/object/" + BUCKET + "/" + path)
									.header("Content-Type", "image/png")
									.POST(HttpRequest.BodyPublishers.ofByteArray(Files.readAllBytes(skinFile))).build(),
							HttpResponse.BodyHandlers.ofString());
					if (up.statusCode() / 100 != 2) return "Сервер не принял файл (" + up.statusCode() + ")";
				}
				JsonObject body = new JsonObject();
				body.addProperty("p_username", user);
				body.addProperty("p_token", token());
				if (path != null) body.addProperty("p_skin_path", path);
				else body.add("p_skin_path", com.google.gson.JsonNull.INSTANCE);
				body.addProperty("p_slim", slim);
				body.addProperty("p_cape", cape);
				HttpResponse<String> rpc = HTTP.send(req(BASE_URL + "/rest/v1/rpc/v1n_set_profile")
								.header("Content-Type", "application/json")
								.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
						HttpResponse.BodyHandlers.ofString());
				if (rpc.body().contains("nick_taken")) return "Этот ник уже занят другим игроком V1nVisuals";
				if (rpc.statusCode() / 100 != 2) return "Ошибка сервера (" + rpc.statusCode() + ")";
				if (path != null) {
					Config.INSTANCE.skin.uploadedPath = path;
					// запоминаем скин на компьютере, чтобы вернуть его при смене ника/лаунчера
					Path local = localSkin();
					if (!skinFile.toAbsolutePath().equals(local.toAbsolutePath())) {
						Files.createDirectories(local.getParent());
						Files.copy(skinFile, local, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
					}
				}
				Config.INSTANCE.skin.slim = slim;
				for (int i = 0; i < CAPE_IDS.length; i++) if (CAPE_IDS[i].equals(cape)) Config.INSTANCE.skin.cape = i;
				Config.save();
				invalidate(user);
				return "Готово! Игроки с V1nVisuals увидят изменения в течение минуты.";
			} catch (Exception e) {
				return "Нет связи с сервером скинов";
			}
		});
	}
}
