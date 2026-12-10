package com.v1n41k.v1ntools.social;

import com.v1n41k.v1ntools.ui.Render2D;
import com.v1n41k.v1ntools.waypoint.WaypointStore.Waypoint;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Кому отправить метку: список друзей, клик — отправить. */
public class FriendPickScreen extends Screen {
	private static final int W = 240, ROW = 20;
	private final Screen parent;
	private final Waypoint waypoint;
	/** true — сделать общей меткой (видна вам обоим всегда), false — просто отправить. */
	private final boolean share;
	private String status;
	private int mouseX, mouseY;

	private record Btn(int x, int y, int w, int h, Runnable action) {}
	private final List<Btn> buttons = new ArrayList<>();

	public FriendPickScreen(Screen parent, Waypoint waypoint) {
		this(parent, waypoint, false);
	}

	public FriendPickScreen(Screen parent, Waypoint waypoint, boolean share) {
		super(Text.literal("Отправить метку"));
		this.parent = parent;
		this.waypoint = waypoint;
		this.share = share;
	}

	private int left() { return (width - W) / 2; }

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		mouseX = mx;
		mouseY = my;
		buttons.clear();
		int x = left(), y = 20;
		ctx.drawText(textRenderer, (share ? "Общая метка «" : "Отправить метку «") + textRenderer.trimToWidth(waypoint.name, 120) + "»", x, y, 0xFFF1F1F4, false);
		ctx.drawText(textRenderer, waypoint.x + " " + waypoint.y + " " + waypoint.z + " — кому?", x, y + 12, 0xFF8C8C9A, false);
		y += 30;
		List<SocialService.Friend> fr = SocialService.friends();
		if (fr.isEmpty()) ctx.drawText(textRenderer, "Друзей пока нет (Z → Друзья и чат).", x, y + 4, 0xFF8C8C9A, false);
		for (SocialService.Friend f : fr) {
			if (y > height - 60) break;
			final String name = f.name();
			boolean hover = Render2D.inside(mouseX, mouseY, x, y, W, ROW - 2);
			Render2D.rect(ctx, x, y, W, ROW - 2, 5, hover ? 0xFF262838 : 0xFF1A1A21);
			Render2D.rect(ctx, x + 6, y + 6, 5, 5, 2, f.online() ? 0xFF62E3A0 : 0xFF4A4A55);
			ctx.drawText(textRenderer, name, x + 16, y + 5, 0xFFF1F1F4, false);
			String act = share ? "сделать общей →" : "отправить →";
			ctx.drawText(textRenderer, act, x + W - 6 - textRenderer.getWidth(act), y + 5, 0xFF8A9BEA, false);
			buttons.add(new Btn(x, y, W, ROW - 2, () -> {
				if (share) {
					status = "Теперь метка общая с " + name;
					SocialService.shareWaypoint(name, waypoint, e -> status = e);
				} else {
					status = "Отправлено " + name;
					SocialService.sendWaypoint(name, waypoint, e -> status = e);
				}
			}));
			y += ROW;
		}
		if (status != null) ctx.drawText(textRenderer, status, x, height - 50, 0xFF62E3A0, false);
		boolean hover = Render2D.inside(mouseX, mouseY, x, height - 32, W, 18);
		Render2D.rect(ctx, x, height - 32, W, 18, 4, hover ? 0xFF2C2C38 : 0xFF23232C);
		ctx.drawText(textRenderer, "Назад", x + (W - textRenderer.getWidth("Назад")) / 2, height - 27, 0xFFF1F1F4, false);
		buttons.add(new Btn(x, height - 32, W, 18, this::close));
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		super.renderBackground(ctx, mx, my, delta);
		Render2D.outline(ctx, left() - 12, 8, W + 24, height - 16, 8, 0x22FFFFFF, 0xF0121217);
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

	@Override public void close() { client.setScreen(parent); }
	@Override public boolean shouldPause() { return false; }
}
