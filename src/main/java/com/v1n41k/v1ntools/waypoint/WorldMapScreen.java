package com.v1n41k.v1ntools.waypoint;

import com.v1n41k.v1ntools.module.MinimapModule;
import com.v1n41k.v1ntools.module.Modules;
import com.v1n41k.v1ntools.module.WaypointsModule;
import com.v1n41k.v1ntools.ui.Render2D;
import com.v1n41k.v1ntools.waypoint.WaypointStore.Waypoint;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Карта мира (клавиша M). Показывает местность вокруг тебя (то, что загружено и уже отсканировано картой),
 * метки и место смерти. ЛКМ — двигать, колёсико — масштаб, ПКМ — поставить метку в этой точке.
 */
public class WorldMapScreen extends Screen {
	private double centerX, centerZ;
	private float scale = 2f;
	private boolean dragging;
	private int lastX, lastY, mouseX, mouseY;
	private boolean prevLmb, prevP;

	public WorldMapScreen() {
		super(Text.literal("Карта мира"));
	}

	@Override
	protected void init() {
		ClientPlayerEntity p = client.player;
		if (p != null && centerX == 0 && centerZ == 0) {
			centerX = p.getX();
			centerZ = p.getZ();
		}
	}

	private float minScale() {
		return Math.max(width, height) / (float) Modules.MINIMAP.coverage();
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		mouseX = mx;
		mouseY = my;
		ClientPlayerEntity p = client.player;
		if (p == null) return;

		// перетаскивание
		boolean lmb = GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		if (lmb && !prevLmb) { dragging = true; lastX = mx; lastY = my; }
		if (!lmb) dragging = false;
		if (dragging) {
			centerX -= (mx - lastX) / scale;
			centerZ -= (my - lastY) / scale;
			lastX = mx; lastY = my;
		}
		prevLmb = lmb;
		scale = Math.max(minScale(), scale);
		// не уходим за край отсканированной области
		double lim = Modules.MINIMAP.coverage() / 2.0 - Math.max(width, height) / 2.0 / scale;
		centerX = MathHelper.clamp(centerX, p.getX() - Math.max(0, lim), p.getX() + Math.max(0, lim));
		centerZ = MathHelper.clamp(centerZ, p.getZ() - Math.max(0, lim), p.getZ() + Math.max(0, lim));

		ctx.fill(0, 0, width, height, 0xFF0B0B0E);
		Modules.MINIMAP.drawMapRect(ctx, centerX, centerZ, 0, 0, width, height, scale);

		// метки; та, что под курсором, подсвечивается
		WaypointsModule wm = Modules.WAYPOINTS;
		Waypoint hovered = null;
		float best = 9f;
		for (Waypoint w : wm.visibleHere(client)) {
			float sx = toScreenX(w.x + 0.5), sy = toScreenY(w.z + 0.5);
			float d = (float) Math.hypot(sx - mx, sy - my);
			if (d < best) { best = d; hovered = w; }
		}
		for (Waypoint w : wm.visibleHere(client)) {
			float sx = toScreenX(w.x + 0.5), sy = toScreenY(w.z + 0.5);
			if (sx < -20 || sy < -20 || sx > width + 20 || sy > height + 20) continue;
			boolean hov = w == hovered;
			if (hov) MinimapModule.dot(ctx, sx, sy, 11f, 0xFFFFFFFF);
			MinimapModule.dot(ctx, sx, sy, hov ? 8f : 7f, w.color);
			String label = hov ? w.name + "  (" + w.x + " " + w.y + " " + w.z + ")" : w.name;
			int lw = textRenderer.getWidth(label);
			Render2D.rect(ctx, sx - lw / 2f - 3, sy - 17, lw + 6, 11, 3, hov ? 0xE0262634 : 0x90101014);
			ctx.drawTextWithShadow(textRenderer, label, Math.round(sx - lw / 2f), Math.round(sy - 15), 0xFFF1F1F4);
		}
		// игрок
		MinimapModule.arrow(ctx, toScreenX(p.getX()), toScreenY(p.getZ()), p.getYaw(), 12f);

		// P — удалить метку под курсором
		boolean pDown = GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_P) == GLFW.GLFW_PRESS;
		if (pDown && !prevP && hovered != null) {
			WaypointStore.remove(client, hovered);
			hovered = null;
		}
		prevP = pDown;

		// нижняя панель: координаты и подсказки, переносятся на новые строки, если не влезают
		int wx = MathHelper.floor(centerX + (mx - width / 2.0) / scale);
		int wz = MathHelper.floor(centerZ + (my - height / 2.0) / scale);
		java.util.List<String> lines = new java.util.ArrayList<>();
		lines.add("X " + wx + "   Z " + wz + (hovered != null ? "   ·   метка «" + hovered.name + "»" : ""));
		String[] hints = {"Колёсико — масштаб", "ЛКМ — двигать", "ПКМ — поставить метку",
				hovered != null ? "P — удалить эту метку" : "P — удалить метку под курсором", "M / Esc — закрыть"};
		int maxW = width - 36;
		StringBuilder cur = new StringBuilder();
		for (String hnt : hints) {
			String next = cur.length() == 0 ? hnt : cur + "   ·   " + hnt;
			if (textRenderer.getWidth(next) > maxW && cur.length() > 0) {
				lines.add(cur.toString());
				cur = new StringBuilder(hnt);
			} else {
				cur = new StringBuilder(next);
			}
		}
		if (cur.length() > 0) lines.add(cur.toString());
		int lineH = 11;
		int panelH = lines.size() * lineH + 8;
		int panelW = 0;
		for (String l : lines) panelW = Math.max(panelW, textRenderer.getWidth(l));
		panelW = Math.min(width - 12, panelW + 16);
		int py = height - panelH - 6;
		Render2D.rect(ctx, 6, py, panelW, panelH, 5, 0xD0101014);
		for (int i = 0; i < lines.size(); i++) {
			String l = textRenderer.trimToWidth(lines.get(i), panelW - 16);
			ctx.drawTextWithShadow(textRenderer, l, 14, py + 5 + i * lineH, i == 0 ? 0xFFF1F1F4 : 0xFFAEB0BE);
		}
		String title = textRenderer.trimToWidth("Карта · видно ~" + Modules.MINIMAP.coverage() + " блоков вокруг тебя", width - 36);
		Render2D.rect(ctx, 6, 6, textRenderer.getWidth(title) + 16, 15, 4, 0xD0101014);
		ctx.drawTextWithShadow(textRenderer, title, 14, 10, 0xFF8A9BEA);
	}

	private float toScreenX(double x) { return (float) (width / 2.0 + (x - centerX) * scale); }
	private float toScreenY(double z) { return (float) (height / 2.0 + (z - centerZ) * scale); }

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		float old = scale;
		scale = MathHelper.clamp(scale * (vertical > 0 ? 1.25f : 0.8f), minScale(), 12f);
		// масштаб вокруг курсора
		centerX += (mx - width / 2.0) * (1 / old - 1 / scale);
		centerZ += (my - height / 2.0) * (1 / old - 1 / scale);
		return true;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 1 && client.world != null && client.player != null) {
			int wx = MathHelper.floor(centerX + (mouseX - width / 2.0) / scale);
			int wz = MathHelper.floor(centerZ + (mouseY - height / 2.0) / scale);
			int wy = client.world.getChunkManager().isChunkLoaded(wx >> 4, wz >> 4)
					? client.world.getTopY(Heightmap.Type.WORLD_SURFACE, wx, wz)
					: MathHelper.floor(client.player.getY());
			WaypointStore.add(client, null, wx, wy, wz);
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (WaypointsModule.MAP_KEY != null && WaypointsModule.MAP_KEY.matchesKey(input)) {
			close();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
