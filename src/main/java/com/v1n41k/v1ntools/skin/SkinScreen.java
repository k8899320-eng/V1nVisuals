package com.v1n41k.v1ntools.skin;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.cosmetic.Cosmetics;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Меню «Скины и косметика»: выбрать скин с Minecraft Inside, плащ, модель рук. */
public class SkinScreen extends Screen {
	private static final int ACCENT = 0xFFF2A541, TEXT = 0xFFF3EDE4, DIM = 0xFF9C8F82;
	private static final int BG = 0xF2181412, LINE = 0xFF3A322B, BOX = 0xFF201B17, HOVER = 0xFF2B241E;
	private static final int PW = 150, PH = 312;
	private float spin = 20f;
	private boolean spinning;
	private int pvX, pvY;
	private static final int W = 300, BTN_H = 22;
	private static final String INSIDE_URL = "https://minecraft-inside.ru/skins/";

	private final Screen parent;
	private Path chosen;
	private String status = "";
	private int statusColor = DIM;
	private boolean busy;
	private int mouseX, mouseY;

	private record Btn(String label, int x, int y, int w, Runnable action, boolean enabled, Runnable alt) {
		Btn(String label, int x, int y, int w, Runnable action, boolean enabled) { this(label, x, y, w, action, enabled, null); }
	}
	private final List<Btn> buttons = new ArrayList<>();

	public SkinScreen(Screen parent) {
		super(Text.literal("Скины и косметика"));
		this.parent = parent;
	}

	private Config.SkinSettings c() { return Config.INSTANCE.skin; }

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		// на маленьком окне всё окошко уменьшается целиком, чтобы ничего не обрезалось
		float fit = Math.min(1f, Math.min((height - 16) / 344f, (width - 16) / (float) (W + 28 + PW + 10)));
		float cxw = width / 2f, cyw = height / 2f;
		mouseX = Math.round(cxw + (mx - cxw) / fit);
		mouseY = Math.round(cyw + (my - cyw) / fit);
		mx = mouseX;
		my = mouseY;
		var pose = ctx.getMatrices();
		pose.pushMatrix();
		pose.translate(cxw, cyw);
		pose.scale(fit, fit);
		pose.translate(-cxw, -cyw);
		int x = (width - W - PW - 10) / 2, y = Math.round(cyw - 170 + 14);
		ctx.fill(x - 14, y - 14, x + W + 14 + PW + 10, y + 326, BG);
		frame(ctx, x - 14, y - 14, W + 28 + PW + 10, 340, LINE);
		// окно предпросмотра справа
		pvX = x + W + 14;
		pvY = y - 4;
		ctx.fill(pvX, pvY, pvX + PW, pvY + PH, BOX);
		frame(ctx, pvX, pvY, PW, PH, LINE);
		String hint = client.player == null ? "Зайди в мир, чтобы" : "Зажми и тяни мышью,";
		String hint2 = client.player == null ? "увидеть себя" : "чтобы покрутить";
		ctx.drawText(textRenderer, hint, pvX + (PW - textRenderer.getWidth(hint)) / 2, pvY + PH - 24, DIM, false);
		ctx.drawText(textRenderer, hint2, pvX + (PW - textRenderer.getWidth(hint2)) / 2, pvY + PH - 13, DIM, false);

		ctx.drawText(textRenderer, "Скины и косметика", x, y, TEXT, false);
		ctx.drawText(textRenderer, "Ник: " + SkinService.username() + "  ·  видят игроки с V1nVisuals", x, y + 12, DIM, false);

		buttons.clear();
		int by = y + 32;
		buttons.add(new Btn("1. Открыть Minecraft Inside (скачать скин)", x, by, W,
				() -> Util.getOperatingSystem().open(INSIDE_URL), true));
		by += BTN_H + 6;
		buttons.add(new Btn("2. Выбрать файл скина…", x, by, W / 2 - 3, this::pickFile, !busy));
		buttons.add(new Btn("Последний скачанный", x + W / 2 + 3, by, W / 2 - 3, this::pickLatest, !busy));
		by += BTN_H + 4;
		String file = chosen == null ? "Файл не выбран" : chosen.getFileName().toString();
		ctx.drawText(textRenderer, textRenderer.trimToWidth(file, W), x, by + 2, chosen == null ? DIM : TEXT, false);
		by += 16;

		buttons.add(new Btn("Модель: " + (c().slim ? "тонкие руки (Alex)" : "обычные руки (Steve)"), x, by, W,
				() -> { c().slim = !c().slim; Config.save(); }, true));
		by += BTN_H + 6;
		int ci = Math.floorMod(c().cape, SkinService.CAPE_IDS.length);
		String capeLabel = "Плащ: ‹ " + SkinService.CAPE_NAMES[ci] + " ›" + (c().back != null && !c().back.isEmpty() && ci != 0 ? " (скрыт под спиной)" : "");
		buttons.add(new Btn(capeLabel, x, by, W,
				() -> { c().cape = (c().cape + 1) % SkinService.CAPE_IDS.length; Config.save(); }, true,
				() -> { c().cape = Math.floorMod(c().cape - 1, SkinService.CAPE_IDS.length); Config.save(); }));
		by += BTN_H + 6;
		cosBtn("Шапка", Cosmetics.HATS, () -> c().hat, v -> c().hat = v, x, by);
		cosBtn("Ботинки", Cosmetics.BOOTS, () -> c().boots, v -> c().boots = v, x + W / 2 + 3, by);
		by += BTN_H + 4;
		cosBtn("Спина", Cosmetics.BACKS, () -> c().back, v -> c().back = v, x, by);
		cosBtn("Питомец", Cosmetics.PETS, () -> c().pet, v -> c().pet = v, x + W / 2 + 3, by);
		by += BTN_H + 3;
		ctx.drawText(textRenderer, "ПКМ — листать назад. Посмотреть: F5 или инвентарь (E)", x, by, DIM, false);
		by += 13;
		buttons.add(new Btn(c().enabled ? "Показывать скины V1nVisuals: вкл" : "Показывать скины V1nVisuals: выкл", x, by, W,
				() -> { c().enabled = !c().enabled; Config.save(); }, true));
		by += BTN_H + 10;
		buttons.add(new Btn(busy ? "Загружаю…" : "3. Сохранить", x, by, W / 2 - 3, this::save, !busy));
		buttons.add(new Btn("Назад", x + W / 2 + 3, by, W / 2 - 3, this::close, true));
		by += BTN_H + 8;

		for (Btn b : buttons) {
			boolean hover = b.enabled() && Render2D.inside(mx, my, b.x(), b.y(), b.w(), BTN_H);
			boolean main = b.label().startsWith("3.");
			ctx.fill(b.x(), b.y(), b.x() + b.w(), b.y() + BTN_H, hover ? HOVER : BOX);
			frame(ctx, b.x(), b.y(), b.w(), BTN_H, main ? ACCENT : hover ? 0xFF8C5A1E : LINE);
			int tw = textRenderer.getWidth(b.label());
			ctx.drawText(textRenderer, b.label(), b.x() + (b.w() - tw) / 2, b.y() + 7, b.enabled() ? TEXT : DIM, false);
		}
		for (String line : wrap(status, W)) {
			ctx.drawText(textRenderer, line, x, by, statusColor, false);
			by += 10;
		}
		pose.popMatrix();
		drawPreview(ctx, fit, cxw, cyw);
	}

	private static void frame(DrawContext ctx, int x, int y, int w, int h, int c) {
		ctx.fill(x, y, x + w, y + 1, c);
		ctx.fill(x, y + h - 1, x + w, y + h, c);
		ctx.fill(x, y, x + 1, y + h, c);
		ctx.fill(x + w - 1, y, x + w, y + h, c);
	}

	/** Свой персонаж со всей косметикой; крутится мышью. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private void drawPreview(DrawContext ctx, float fit, float cx, float cy) {
		if (client.player == null) return;
		if (!spinning) spin += 0.15f;
		int x1 = Math.round(cx + (pvX + 2 - cx) * fit), y1 = Math.round(cy + (pvY + 2 - cy) * fit);
		int x2 = Math.round(cx + (pvX + PW - 2 - cx) * fit), y2 = Math.round(cy + (pvY + PH - 30 - cy) * fit);
		var e = client.player;
		net.minecraft.client.render.entity.EntityRenderer r = (net.minecraft.client.render.entity.EntityRenderer) client.getEntityRenderDispatcher().getRenderer(e);
		net.minecraft.client.render.entity.state.EntityRenderState st =
				(net.minecraft.client.render.entity.state.EntityRenderState) r.createRenderState();
		r.updateRenderState(e, st, 1f);
		st.light = 0xF000F0;
		st.shadowPieces.clear();
		st.outlineColor = 0;
		if (st instanceof net.minecraft.client.render.entity.state.LivingEntityRenderState ls) {
			ls.bodyYaw = 180f + spin;
			ls.relativeHeadYaw = 0f;
			ls.pitch = 0f;
			ls.width /= ls.baseScale;
			ls.height /= ls.baseScale;
			ls.baseScale = 1f;
		}
		com.v1n41k.v1ntools.cosmetic.CosmeticsFeature.previewState = st;
		org.joml.Quaternionf rot = new org.joml.Quaternionf().rotateZ((float) Math.PI);
		org.joml.Quaternionf cam = new org.joml.Quaternionf().rotateX((float) Math.toRadians(-10));
		rot.mul(cam);
		org.joml.Vector3f tr = new org.joml.Vector3f(0f, st.height / 2f + 0.0625f, 0f);
		ctx.addEntity(st, 82f * fit, tr, rot, cam, x1, y1, x2, y2);
	}

	@Override
	public boolean mouseDragged(Click click, double dx, double dy) {
		if (spinning) {
			spin -= (float) dx * 1.6f;
			return true;
		}
		return super.mouseDragged(click, dx, dy);
	}

	@Override
	public boolean mouseReleased(Click click) {
		spinning = false;
		return super.mouseReleased(click);
	}

	private void cosBtn(String title, List<Cosmetics.Item> list, java.util.function.Supplier<String> get,
	                    java.util.function.Consumer<String> set, int bx, int by) {
		String label = title + ": " + Cosmetics.name(list, get.get());
		label = textRenderer.trimToWidth(label, W / 2 - 10);
		buttons.add(new Btn(label, bx, by, W / 2 - 3,
				() -> { set.accept(Cosmetics.next(list, get.get(), 1)); SkinService.cosmeticsChanged(); }, true,
				() -> { set.accept(Cosmetics.next(list, get.get(), -1)); SkinService.cosmeticsChanged(); }));
	}

	private List<String> wrap(String s, int w) {
		List<String> out = new ArrayList<>();
		String rest = s;
		while (!rest.isEmpty()) {
			String part = textRenderer.trimToWidth(rest, w);
			if (part.isEmpty()) break;
			out.add(part);
			rest = rest.substring(part.length()).stripLeading();
		}
		return out;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0 && client.player != null && Render2D.inside(mouseX, mouseY, pvX, pvY, PW, PH)) {
			spinning = true;
			return true;
		}
		if (click.button() == 0 || click.button() == 1) {
			for (Btn b : new ArrayList<>(buttons)) {
				if (b.enabled() && Render2D.inside(mouseX, mouseY, b.x(), b.y(), b.w(), BTN_H)) {
					Runnable r = click.button() == 1 ? b.alt() : b.action();
					if (r == null) continue;
					ClickableWidget.playClickSound(client.getSoundManager());
					r.run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	private void setStatus(String s, boolean ok) {
		status = s;
		statusColor = ok ? 0xFF7BD389 : 0xFFEB5757;
	}

	private void choose(Path p) {
		String err = SkinService.validate(p);
		if (err != null) { chosen = null; setStatus(err, false); }
		else { chosen = p; setStatus("Скин выбран. Нажми «Сохранить».", true); }
	}

	/** Системное окно выбора файла (на Ubuntu — через zenity). */
	private void pickFile() {
		Thread t = new Thread(() -> {
			try {
				String start = downloadsDir().toString() + "/";
				String res = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(
						"Выбери скин (PNG 64×64)", start, null, "PNG", false);
				if (res != null) client.execute(() -> choose(Path.of(res)));
			} catch (Throwable e) {
				client.execute(() -> setStatus("Окно выбора не открылось. Нажми «Последний скачанный».", false));
			}
		}, "V1nVisuals file picker");
		t.setDaemon(true);
		t.start();
	}

	/** Берём самый свежий PNG из «Загрузок». */
	private void pickLatest() {
		Path dir = downloadsDir();
		try (Stream<Path> files = Files.list(dir)) {
			Path newest = files.filter(f -> f.toString().toLowerCase().endsWith(".png"))
					.max(Comparator.comparingLong(f -> f.toFile().lastModified())).orElse(null);
			if (newest == null) setStatus("В папке «" + dir.getFileName() + "» нет PNG-файлов", false);
			else choose(newest);
		} catch (Exception e) {
			setStatus("Не нашёл папку загрузок", false);
		}
	}

	private static Path downloadsDir() {
		Path home = Path.of(System.getProperty("user.home"));
		for (String n : new String[]{"Загрузки", "Downloads"}) {
			Path p = home.resolve(n);
			if (Files.isDirectory(p)) return p;
		}
		return home;
	}

	private void save() {
		busy = true;
		setStatus("Загружаю на сервер…", true);
		String cape = SkinService.CAPE_IDS[Math.floorMod(c().cape, SkinService.CAPE_IDS.length)];
		SkinService.upload(chosen, c().slim, cape).thenAccept(msg -> client.execute(() -> {
			busy = false;
			setStatus(msg, msg.startsWith("Готово"));
			if (msg.startsWith("Готово")) chosen = null;
		}));
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}
}
