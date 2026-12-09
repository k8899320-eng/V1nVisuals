package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Бэкап мира одной кнопкой (только одиночная игра). Сохраняет мир и пакует его в zip
 * в папку .minecraft/backups/V1nVisuals. Можно включить автобэкап по таймеру.
 */
public class BackupModule extends Module {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private final List<Setting> settings;
	private final AtomicBoolean running = new AtomicBoolean();
	private long lastAuto = System.currentTimeMillis();

	public BackupModule() {
		super("Бэкап мира", "Копия мира одной кнопкой", Category.UTIL);
		settings = List.of(
				new Setting.Action("Сделать бэкап сейчас", () -> running.get() ? "Делаю бэкап…" : "Сделать бэкап сейчас",
						() -> !running.get() && MinecraftClient.getInstance().isIntegratedServerRunning(), () -> backup(false)),
				new Setting.Toggle("Автобэкап", () -> c().auto, v -> c().auto = v),
				new Setting.Slider("Автобэкап каждые", 10, 120, 5, () -> c().autoMinutes, v -> c().autoMinutes = v, v -> v + " мин"),
				new Setting.Slider("Хранить последних", 1, 20, 1, () -> c().keep, v -> c().keep = v, v -> v + " шт."),
				new Setting.Action("Открыть папку бэкапов", null, () -> true,
						() -> Util.getOperatingSystem().open(backupDir(MinecraftClient.getInstance())))
		);
	}

	private static Config.BackupSettings c() { return Config.INSTANCE.backup; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Работает в одиночной игре.", "Бэкапы: .minecraft/backups/V1nVisuals");
	}

	private static Path backupDir(MinecraftClient mc) {
		Path dir = mc.runDirectory.toPath().resolve("backups").resolve("V1nVisuals");
		try { Files.createDirectories(dir); } catch (IOException ignored) {}
		return dir;
	}

	@Override
	public void tick(MinecraftClient mc) {
		if (!isEnabled() || !c().auto || !mc.isIntegratedServerRunning()) {
			lastAuto = System.currentTimeMillis();
			return;
		}
		if (System.currentTimeMillis() - lastAuto >= c().autoMinutes * 60_000L) {
			lastAuto = System.currentTimeMillis();
			backup(true);
		}
	}

	private static void say(MinecraftClient mc, String msg, Formatting color) {
		mc.execute(() -> {
			if (mc.inGameHud != null) mc.inGameHud.getChatHud().addMessage(Text.literal("[Бэкап] " + msg).formatted(color));
		});
	}

	public void backup(boolean auto) {
		MinecraftClient mc = MinecraftClient.getInstance();
		IntegratedServer server = mc.getServer();
		if (server == null) { say(mc, "Бэкап работает только в одиночной игре", Formatting.RED); return; }
		if (!running.compareAndSet(false, true)) return;
		if (mc.currentScreen != null && !auto) mc.setScreen(null);
		say(mc, auto ? "Автобэкап…" : "Сохраняю мир и делаю бэкап…", Formatting.GRAY);

		Path world = server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize();
		Path out = backupDir(mc);
		String worldName = world.getFileName().toString();
		int keep = c().keep;

		// сначала мир сохраняется на потоке сервера, потом архивируется в фоне
		server.submit(() -> server.saveAll(true, true, true)).thenRunAsync(() -> {
			Path zip = out.resolve(worldName + "_" + LocalDateTime.now().format(STAMP) + ".zip");
			try {
				zipFolder(world, zip);
				cleanup(out, worldName, keep);
				long mb = Files.size(zip) / (1024 * 1024);
				say(mc, "Готово: " + zip.getFileName() + " (" + mb + " МБ)", Formatting.GREEN);
			} catch (Exception e) {
				say(mc, "Не получилось: " + e.getMessage(), Formatting.RED);
			} finally {
				running.set(false);
			}
		}, r -> Util.getIoWorkerExecutor().execute(r));
	}

	private static void zipFolder(Path src, Path zip) throws IOException {
		try (OutputStream os = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(os);
			 Stream<Path> files = Files.walk(src)) {
			for (Path p : (Iterable<Path>) files::iterator) {
				if (Files.isDirectory(p) || p.getFileName().toString().equals("session.lock")) continue;
				String name = src.getFileName() + "/" + src.relativize(p).toString().replace('\\', '/');
				try {
					zos.putNextEntry(new ZipEntry(name));
					Files.copy(p, zos);
					zos.closeEntry();
				} catch (IOException ignored) {
					// файл мог быть занят игрой — пропускаем его
				}
			}
		}
	}

	private static void cleanup(Path dir, String worldName, int keep) throws IOException {
		try (Stream<Path> s = Files.list(dir)) {
			List<Path> old = s.filter(p -> p.getFileName().toString().startsWith(worldName + "_") && p.toString().endsWith(".zip"))
					.sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
					.toList();
			for (int i = keep; i < old.size(); i++) Files.deleteIfExists(old.get(i));
		}
	}
}
