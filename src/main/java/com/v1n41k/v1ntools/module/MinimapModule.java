package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.death.DeathRecord;
import com.v1n41k.v1ntools.death.DeathTracker;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * Мини-карта, написанная с нуля.
 *
 * Как работает и почему не тормозит:
 * - Карта хранится в одной текстуре 512×512, 1 пиксель = 1 блок.
 *   Блок (x, z) всегда лежит в пикселе (x mod 512, z mod 512) — «кольцевой буфер»,
 *   поэтому при ходьбе ничего не надо сдвигать и перерисовывать целиком.
 * - Каждый тик пересчитывается только несколько строк вокруг игрока;
 *   полный проход области 512×512 занимает около секунды.
 * - Рисуется одной-четырьмя текстурными плашками, а не тысячами прямоугольников.
 */
public class MinimapModule extends Module {
	private static final int TEX = 512;
	private static final Identifier TEX_ID = Identifier.of("v1ntools", "minimap");
	private static final Identifier ARROW = Identifier.of("v1ntools", "textures/gui/minimap_arrow.png");
	private static final Identifier DOT = Identifier.of("v1ntools", "textures/gui/minimap_dot.png");
	private static final int UNKNOWN = 0xFF0E0E12;
	private static final int ROWS_SURFACE = 10;
	private static final int ROWS_CAVE = 4;

	private final List<Setting> settings;

	private NativeImageBackedTexture texture;
	private NativeImage image;
	private boolean dirty;
	private long lastUpload;

	private ClientWorld lastWorld;
	private int scanRow = 0;
	private int scanCenterX, scanCenterZ;
	private final int[] prevRowHeight = new int[TEX];
	private final BlockPos.Mutable pos = new BlockPos.Mutable();

	private Text biomeText = Text.empty();
	private int biomeTimer;

	public MinimapModule() {
		super("Мини-карта", "Карта местности в углу экрана", Category.HUD);
		settings = List.of(
				new Setting.Slider("Размер", 48, 160, 8, () -> c().size, v -> c().size = v, v -> v + " px"),
				new Setting.Slider("Приближение", 1, 4, 1, () -> c().zoom, v -> c().zoom = v, v -> "x" + v),
				new Setting.Toggle("Вращать карту", () -> c().rotate, v -> c().rotate = v),
				new Setting.Toggle("Координаты", () -> c().coords, v -> c().coords = v),
				new Setting.Toggle("Биом", () -> c().biome, v -> c().biome = v),
				new Setting.Toggle("Игроки на карте", () -> c().players, v -> c().players = v),
				new Setting.Toggle("Мобы на карте", () -> c().mobs, v -> c().mobs = v),
				new Setting.Toggle("Подписи имён", () -> c().names, v -> c().names = v),
				new Setting.Toggle("Слева сверху", () -> c().left, v -> c().left = v)
		);
	}

	private static Config.MinimapSettings c() { return Config.INSTANCE.minimap; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	/** Сколько места мини-карта занимает слева сверху (чтобы панель смерти встала под неё). */
	public int leftTopOccupied() {
		if (!isEnabled() || !c().left) return 0;
		return c().size + 6 + (c().coords ? 12 : 0) + (c().biome ? 11 : 0) + 4;
	}

	// ------------------------------------------------------------------ сканирование мира

	private void ensureTexture(MinecraftClient mc) {
		if (texture != null) return;
		texture = new NativeImageBackedTexture(() -> "v1ntools minimap", TEX, TEX, false);
		image = texture.getImage();
		clear();
		mc.getTextureManager().registerTexture(TEX_ID, texture);
	}

	private void clear() {
		if (image == null) return;
		for (int y = 0; y < TEX; y++)
			for (int x = 0; x < TEX; x++)
				image.setColorArgb(x, y, UNKNOWN);
		dirty = true;
		scanRow = 0;
	}

	@Override
	public void tick(MinecraftClient mc) {
		ClientWorld world = mc.world;
		ClientPlayerEntity p = mc.player;
		boolean mapOpen = mc.currentScreen instanceof com.v1n41k.v1ntools.waypoint.WorldMapScreen;
		if ((!isEnabled() && !mapOpen) || world == null || p == null) return;
		ensureTexture(mc);

		if (world != lastWorld) {
			lastWorld = world;
			clear();
		}

		boolean cave = isCaveDimension(world);
		int rows = cave ? ROWS_CAVE : ROWS_SURFACE;
		int playerY = MathHelper.floor(p.getY());

		for (int r = 0; r < rows; r++) {
			if (scanRow == 0) {
				scanCenterX = MathHelper.floor(p.getX());
				scanCenterZ = MathHelper.floor(p.getZ());
			}
			int z = scanCenterZ - TEX / 2 + scanRow;
			int x0 = scanCenterX - TEX / 2;
			boolean firstRow = scanRow == 0;
			for (int col = 0; col < TEX; col++) {
				int x = x0 + col;
				int northH = firstRow ? surfaceY(world, x, z - 1, cave, playerY) : prevRowHeight[col];
				int[] out = sample(world, x, z, cave, playerY, northH);
				prevRowHeight[col] = out[1];
				image.setColorArgb(Math.floorMod(x, TEX), Math.floorMod(z, TEX), out[0]);
			}
			scanRow = (scanRow + 1) % TEX;
		}
		dirty = true;

		if (--biomeTimer <= 0) {
			biomeTimer = 20;
			biomeText = world.getBiome(p.getBlockPos()).getKey()
					.<Text>map(k -> Text.translatable(k.getValue().toTranslationKey("biome")))
					.orElse(Text.empty());
		}
	}

	private static boolean isCaveDimension(ClientWorld world) {
		return world.getRegistryKey().getValue().toString().equals("minecraft:the_nether");
	}

	/** Высота «пола» в колонке. Для Незера — первый пол ниже игрока, а не потолок. */
	private int surfaceY(ClientWorld world, int x, int z, boolean cave, int playerY) {
		if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) return Integer.MIN_VALUE;
		if (!cave) return world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;

		int y = Math.min(playerY + 1, world.getTopYInclusive());
		int bottom = Math.max(world.getBottomY(), playerY - 64);
		pos.set(x, y, z);
		// если стоим «в потолке» — опускаемся до воздуха
		while (y > bottom && !world.getBlockState(pos.set(x, y, z)).isAir()) y--;
		// потом до первого твёрдого блока
		while (y > bottom && world.getBlockState(pos.set(x, y, z)).isAir()) y--;
		return y;
	}

	/** Возвращает {цвет ARGB, высота}. */
	private int[] sample(ClientWorld world, int x, int z, boolean cave, int playerY, int northH) {
		int y = surfaceY(world, x, z, cave, playerY);
		if (y == Integer.MIN_VALUE || y < world.getBottomY()) return new int[]{UNKNOWN, Integer.MIN_VALUE};

		BlockState state = world.getBlockState(pos.set(x, y, z));
		MapColor mc = state.getMapColor(world, pos);
		int guard = 0;
		while (mc == MapColor.CLEAR && y > world.getBottomY() && guard++ < 8) {
			y--;
			state = world.getBlockState(pos.set(x, y, z));
			mc = state.getMapColor(world, pos);
		}

		int rgb = mc.color;
		float shade;
		if (!state.getFluidState().isEmpty()) {
			// вода: чем глубже, тем темнее
			int depth = 0;
			while (depth < 12 && y - depth - 1 > world.getBottomY()
					&& !world.getBlockState(pos.set(x, y - depth - 1, z)).getFluidState().isEmpty()) depth++;
			shade = 1.0f - Math.min(depth, 10) * 0.045f;
		} else if (northH == Integer.MIN_VALUE || y == northH) {
			shade = 0.86f;
		} else {
			shade = y > northH ? 1.0f : 0.71f;
		}
		int r = (int) (((rgb >> 16) & 0xFF) * shade);
		int g = (int) (((rgb >> 8) & 0xFF) * shade);
		int b = (int) ((rgb & 0xFF) * shade);
		return new int[]{0xFF000000 | (r << 16) | (g << 8) | b, y};
	}

	// ------------------------------------------------------------------ отрисовка

	public void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientPlayerEntity p = mc.player;
		if (!isEnabled() || p == null || mc.world == null || texture == null || mc.options.hudHidden) return;

		// заливаем картинку в видеокарту не чаще 5 раз в секунду — это заметно дешевле
		long now = System.currentTimeMillis();
		if (dirty && now - lastUpload > 200) {
			texture.upload();
			dirty = false;
			lastUpload = now;
		}

		Config.MinimapSettings cfg = c();
		int S = cfg.size;
		int sw = ctx.getScaledWindowWidth();
		int x0 = cfg.left ? 6 : sw - S - 6;
		int y0 = 6;
		if (!cfg.left && !p.getStatusEffects().isEmpty()) y0 += 50;

		// Масштаб в «экранных пикселях на блок», независимо от размера интерфейса:
		// приближение x1 = 1 настоящий пиксель на блок — мелко и чётко, без «лесенки».
		float gui = Math.max(1, mc.getWindow().getScaleFactor());
		float zoom = Math.max(1, Math.min(4, cfg.zoom)) / gui;
		float maxHalf = (TEX - 8) / 2f;
		float coverage = cfg.rotate ? 1.45f : 1f;
		zoom = Math.max(zoom, (S / 2f) * coverage / (maxHalf - 2));

		float pd = tick.getTickProgress(false);
		double px = MathHelper.lerp(pd, p.lastX, p.getX());
		double pz = MathHelper.lerp(pd, p.lastZ, p.getZ());
		float yaw = p.getYaw(pd);
		float theta = cfg.rotate ? (float) Math.toRadians(-(yaw + 180f)) : 0f;

		// рамка
		Render2D.rect(ctx, x0 - 3, y0 - 3, S + 6, S + 6, 4, 0x40FFFFFF);
		Render2D.rect(ctx, x0 - 2, y0 - 2, S + 4, S + 4, 3, 0xFF0D0D11);

		float cx = x0 + S / 2f, cy = y0 + S / 2f;
		float half = (S / 2f) / zoom * coverage + 2;
		int wx0 = MathHelper.floor(px - half), wz0 = MathHelper.floor(pz - half);
		int span = Math.min(TEX - 2, MathHelper.ceil(half * 2) + 2);

		ctx.enableScissor(x0, y0, x0 + S, y0 + S);
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(cx, cy);
		m.rotate(theta);
		m.scale(zoom, zoom);
		m.translate((float) (wx0 - px), (float) (wz0 - pz));
		drawWrapped(ctx, wx0, wz0, span);
		m.popMatrix();

		TextRenderer tr = mc.textRenderer;

		// мобы и игроки: маленькие точки, подписи только у ближайших, чтобы не было каши
		if (cfg.players || cfg.mobs) {
			java.util.List<Object[]> shown = new java.util.ArrayList<>();
			for (Entity e : mc.world.getEntities()) {
				if (e == p || !(e instanceof LivingEntity) || e.isInvisible()) continue;
				boolean isPlayer = e instanceof PlayerEntity;
				if (isPlayer ? !cfg.players : !cfg.mobs) continue;
				double ex = MathHelper.lerp(pd, e.lastX, e.getX()) - px;
				double ez = MathHelper.lerp(pd, e.lastZ, e.getZ()) - pz;
				float[] s = toScreen(ex, ez, theta, zoom);
				if (Math.abs(s[0]) > S / 2f - 2 || Math.abs(s[1]) > S / 2f - 2) continue;
				shown.add(new Object[]{e, s, ex * ex + ez * ez});
			}
			shown.sort((a, b) -> Double.compare((double) a[2], (double) b[2]));
			int labels = 0;
			for (Object[] o : shown) {
				Entity e = (Entity) o[0];
				float[] s = (float[]) o[1];
				boolean isPlayer = e instanceof PlayerEntity;
				float ix = cx + s[0], iy = cy + s[1];
				int labelColor;
				if (isPlayer && drawHead(ctx, mc, e, ix, iy)) {
					labelColor = 0xFFFFFFFF;
				} else {
					int col = isPlayer ? 0xFFFFFFFF : e instanceof Monster ? 0xFFEB5757 : 0xFF7BD389;
					icon(ctx, DOT, ix, iy, 16, 3.5f, col);
					labelColor = col;
				}
				if (cfg.names && labels < (isPlayer ? 8 : 4)) {
					labels++;
					m.pushMatrix();
					m.translate(ix, iy + 2.5f);
					m.scale(0.33f, 0.33f);
					Text name = e.getName();
					ctx.drawTextWithShadow(tr, name, -tr.getWidth(name) / 2, 0, labelColor);
					m.popMatrix();
				}
			}
		}

		// место смерти
		DeathRecord death = DeathTracker.last();
		if (death != null && mc.world.getRegistryKey().getValue().toString().equals(death.dimension())) {
			float[] s = toScreen(death.x() + 0.5 - px, death.z() + 0.5 - pz, theta, zoom);
			float lim = S / 2f - 4;
			s[0] = Math.max(-lim, Math.min(lim, s[0]));
			s[1] = Math.max(-lim, Math.min(lim, s[1]));
			int ix = Math.round(cx + s[0]), iy = Math.round(cy + s[1]);
			int col = DeathTracker.isMarkActive() ? 0xFFEB5757 : 0xFFB04848;
			icon(ctx, DOT, ix, iy, 16, 5f, col);
		}

		// метки
		if (Modules.WAYPOINTS.showOnMinimap()) {
			for (var w : Modules.WAYPOINTS.visibleHere(mc)) {
				float[] s = toScreen(w.x + 0.5 - px, w.z + 0.5 - pz, theta, zoom);
				float lim = S / 2f - 3;
				s[0] = Math.max(-lim, Math.min(lim, s[0]));
				s[1] = Math.max(-lim, Math.min(lim, s[1]));
				icon(ctx, DOT, cx + s[0], cy + s[1], 16, 5f, w.color);
			}
		}

		ctx.disableScissor();

		// стрелка игрока
		m.pushMatrix();
		m.translate(cx, cy);
		m.rotate(cfg.rotate ? 0f : (float) Math.toRadians(yaw + 180f));
		icon(ctx, ARROW, 0, 0, 32, 7.5f, 0xFFFFFFFF);
		m.popMatrix();

		// стороны света
		String[] names = {"С", "В", "Ю", "З"};
		double[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
		for (int i = 0; i < 4; i++) {
			float[] s = toScreen(dirs[i][0], dirs[i][1], theta, 1);
			float r = S / 2f - 3.5f;
			float lx = cx + s[0] * r, ly = cy + s[1] * r;
			int col = i == 0 ? 0xFFEB5757 : 0xFFD8D8E0;
			m.pushMatrix();
			m.translate(lx, ly);
			m.scale(0.55f, 0.55f);
			ctx.drawTextWithShadow(tr, names[i], -tr.getWidth(names[i]) / 2, -4, col);
			m.popMatrix();
		}

		// подписи
		int ty = y0 + S + 5;
		if (cfg.coords) {
			BlockPos bp = p.getBlockPos();
			String t = bp.getX() + ", " + bp.getY() + ", " + bp.getZ();
			label(ctx, tr, Text.literal(t), x0 + S / 2, ty, 0xFFF1F1F4);
			ty += 12;
		}
		if (cfg.biome) {
			label(ctx, tr, biomeText, x0 + S / 2, ty, 0xFF8C8C9A);
		}
	}

	/** Сколько блоков вокруг игрока сейчас есть в карте (для карты мира). */
	public int coverage() { return TEX - 8; }

	/**
	 * Нарисовать карту в прямоугольнике (для полноэкранной карты мира).
	 * centerX/Z — какая точка мира в центре, scale — экранных пикселей на блок.
	 */
	public void drawMapRect(DrawContext ctx, double centerX, double centerZ, int x0, int y0, int w, int h, float scale) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ensureTexture(mc);
		if (dirty) { texture.upload(); dirty = false; }
		float halfW = w / 2f / scale + 2, halfH = h / 2f / scale + 2;
		int wx0 = MathHelper.floor(centerX - halfW), wz0 = MathHelper.floor(centerZ - halfH);
		int spanX = Math.min(TEX - 2, MathHelper.ceil(halfW * 2) + 2);
		int spanZ = Math.min(TEX - 2, MathHelper.ceil(halfH * 2) + 2);
		int span = Math.max(spanX, spanZ);
		ctx.enableScissor(x0, y0, x0 + w, y0 + h);
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x0 + w / 2f, y0 + h / 2f);
		m.scale(scale, scale);
		m.translate((float) (wx0 - centerX), (float) (wz0 - centerZ));
		drawWrapped(ctx, wx0, wz0, Math.min(span, TEX - 2));
		m.popMatrix();
		ctx.disableScissor();
	}

	/** Иконка-точка (для карты мира). */
	public static void dot(DrawContext ctx, float x, float y, float size, int color) {
		icon(ctx, DOT, x, y, 16, size, color);
	}

	/** Стрелка игрока (для карты мира), yaw — куда смотрит. */
	public static void arrow(DrawContext ctx, float x, float y, float yaw, float size) {
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.rotate((float) Math.toRadians(yaw + 180f));
		icon(ctx, ARROW, 0, 0, 32, size, 0xFFFFFFFF);
		m.popMatrix();
	}

	private static void label(DrawContext ctx, TextRenderer tr, Text t, int centerX, int y, int color) {
		int w = tr.getWidth(t);
		Render2D.rect(ctx, centerX - w / 2f - 4, y - 2, w + 8, 11, 3, 0x90101014);
		ctx.drawTextWithShadow(tr, t, centerX - w / 2, y, color);
	}

	/** Мировое смещение → смещение на экране с учётом поворота и зума. */
	private static float[] toScreen(double dx, double dz, float theta, float zoom) {
		double cos = Math.cos(theta), sin = Math.sin(theta);
		return new float[]{(float) ((dx * cos - dz * sin) * zoom), (float) ((dx * sin + dz * cos) * zoom)};
	}

	/** Рисует квадрат span×span из кольцевой текстуры, разбивая на куски на стыках. */
	private void drawWrapped(DrawContext ctx, int wx0, int wz0, int span) {
		int u0 = Math.floorMod(wx0, TEX), v0 = Math.floorMod(wz0, TEX);
		int w1 = Math.min(span, TEX - u0), h1 = Math.min(span, TEX - v0);
		int w2 = span - w1, h2 = span - h1;
		blit(ctx, 0, 0, u0, v0, w1, h1);
		if (w2 > 0) blit(ctx, w1, 0, 0, v0, w2, h1);
		if (h2 > 0) blit(ctx, 0, h1, u0, 0, w1, h2);
		if (w2 > 0 && h2 > 0) blit(ctx, w1, h1, 0, 0, w2, h2);
	}

	private static void blit(DrawContext ctx, int x, int y, int u, int v, int w, int h) {
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX_ID, x, y, u, v, w, h, TEX, TEX);
	}

	/** Гладкая иконка из текстуры size×size, нарисованная размером drawSize с центром в (x, y). */
	private static void icon(DrawContext ctx, Identifier tex, float x, float y, int size, float drawSize, int color) {
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		float k = drawSize / size;
		m.scale(k, k);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, -size / 2, -size / 2, 0, 0, size, size, size, size, color);
		m.popMatrix();
	}

	/** Голова игрока со скином. false — если скин не найден (тогда рисуется точка). */
	private static boolean drawHead(DrawContext ctx, MinecraftClient mc, Entity e, float x, float y) {
		if (mc.getNetworkHandler() == null) return false;
		PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(e.getUuid());
		if (entry == null) return false;
		Matrix3x2fStack m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(0.6f, 0.6f);
		ctx.fill(-5, -5, 5, 5, 0xFF0D0D11);
		PlayerSkinDrawer.draw(ctx, entry.getSkinTextures(), -4, -4, 8);
		m.popMatrix();
		return true;
	}
}
