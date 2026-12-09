package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.List;

/**
 * Авто-водичка (water MLG).
 *
 * Почему на большой скорости сложно: воду можно поставить, только если земля в пределах досягаемости
 * (≈ 4.5 блока от глаз, то есть ≈ 2.9 блока от ног), а при падении с большой высоты игрок пролетает
 * до ~3.9 блока за тик — «нужный» тик можно проскочить. Поэтому:
 *  1) готовимся ЗАРАНЕЕ (ведро в руке, взгляд вниз), чтобы в нужный тик осталось только нажать;
 *  2) в полёте приседаем — глаза ниже, досягаемость до земли больше;
 *  3) окно считаем по настоящей досягаемости игрока.
 */
public class WaterMlgModule extends Module {
	private enum State { IDLE, ARMED, PLACED, PICKUP, RESTORE }

	private final List<Setting> settings;
	private Item water, bucket;

	private State state = State.IDLE;
	private int prevSlot = -1, usedSlot = -1, swappedFrom = -1, timer;
	private float prevPitch;
	private boolean sneaking;

	public WaterMlgModule() {
		super("Авто-водичка", "Ведро воды под себя при падении", Category.UTIL);
		settings = List.of(
				new Setting.Slider("Срабатывать с высоты", 4, 40, 1, () -> c().minFall, v -> c().minFall = v, v -> v + " бл."),
				new Setting.Toggle("Брать ведро из инвентаря", () -> c().fromInventory, v -> c().fromInventory = v),
				new Setting.Toggle("Забирать воду обратно", () -> c().pickup, v -> c().pickup = v)
		);
	}

	private static Config.MlgSettings c() { return Config.INSTANCE.mlg; }

	/** Сейчас занята руками (готовит/ставит/забирает воду) — другим модулям не мешать. */
	public boolean isBusy() { return state != State.IDLE; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("Нужно ведро воды в хотбаре или инвентаре.", "Только выживание, в Незере не работает.");
	}

	private void items() {
		if (water == null) {
			water = Registries.ITEM.get(Identifier.ofVanilla("water_bucket"));
			bucket = Registries.ITEM.get(Identifier.ofVanilla("bucket"));
		}
	}

	/** Расстояние от ног до твёрдой поверхности снизу (до 12 блоков). -1 — нет, -2 — внизу жидкость. */
	private static double groundDistance(ClientWorld world, ClientPlayerEntity p) {
		int bx = MathHelper.floor(p.getX()), bz = MathHelper.floor(p.getZ());
		int top = MathHelper.floor(p.getY());
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int y = top; y >= top - 12; y--) {
			BlockState s = world.getBlockState(pos.set(bx, y, bz));
			if (!s.getFluidState().isEmpty()) return -2;
			if (!s.getCollisionShape(world, pos).isEmpty()) return p.getY() - (y + 1);
		}
		return -1;
	}

	/** До какого расстояния от ног до земли сейчас достаёт рука (смотря строго вниз). */
	private static double maxPlaceDistance(ClientPlayerEntity p) {
		double eye = p.getEyeY() - p.getY();
		return p.getBlockInteractionRange() - eye - 0.05;
	}

	private boolean falling(MinecraftClient mc, ClientPlayerEntity p) {
		return isEnabled() && mc.currentScreen == null && !p.isCreative() && !p.isSpectator()
				&& !p.isOnGround() && !p.isTouchingWater() && !p.isInLava() && !p.isGliding()
				&& p.getVelocity().y < -0.3
				&& !mc.world.getRegistryKey().getValue().toString().equals("minecraft:the_nether");
	}

	@Override
	public void tick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.world == null || mc.interactionManager == null) { state = State.IDLE; sneak(mc, false); return; }
		items();

		switch (state) {
			case IDLE -> {
				if (!falling(mc, p)) return;
				double d = groundDistance(mc.world, p);
				if (d < 0) return;
				double speed = -p.getVelocity().y;
				if (p.fallDistance + d < c().minFall) return;
				// готовимся, когда до досягаемости осталось меньше двух тиков полёта
				if (d <= maxPlaceDistance(p) + speed * 2 + 0.5) {
					if (arm(mc, p)) {
						state = State.ARMED;
						timer = 0;
						tryPlace(mc, p, d); // вдруг уже можно
					}
				}
			}
			case ARMED -> {
				sneak(mc, true); // присели — глаза ниже, дотягиваемся дальше
				p.setPitch(90f);
				if (p.isOnGround() || p.isTouchingWater() || ++timer > 40) {
					state = State.RESTORE; // не успели или не понадобилось
					timer = 0;
					return;
				}
				double d = groundDistance(mc.world, p);
				if (d >= 0) tryPlace(mc, p, d);
			}
			case PLACED -> {
				if (p.isOnGround() || p.isTouchingWater() || ++timer > 60) {
					timer = 0;
					state = c().pickup ? State.PICKUP : State.RESTORE;
				}
			}
			case PICKUP -> {
				if (++timer >= 2) {
					if (p.getInventory().getStack(usedSlot).getItem() == bucket) {
						p.setPitch(90f);
						mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
					}
					timer = 0;
					state = State.RESTORE;
				}
			}
			case RESTORE -> {
				sneak(mc, false);
				if (++timer >= 2) restore(mc, p);
			}
		}
	}

	private void tryPlace(MinecraftClient mc, ClientPlayerEntity p, double d) {
		if (d > maxPlaceDistance(p)) return;
		if (p.getInventory().getStack(usedSlot).getItem() != water) return;
		p.setPitch(90f);
		if (mc.interactionManager.interactItem(p, Hand.MAIN_HAND).isAccepted()) {
			state = State.PLACED;
			timer = 0;
		}
	}

	/** Берём ведро в руку (из хотбара или меняем местами из инвентаря), смотрим вниз. */
	private boolean arm(MinecraftClient mc, ClientPlayerEntity p) {
		PlayerInventory inv = p.getInventory();
		int slot = -1;
		for (int i = 0; i < 9; i++) if (inv.getStack(i).getItem() == water) { slot = i; break; }
		swappedFrom = -1;
		if (slot < 0 && c().fromInventory) {
			for (int i = 9; i < 36; i++) {
				if (inv.getStack(i).getItem() == water) {
					int target = inv.getSelectedSlot();
					mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, i, target, SlotActionType.SWAP, p);
					swappedFrom = i;
					slot = target;
					break;
				}
			}
		}
		if (slot < 0) return false;
		prevSlot = inv.getSelectedSlot();
		prevPitch = p.getPitch();
		usedSlot = slot;
		inv.setSelectedSlot(slot);
		p.setPitch(90f);
		sneak(mc, true);
		return true;
	}

	private void sneak(MinecraftClient mc, boolean on) {
		if (on == sneaking) return;
		sneaking = on;
		mc.options.sneakKey.setPressed(on);
	}

	private void restore(MinecraftClient mc, ClientPlayerEntity p) {
		sneak(mc, false);
		PlayerInventory inv = p.getInventory();
		if (swappedFrom >= 0 && usedSlot >= 0) {
			mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, swappedFrom, usedSlot, SlotActionType.SWAP, p);
		}
		if (prevSlot >= 0) inv.setSelectedSlot(prevSlot);
		p.setPitch(prevPitch);
		prevSlot = usedSlot = swappedFrom = -1;
		timer = 0;
		state = State.IDLE;
	}
}
