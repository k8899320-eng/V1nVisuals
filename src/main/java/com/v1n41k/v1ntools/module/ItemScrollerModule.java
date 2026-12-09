package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.mixin.HandledScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Быстрое перемещение предметов (как Item Scroller):
 * - зажми Shift + ЛКМ и веди мышью по слотам — каждый стак под курсором перекидывается;
 * - колёсико вниз над предметом — перекинуть этот стак;
 * - Shift + колёсико вниз — перекинуть все такие же предметы.
 */
public class ItemScrollerModule extends Module {
	private final List<Setting> settings;
	private final Set<Integer> visited = new HashSet<>();
	private boolean dragging;

	public ItemScrollerModule() {
		super("Быстрое перемещение", "Shift+ведение мышью, колёсико", Category.UTIL);
		settings = List.of(
				new Setting.Toggle("Shift + провести мышью", () -> c().shiftDrag, v -> c().shiftDrag = v),
				new Setting.Toggle("Колёсико мыши", () -> c().wheel, v -> c().wheel = v)
		);
	}

	private static Config.ScrollerSettings c() { return Config.INSTANCE.scroller; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Shift+ЛКМ и вести — перекинуть всё под курсором", "Колёсико вниз — стак, с Shift — все такие же");
	}

	public void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof HandledScreen<?> hs)) return;
			ScreenEvents.afterRender(screen).register((s, ctx, mx, my, d) -> onFrame(client, hs));
			// в творческом колёсико листает список предметов — его не трогаем
			if (!(screen instanceof CreativeInventoryScreen)) {
				ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, horiz, vert) -> onScroll(client, hs, vert));
			}
		});
	}

	private static boolean down(long win, int key) {
		return GLFW.glfwGetKey(win, key) == GLFW.GLFW_PRESS;
	}

	private void onFrame(MinecraftClient mc, HandledScreen<?> hs) {
		if (!isEnabled() || !c().shiftDrag || mc.player == null) return;
		long win = mc.getWindow().getHandle();
		boolean lmb = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		boolean shift = down(win, GLFW.GLFW_KEY_LEFT_SHIFT) || down(win, GLFW.GLFW_KEY_RIGHT_SHIFT);
		Slot slot = ((HandledScreenAccessor) hs).v1ntools$getFocusedSlot();

		if (!lmb || !shift) {
			dragging = false;
			visited.clear();
			return;
		}
		if (!dragging) {
			// первый слот уже перекинула сама игра по Shift+клику
			dragging = true;
			if (slot != null) visited.add(slot.id);
			return;
		}
		ScreenHandler handler = hs.getScreenHandler();
		if (slot != null && slot.hasStack() && handler.getCursorStack().isEmpty() && visited.add(slot.id)) {
			quickMove(hs, slot);
		}
	}

	/** @return false — событие съедено, игра его не обработает. */
	private boolean onScroll(MinecraftClient mc, HandledScreen<?> hs, double vertical) {
		if (!isEnabled() || !c().wheel || mc.player == null || vertical >= 0) return true;
		Slot slot = ((HandledScreenAccessor) hs).v1ntools$getFocusedSlot();
		ScreenHandler handler = hs.getScreenHandler();
		if (slot == null || !slot.hasStack() || !handler.getCursorStack().isEmpty()) return true;

		long win = mc.getWindow().getHandle();
		boolean shift = down(win, GLFW.GLFW_KEY_LEFT_SHIFT) || down(win, GLFW.GLFW_KEY_RIGHT_SHIFT);
		if (shift) {
			ItemStack ref = slot.getStack();
			for (Slot other : handler.slots) {
				if (other.inventory == slot.inventory && other.hasStack() && other.getStack().getItem() == ref.getItem()) {
					quickMove(hs, other);
				}
			}
		} else {
			quickMove(hs, slot);
		}
		return false;
	}

	/** Shift-клик по слоту — через сам экран, как будто игрок кликнул. */
	private static void quickMove(HandledScreen<?> hs, Slot slot) {
		((HandledScreenAccessor) hs).v1ntools$onMouseClick(slot, slot.id, 0, SlotActionType.QUICK_MOVE);
	}
}
