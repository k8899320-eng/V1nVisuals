package com.v1n41k.v1ntools.social;

import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.record.CleanShot;
import com.v1n41k.v1ntools.skin.SkinService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Приглашения в мир, скриншоты в чате и их загрузка. */
public final class Invites {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final String BUCKET = "v1n-shots";

	/** Картинки из чата: путь → текстура (и её размер). */
	public record Picture(Identifier id, int w, int h) {}
	private static final Map<String, Picture> pictures = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> loading = new ConcurrentHashMap<>();

	private Invites() {}

	public static String publicUrl(String path) {
		return SkinService.BASE_URL + "/storage/v1/object/public/" + BUCKET + "/" + path;
	}

	// ======================================================================== приглашение

	/** Адрес этого компьютера в домашней сети (для «Открыть для сети»). */
	static String lanAddress() {
		try {
			for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
				if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
				for (InetAddress a : Collections.list(ni.getInetAddresses())) {
					if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	/** Зайти по приглашению: выходим из текущего мира (если надо) и подключаемся. */
	public static void join(String address, String label) {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.execute(() -> {
			if (mc.world != null) mc.disconnectWithProgressScreen();
			ServerInfo info = new ServerInfo(label == null || label.isBlank() ? "Мир друга" : label, address, ServerInfo.ServerType.OTHER);
			ConnectScreen.connect(new TitleScreen(false), mc, ServerAddress.parse(address), info, false, null);
		});
	}

	// ======================================================================== скриншоты

	private static Path latestScreenshot() {
		Path dir = CleanShot.dir();
		if (!Files.isDirectory(dir)) return null;
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".png"))
					.max(Comparator.comparingLong(p -> p.toFile().lastModified())).orElse(null);
		} catch (Exception e) {
			return null;
		}
	}

	/** Сжать последний скриншот в JPEG (до 1280 px) и загрузить. В done: путь, null (нет скринов) или "!ошибка". */
	static void uploadLatestScreenshot(String me, Consumer<String> done) {
		Path shot = latestScreenshot();
		if (shot == null) { done.accept(null); return; }
		Thread t = new Thread(() -> {
			try {
				BufferedImage src = ImageIO.read(shot.toFile());
				int w = Math.min(1280, src.getWidth());
				int h = Math.round(src.getHeight() * (w / (float) src.getWidth()));
				BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
				Graphics2D g = img.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(src, 0, 0, w, h, null);
				g.dispose();
				byte[] jpg = jpeg(img, 0.82f);
				if (jpg.length > 2_000_000) jpg = jpeg(img, 0.6f);
				String path = me.replaceAll("[^a-z0-9_]", "_") + "-" + UUID.randomUUID() + ".jpg";
				HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(SkinService.BASE_URL + "/storage/v1/object/" + BUCKET + "/" + path))
						.timeout(Duration.ofSeconds(30))
						.header("apikey", SkinService.ANON_KEY).header("Authorization", "Bearer " + SkinService.ANON_KEY)
						.header("Content-Type", "image/jpeg")
						.POST(HttpRequest.BodyPublishers.ofByteArray(jpg)).build(), HttpResponse.BodyHandlers.ofString());
				done.accept(r.statusCode() / 100 == 2 ? path : "!Сервер не принял скриншот (" + r.statusCode() + ")");
			} catch (Exception e) {
				V1nToolsClient.LOGGER.warn("V1nVisuals: скриншот не отправлен", e);
				done.accept("!Не получилось отправить скриншот");
			}
		}, "V1nVisuals shot upload");
		t.setDaemon(true);
		t.start();
	}

	private static byte[] jpeg(BufferedImage img, float quality) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
		try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
			w.setOutput(ios);
			ImageWriteParam p = w.getDefaultWriteParam();
			p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			p.setCompressionQuality(quality);
			w.write(null, new IIOImage(img, null, null), p);
		} finally {
			w.dispose();
		}
		return out.toByteArray();
	}

	/** Картинка для показа в чате (скачивается в фоне при первом запросе). */
	public static Picture picture(String path) {
		Picture p = pictures.get(path);
		if (p != null || loading.putIfAbsent(path, true) != null) return p;
		Thread t = new Thread(() -> {
			try {
				HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(publicUrl(path))).timeout(Duration.ofSeconds(20)).GET().build(),
						HttpResponse.BodyHandlers.ofByteArray());
				if (r.statusCode() != 200) return;
				BufferedImage src = ImageIO.read(new ByteArrayInputStream(r.body()));
				// уменьшаем для чата и перекодируем в PNG — его игра читает точно
				int w = Math.min(320, src.getWidth());
				int h = Math.round(src.getHeight() * (w / (float) src.getWidth()));
				BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
				Graphics2D g = small.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(src, 0, 0, w, h, null);
				g.dispose();
				ByteArrayOutputStream png = new ByteArrayOutputStream();
				ImageIO.write(small, "png", png);
				byte[] bytes = png.toByteArray();
				MinecraftClient.getInstance().execute(() -> {
					try {
						NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes));
						String key = path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
						Identifier id = Identifier.of("v1ntools", "textures/chat/" + key + ".png");
						MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "v1n chat " + key, img));
						pictures.put(path, new Picture(id, w, h));
					} catch (Exception e) {
						V1nToolsClient.LOGGER.warn("V1nVisuals: картинка из чата", e);
					}
				});
			} catch (Exception ignored) {
			}
		}, "V1nVisuals shot download");
		t.setDaemon(true);
		t.start();
		return null;
	}
}
