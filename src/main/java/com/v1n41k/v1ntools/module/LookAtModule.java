package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.hud.HudWidget;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * «Что это»: панелька сверху экрана про блок или моба под прицелом —
 * название, каким инструментом ломать, созрел ли урожай, здоровье моба.
 */
public class LookAtModule extends Module implements HudWidget {
	private static final String[][] TOOLS = {
			{"diamond_pickaxe", "Кирка"}, {"diamond_axe", "Топор"}, {"diamond_shovel", "Лопата"},
			{"diamond_hoe", "Мотыга"}, {"shears", "Ножницы"}, {"diamond_sword", "Меч"}};

	private final List<Setting> settings;
	private ItemStack[] toolStacks;

	// то, что показываем в этом кадре
	private ItemStack icon = ItemStack.EMPTY;
	private Text title = Text.empty();
	private final List<Line> lines = new ArrayList<>();
	private float healthFrac = -1;

	private record Line(String text, int color) {}

	public LookAtModule() {
		super("Что это", "Инфо о блоке или мобе под прицелом", Category.HUD);
		settings = List.of(
				new Setting.Toggle("Инструмент для блока", () -> c().tool, v -> c().tool = v),
				new Setting.Toggle("Рост урожая", () -> c().growth, v -> c().growth = v),
				new Setting.Toggle("Здоровье мобов", () -> c().mobHealth, v -> c().mobHealth = v)
		);
	}

	private static Config.LookSettings c() { return Config.INSTANCE.look; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Наведи прицел на блок или моба.", "В чате (T) можно двигать и менять размер.");
	}

	private ItemStack[] tools() {
		if (toolStacks == null) {
			toolStacks = new ItemStack[TOOLS.length];
			for (int i = 0; i < TOOLS.length; i++) {
				Item it = Registries.ITEM.get(Identifier.ofVanilla(TOOLS[i][0]));
				toolStacks[i] = new ItemStack(it);
			}
		}
		return toolStacks;
	}

	/** Собираем данные о цели. false — показывать нечего. */
	private boolean collect(MinecraftClient mc) {
		lines.clear();
		healthFrac = -1;
		HitResult hit = mc.crosshairTarget;
		if (hit == null || mc.world == null || mc.player == null) return false;

		if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult bh) {
			BlockPos pos = bh.getBlockPos();
			BlockState state = mc.world.getBlockState(pos);
			if (state.isAir()) return false;
			Item item = state.getBlock().asItem();
			icon = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
			title = state.getBlock().getName();

			if (c().tool) {
				float hardness = state.getHardness(mc.world, pos);
				if (hardness < 0) {
					lines.add(new Line("Не ломается", 0xFFEB5757));
				} else {
					String tool = "Рукой";
					ItemStack[] ts = tools();
					for (int i = 0; i < ts.length; i++) {
						if (ts[i].getMiningSpeedMultiplier(state) > 1f) { tool = TOOLS[i][1]; break; }
					}
					boolean ok = mc.player.canHarvest(state);
					lines.add(new Line(tool + (ok ? "  ✔ выпадет" : "  ✘ нужен инструмент лучше"),
							ok ? 0xFF7BD389 : 0xFFF2C94C));
				}
			}
			if (c().growth) {
				for (Property<?> p : state.getProperties()) {
					if (p.getName().equals("age")) {
						List<?> values = p.getValues();
						int max = values.size() - 1;
						int idx = values.indexOf(state.get(p));
						if (max > 0 && idx >= 0) {
							int pct = Math.round(idx * 100f / max);
							lines.add(new Line(pct >= 100 ? "Созрело ✔" : "Рост: " + pct + "%",
									pct >= 100 ? 0xFF7BD389 : 0xFFF1F1F4));
						}
						break;
					}
				}
			}
			return true;
		}

		if (hit.getType() == HitResult.Type.ENTITY && hit instanceof EntityHitResult eh) {
			Entity e = eh.getEntity();
			icon = ItemStack.EMPTY;
			title = e.getName();
			if (e instanceof LivingEntity le && c().mobHealth) {
				float hp = le.getHealth(), max = le.getMaxHealth();
				healthFrac = max > 0 ? Math.max(0, Math.min(1, hp / max)) : 0;
				lines.add(new Line("♥ " + fmt(hp) + " / " + fmt(max), 0xFFEB5757));
				if (le.isBaby()) lines.add(new Line("Детёныш", 0xFF8C8C9A));
			}
			return true;
		}
		return false;
	}

	private static String fmt(float v) {
		return v == Math.floor(v) ? String.valueOf((int) v) : String.format("%.1f", v);
	}

	// ---- HUD
	@Override public String widgetName() { return name; }
	@Override public boolean widgetVisible() { return isEnabled(); }

	@Override
	public int width(MinecraftClient mc) {
		int w = mc.textRenderer.getWidth(title);
		for (Line l : lines) w = Math.max(w, mc.textRenderer.getWidth(l.text()));
		return Math.max(110, w + (icon.isEmpty() ? 16 : 34));
	}

	@Override
	public int height(MinecraftClient mc) {
		return 16 + Math.max(1, lines.size()) * 10 + (healthFrac >= 0 ? 4 : 0);
	}

	@Override public float posX() { return c().x; }
	@Override public float posY() { return c().y; }
	@Override public void setPos(float x, float y) { c().x = x; c().y = y; }
	@Override public float scale() { return c().scale; }
	@Override public void setScale(float s) { c().scale = s; }

	/** Обновляем данные до расчёта размеров (вызывается перед renderHud). */
	public void update(MinecraftClient mc, boolean preview) {
		if (collect(mc)) return;
		title = Text.empty();
		if (preview) {
			icon = new ItemStack(Registries.ITEM.get(Identifier.ofVanilla("grass_block")));
			title = Text.literal("Что это");
			lines.clear();
			lines.add(new Line("Наведи прицел на блок", 0xFF8C8C9A));
		}
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, boolean preview) {
		if (title.getString().isEmpty() || (lines.isEmpty() && mc.crosshairTarget == null && !preview)) return;
		int w = width(mc), h = height(mc);
		Render2D.rect(ctx, x, y, w, h, 6, 0xA0101014);
		int tx = x + 8;
		if (!icon.isEmpty()) {
			ctx.drawItem(icon, x + 6, y + (h - 16) / 2);
			tx = x + 26;
		}
		ctx.drawTextWithShadow(mc.textRenderer, title, tx, y + 5, 0xFFF1F1F4);
		int ly = y + 16;
		for (Line l : lines) {
			ctx.drawTextWithShadow(mc.textRenderer, l.text(), tx, ly, l.color());
			ly += 10;
		}
		if (healthFrac >= 0) {
			int bw = w - (tx - x) - 8;
			ctx.fill(tx, ly, tx + bw, ly + 2, 0xFF2A2A30);
			ctx.fill(tx, ly, tx + Math.round(bw * healthFrac), ly + 2, 0xFFEB5757);
		}
	}

	/** Отрисовка с учётом того, есть ли цель. */
	public void renderLookAt(DrawContext ctx, boolean preview) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!isEnabled() || mc.player == null || mc.options.hudHidden) return;
		update(mc, preview);
		boolean hasTarget = mc.crosshairTarget != null && mc.crosshairTarget.getType() != HitResult.Type.MISS
				&& !title.getString().isEmpty();
		if (!hasTarget && !preview) return;
		renderHud(ctx, preview);
	}
}
