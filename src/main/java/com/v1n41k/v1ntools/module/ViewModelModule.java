package com.v1n41k.v1ntools.module;

import com.v1n41k.v1ntools.Config;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

import java.util.List;

/**
 * «Руки» (как ViewModel в визуалах): двигай, увеличивай и поворачивай предметы в руках.
 * Настраивается ползунками или мышью при открытом чате:
 * ЛКМ — тащить, ПКМ — крутить, колёсико — размер (правая половина экрана — правая рука).
 */
public class ViewModelModule extends Module {
	private final List<Setting> settings;

	public ViewModelModule() {
		super("Руки", "Положение предметов в руках", Category.VISUAL);
		settings = List.of(
				new Setting.Slider("Правая: влево/вправо", -100, 100, 1, () -> c().rightX, v -> c().rightX = v, v -> v + ""),
				new Setting.Slider("Правая: вверх/вниз", -100, 100, 1, () -> c().rightY, v -> c().rightY = v, v -> v + ""),
				new Setting.Slider("Правая: ближе/дальше", -100, 100, 1, () -> c().rightZ, v -> c().rightZ = v, v -> v + ""),
				new Setting.Slider("Правая: размер", 30, 200, 5, () -> c().rightScale, v -> c().rightScale = v, v -> v + "%"),
				new Setting.Slider("Правая: поворот", -180, 180, 5, () -> c().rightRot, v -> c().rightRot = v, v -> v + "°"),
				new Setting.Slider("Левая: влево/вправо", -100, 100, 1, () -> c().leftX, v -> c().leftX = v, v -> v + ""),
				new Setting.Slider("Левая: вверх/вниз", -100, 100, 1, () -> c().leftY, v -> c().leftY = v, v -> v + ""),
				new Setting.Slider("Левая: ближе/дальше", -100, 100, 1, () -> c().leftZ, v -> c().leftZ = v, v -> v + ""),
				new Setting.Slider("Левая: размер", 30, 200, 5, () -> c().leftScale, v -> c().leftScale = v, v -> v + "%"),
				new Setting.Slider("Левая: поворот", -180, 180, 5, () -> c().leftRot, v -> c().leftRot = v, v -> v + "°"),
				new Setting.Action("Сбросить", null, () -> true, this::reset)
		);
	}

	private static Config.ViewModelSettings c() { return Config.INSTANCE.viewmodel; }

	@Override public boolean isEnabled() { return c().enabled; }
	@Override protected void setEnabledRaw(boolean on) { c().enabled = on; }
	@Override public List<Setting> settings() { return settings; }

	@Override
	public List<String> infoLines() {
		return List.of("В чате (T): ЛКМ — тащить, ПКМ — крутить,", "колёсико — размер. Сторона экрана = рука.");
	}

	private void reset() {
		Config.ViewModelSettings v = c();
		v.rightX = v.rightY = v.rightZ = v.rightRot = 0;
		v.leftX = v.leftY = v.leftZ = v.leftRot = 0;
		v.rightScale = v.leftScale = 100;
		Config.save();
	}

	/** Какая сторона экрана у этой руки. */
	private static boolean isRight(PlayerEntity player, Hand hand) {
		Arm main = player.getMainArm();
		Arm arm = hand == Hand.MAIN_HAND ? main : (main == Arm.RIGHT ? Arm.LEFT : Arm.RIGHT);
		return arm == Arm.RIGHT;
	}

	public void apply(MatrixStack m, PlayerEntity player, Hand hand) {
		if (!isEnabled()) return;
		Config.ViewModelSettings v = c();
		boolean right = isRight(player, hand);
		int x = right ? v.rightX : v.leftX, y = right ? v.rightY : v.leftY, z = right ? v.rightZ : v.leftZ;
		int s = right ? v.rightScale : v.leftScale, r = right ? v.rightRot : v.leftRot;
		m.translate(x * 0.006f, y * 0.006f, -z * 0.006f);
		// Поворот и размер — вокруг самой руки, а не вокруг камеры
		float px = right ? 0.56f : -0.56f, py = -0.52f, pz = -0.72f;
		m.translate(px, py, pz);
		if (r != 0) m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(r));
		if (s != 100) m.scale(s / 100f, s / 100f, s / 100f);
		m.translate(-px, -py, -pz);
	}

	// ---- правка мышью в чате (вызывает HudEditor)

	public void dragBy(boolean right, double dx, double dy) {
		Config.ViewModelSettings v = c();
		int ddx = (int) Math.round(dx * 0.6), ddy = (int) Math.round(-dy * 0.6);
		if (right) { v.rightX = clamp(v.rightX + ddx, -100, 100); v.rightY = clamp(v.rightY + ddy, -100, 100); }
		else { v.leftX = clamp(v.leftX + ddx, -100, 100); v.leftY = clamp(v.leftY + ddy, -100, 100); }
	}

	public void rotateBy(boolean right, double dx) {
		Config.ViewModelSettings v = c();
		int d = (int) Math.round(dx * 1.5);
		if (right) v.rightRot = clamp(v.rightRot + d, -180, 180);
		else v.leftRot = clamp(v.leftRot + d, -180, 180);
	}

	public void scaleBy(boolean right, double wheel) {
		Config.ViewModelSettings v = c();
		int d = wheel > 0 ? 5 : -5;
		if (right) v.rightScale = clamp(v.rightScale + d, 30, 200);
		else v.leftScale = clamp(v.leftScale + d, 30, 200);
	}

	private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
