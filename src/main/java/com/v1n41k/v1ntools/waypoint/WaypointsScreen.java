package com.v1n41k.v1ntools.waypoint;

import com.v1n41k.v1ntools.ui.Render2D;
import com.v1n41k.v1ntools.waypoint.WaypointStore.Waypoint;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/** Список меток: добавить, переименовать, скрыть, удалить. */
public class WaypointsScreen extends Screen {
	private static final int W = 320, ROW = 22;
	private final Screen parent;
	private TextFieldWidget nameField;
	private Waypoint renaming;
	private int scroll;
	private int mouseX, mouseY;

	private record Btn(int x, int y, int w, int h, Runnable action) {}
	private final List<Btn> buttons = new ArrayList<>();

	public WaypointsScreen(Screen parent) {
		super(Text.literal("Метки"));
		this.parent = parent;
	}

	private int left() { return (width - W) / 2; }

	@Override
	protected void init() {
		nameField = new TextFieldWidget(textRenderer, left(), 34, W - 110, 18, Text.literal("Название"));
		nameField.setMaxLength(32);
		addDrawableChild(nameField);
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		mouseX = mx;
		mouseY = my;
		int x = left();
		super.render(ctx, mx, my, delta);
		buttons.clear();

		ctx.drawText(textRenderer, "Метки этого мира", x, 18, 0xFFF1F1F4, false);
		button(ctx, renaming == null ? "Добавить здесь" : "Переименовать", x + W - 104, 34, 104, 18, () -> {
			if (renaming != null) {
				if (!nameField.getText().isBlank()) renaming.name = nameField.getText().trim();
				renaming = null;
				WaypointStore.save();
			} else {
				ClientPlayerEntity p = client.player;
				if (p != null) WaypointStore.add(client, nameField.getText(), MathHelper.floor(p.getX()), MathHelper.floor(p.getY()), MathHelper.floor(p.getZ()));
			}
			nameField.setText("");
		});

		List<Waypoint> list = WaypointStore.all(client);
		int sharedN = Math.min(3, com.v1n41k.v1ntools.social.SocialService.sharedHere(client).size());
		int top = 62, bottom = height - 40 - (sharedN > 0 ? sharedN * 14 + 16 : 0);
		int visibleRows = Math.max(1, (bottom - top) / ROW);
		scroll = MathHelper.clamp(scroll, 0, Math.max(0, list.size() - visibleRows));
		if (list.isEmpty()) ctx.drawText(textRenderer, "Меток пока нет. В игре нажми B, чтобы поставить.", x, top + 4, 0xFF8C8C9A, false);

		ClientPlayerEntity p = client.player;
		for (int i = scroll; i < Math.min(list.size(), scroll + visibleRows); i++) {
			Waypoint w = list.get(i);
			int y = top + (i - scroll) * ROW;
			Render2D.rect(ctx, x, y, W, ROW - 3, 5, 0xFF1A1A21);
			Render2D.rect(ctx, x + 6, y + 6, 7, 7, 3, w.color);
			String dist = p != null && w.dim.equals(WaypointStore.dim(client))
					? "  " + Math.round(Math.sqrt(p.squaredDistanceTo(w.x + 0.5, w.y, w.z + 0.5))) + " м" : "  (другое измерение)";
			String text = textRenderer.trimToWidth(w.name + "  " + w.x + " " + w.y + " " + w.z + dist, W - 194);
			ctx.drawText(textRenderer, text, x + 18, y + 6, w.visible ? 0xFFF1F1F4 : 0xFF6C6C78, false);
			final Waypoint fw = w;
			button(ctx, "⇄", x + W - 172, y + 1, 20, ROW - 5, () ->
					client.setScreen(new com.v1n41k.v1ntools.social.FriendPickScreen(this, fw, true)));
			button(ctx, "→", x + W - 150, y + 1, 20, ROW - 5, () ->
					client.setScreen(new com.v1n41k.v1ntools.social.FriendPickScreen(this, fw, false)));
			button(ctx, "✎", x + W - 128, y + 1, 20, ROW - 5, () -> { renaming = fw; nameField.setText(fw.name); });
			button(ctx, "Цвет", x + W - 104, y + 1, 34, ROW - 5, () -> {
				int idx = 0;
				for (int k = 0; k < WaypointStore.COLORS.length; k++) if (WaypointStore.COLORS[k] == fw.color) idx = k;
				fw.color = WaypointStore.COLORS[(idx + 1) % WaypointStore.COLORS.length];
				WaypointStore.save();
			});
			button(ctx, w.visible ? "Скрыть" : "Показ.", x + W - 66, y + 1, 40, ROW - 5, () -> { fw.visible = !fw.visible; WaypointStore.save(); });
			button(ctx, "✕", x + W - 22, y + 1, 20, ROW - 5, () -> WaypointStore.remove(client, fw));
		}
		// общие метки с друзьями в этом мире
		var shared = com.v1n41k.v1ntools.social.SocialService.sharedHere(client);
		if (!shared.isEmpty()) {
			int sy = height - 36 - Math.min(3, shared.size()) * 14 - 12;
			ctx.drawText(textRenderer, "Общие с друзьями (⇄):", x, sy, 0xFFB48BFF, false);
			sy += 11;
			for (int i = 0; i < Math.min(3, shared.size()); i++) {
				var sw = shared.get(i);
				ctx.drawText(textRenderer, textRenderer.trimToWidth(sw.name() + "  " + sw.x() + " " + sw.y() + " " + sw.z() + "  с " + sw.with(), W - 30),
						x + 4, sy + 2, 0xFFD4D4DC, false);
				button(ctx, "✕", x + W - 22, sy, 20, 12, () -> com.v1n41k.v1ntools.social.SocialService.removeShared(sw));
				sy += 14;
			}
		}
		button(ctx, "Назад", x, height - 32, W, 18, this::close);
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		super.renderBackground(ctx, mx, my, delta);
		Render2D.outline(ctx, left() - 12, 8, W + 24, height - 16, 8, 0x22FFFFFF, 0xF0121217);
	}

	private void button(DrawContext ctx, String label, int x, int y, int w, int h, Runnable action) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, h);
		Render2D.rect(ctx, x, y, w, h, 4, hover ? 0xFF2C2C38 : 0xFF23232C);
		int tw = textRenderer.getWidth(label);
		ctx.drawText(textRenderer, label, x + (w - tw) / 2, y + (h - 8) / 2, 0xFFF1F1F4, false);
		buttons.add(new Btn(x, y, w, h, action));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			for (Btn b : new ArrayList<>(buttons)) {
				if (Render2D.inside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h())) {
					ClickableWidget.playClickSound(client.getSoundManager());
					b.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		scroll += vertical > 0 ? -1 : 1;
		return true;
	}

	@Override
	public void close() {
		client.setScreen(parent);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
