package com.v1n41k.v1ntools.cosmetic;

import net.minecraft.util.math.MathHelper;

import static com.v1n41k.v1ntools.cosmetic.Draw.fur;
import static com.v1n41k.v1ntools.cosmetic.Draw.grad;
import static com.v1n41k.v1ntools.cosmetic.Draw.mix;
import static com.v1n41k.v1ntools.cosmetic.Draw.shade;

/**
 * Модели косметики. Координаты в пикселях скина:
 * голова: x -4..4, y -8..0 (минус — вверх), z -4..4 (лицо смотрит в -z);
 * тело: x -4..4, y 0..12, z -2..2 (спина в +z); нога: x -2..2, y 0..12, z -2..2.
 * Питомец стоит на земле в y = 24 и смотрит в -z.
 */
final class Models {
	private Models() {}

	private static final int BLACK = 0xFF16141A, WHITE = 0xFFFFFFFF, PINK = 0xFFF4A4B8, GOLD = 0xFFF2C14E;

	private static void eye(Draw d, float x, float y, float z, float r) {
		d.ball(x, y, z, r, r, r * 0.6f, BLACK);
		d.ball(x - r * 0.3f, y - r * 0.35f, z - r * 0.45f, r * 0.3f, r * 0.3f, r * 0.15f, WHITE);
	}

	// ==================================================================== шапки

	static void hat(Draw d, String id, float t) {
		switch (id) {
			case "ushanka" -> {
				int fur = 0xFF7A5434, light = 0xFF9C7048;
				d.ballPart(0, -8.4f, 0, 5.8f, 3.6f, 5.8f, 0f, 0.5f, fur(fur, 0.08f));
				d.tube(0, -9.6f, 0, 6.1f, -6.6f, 6.2f, light, shade(light, 0.85f), false);
				d.ring(0, -9.5f, 0, 5.9f, 0.7f, fur(light, 0.08f));
				for (int s = -1; s <= 1; s += 2) d.ball(s * 5.7f, -4.4f, 0.2f, 1.0f, 3.2f, 2.6f, fur(light, 0.08f));
				d.ball(0, -5.6f, 5.6f, 4.2f, 2.0f, 1.0f, fur(light, 0.08f));
				d.ball(0, -8.1f, -6.2f, 0.85f, 0.85f, 0.35f, GOLD);
			}
			case "cat_white", "cat_black" -> {
				boolean w = id.equals("cat_white");
				int c = w ? 0xFFF4F4F7 : 0xFF2A2A30, in = w ? 0xFFF5A6B8 : 0xFFDB8CA0;
				d.ballPart(0, -7.8f, 0, 5.8f, 3.0f, 5.8f, 0f, 0.5f, fur(c, 0.05f));
				d.tube(0, -7.9f, 0, 5.8f, -6.8f, 5.8f, c, shade(c, 0.9f), false);
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 3.0f, -9.8f, -0.2f);
					d.rotZ(s * 14f + 3 * MathHelper.sin(t * 0.06f + s));
					d.tube(0, 0, 0, 1.7f, -3.6f, 0.05f, c, shade(c, 0.95f), true);
					d.tube(0, -0.2f, -0.75f, 1.0f, -2.6f, 0.05f, in, in, true);
					d.pop();
				}
			}
			case "mouse_white", "mouse_black" -> {
				boolean w = id.equals("mouse_white");
				int c = w ? 0xFFEAEAF0 : 0xFF2C2C32;
				d.ballPart(0, -7.8f, 0, 5.8f, 3.0f, 5.8f, 0f, 0.5f, fur(c, 0.05f));
				d.tube(0, -7.9f, 0, 5.8f, -6.8f, 5.8f, c, shade(c, 0.9f), false);
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 4.3f, -10.8f, 0);
					d.rotZ(s * (18 + 2 * MathHelper.sin(t * 0.07f)));
					d.ball(0, 0, 0, 2.8f, 2.8f, 0.55f, c);
					d.ball(0, 0.2f, -0.4f, 1.9f, 1.9f, 0.25f, PINK);
					d.pop();
				}
			}
			case "bunny" -> {
				int band = 0xFFF28CB4;
				for (int i = 0; i <= 28; i++) {
					float a = MathHelper.PI * i / 28;
					d.ball(MathHelper.cos(a) * 4.6f, -3.6f - MathHelper.sin(a) * 5.0f, 0, 0.55f, 0.55f, 0.9f, band);
				}
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 1.9f, -8.6f, 0);
					d.rotZ(s * (10 + 4 * MathHelper.sin(t * 0.08f + s)));
					d.rotX(-8);
					d.ball(0, -4.4f, 0, 1.25f, 4.4f, 0.65f, fur(0xFFF7F7FA, 0.08f));
					d.ball(0, -4.2f, -0.5f, 0.7f, 3.4f, 0.25f, PINK);
					d.pop();
				}
			}
			case "crown" -> {
				int g = GOLD, g2 = 0xFFC9921E;
				d.tube(0, -7.8f, 0, 4.8f, -10.2f, 5.0f, g2, g, false);
				d.ring(0, -7.9f, 0, 4.85f, 0.45f, (u, v) -> g2);
				d.ring(0, -10.2f, 0, 5.0f, 0.3f, (u, v) -> g);
				for (int k = 0; k < 8; k++) {
					float a = k * MathHelper.TAU / 8;
					float cx = MathHelper.cos(a) * 5.0f, cz = MathHelper.sin(a) * 5.0f;
					d.tube(cx, -10.2f, cz, 0.85f, -12.6f, 0.05f, g, 0xFFFFE08A, true);
					d.ball(cx, -12.8f, cz, 0.45f, 0.45f, 0.45f, WHITE);
				}
				d.ball(0, -9.0f, -5.05f, 0.9f, 0.9f, 0.4f, 0xFFE0384A);
				for (int s = -1; s <= 1; s += 2) d.ball(s * 3.3f, -9.0f, -3.85f, 0.6f, 0.6f, 0.3f, 0xFF3F7FE8);
			}
			case "tophat" -> {
				int b = 0xFF1C1C22;
				d.tube(0, -8.1f, 0, 6.4f, -8.7f, 6.2f, b, b, true);
				d.tube(0, -8.7f, 0, 3.9f, -16.4f, 4.2f, 0xFF2A2A32, 0xFF1F1F26, true);
				d.tube(0, -9.0f, 0, 3.98f, -10.4f, 4.03f, 0xFFB3243A, 0xFF8E1A2C, false);
			}
			case "santa" -> {
				int red = 0xFFD12A2A, dark = 0xFFA51C1C;
				d.ring(0, -8.3f, 0, 5.6f, 1.1f, fur(0xFFF8F8F8, 0.06f));
				d.ballPart(0, -8.6f, 0, 5.6f, 1.8f, 5.6f, 0f, 0.5f, (u, v) -> red);
				d.push();
				d.translate(0, -9.6f, 0);
				d.rotX(-30 - 5 * MathHelper.sin(t * 0.1f));
				d.tube(0, 0, 0, 4.3f, -5f, 2.6f, red, red, false);
				d.push();
				d.translate(0, -5f, 0);
				d.rotX(-35);
				d.tube(0, 0, 0, 2.6f, -4.5f, 0.3f, red, dark, true);
				d.ball(0, -4.8f, 0, 1.5f, 1.5f, 1.5f, fur(0xFFFFFFFF, 0.12f));
				d.pop();
				d.pop();
			}
			case "propeller" -> {
				d.ballPart(0, -7.8f, 0, 5.8f, 3.2f, 5.8f, 0f, 0.5f,
						(u, v) -> ((int) (u * 4)) % 2 == 0 ? 0xFFE0384A : 0xFF3F7FE8);
				d.ball(0, -7.9f, -5.6f, 4.6f, 0.35f, 3.0f, 0xFFF2C14E);
				d.tube(0, -10.9f, 0, 0.35f, -12.2f, 0.35f, 0xFF9A9AA2, 0xFF9A9AA2, true);
				d.ball(0, -12.3f, 0, 0.6f, 0.4f, 0.6f, 0xFFF2C14E);
				d.push();
				d.translate(0, -12.3f, 0);
				d.rotY(t * 25f);
				d.ball(3.2f, 0, 0, 3.0f, 0.18f, 0.9f, 0xFFF2C14E);
				d.ball(-3.2f, 0, 0, 3.0f, 0.18f, 0.9f, 0xFF4CC38A);
				d.pop();
			}
			case "headphones" -> {
				int band = 0xFF23232A, cup = 0xFFF28CB4;
				for (int i = 0; i <= 30; i++) {
					float a = MathHelper.PI * i / 30;
					d.ball(MathHelper.cos(a) * 4.9f, -4.0f - MathHelper.sin(a) * 5.2f, 0, 0.6f, 0.6f, 1.0f, band);
				}
				for (int s = -1; s <= 1; s += 2) {
					d.ball(s * 5.1f, -3.6f, 0, 1.2f, 2.3f, 2.3f, cup);
					d.ball(s * 4.5f, -3.6f, 0, 0.6f, 2.0f, 2.0f, band);
				}
			}
			case "halo" -> {
				d.glow(true);
				d.ring(0, -11.6f + 0.5f * MathHelper.sin(t * 0.1f), 0, 3.9f, 0.5f, (u, v) -> 0xFFFFE58A);
				d.glow(false);
			}
			default -> {}
		}
	}

	// ==================================================================== ботинки (на одну ногу)

	private static void shoe(Draw d, float top, int c, int sole) {
		d.box(-2.35f, top, -2.35f, 2.35f, 11.7f, 2.35f, c);
		d.ball(0, 10.9f, -2.1f, 2.3f, 1.35f, 1.6f, c);
		d.box(-2.45f, 11.6f, -3.6f, 2.45f, 12.4f, 2.5f, sole);
	}

	private static void cuff(Draw d, float y0, float y1, int c) {
		d.box(-2.5f, y0, -2.5f, 2.5f, y1, 2.5f, c);
	}

	static void boot(Draw d, String id) {
		switch (id) {
			case "valenki" -> {
				shoe(d, 5.8f, 0xFF8D8D97, 0xFF6C6C76);
				cuff(d, 5.4f, 6.6f, 0xFF7A7A84);
			}
			case "sneakers" -> {
				shoe(d, 9.3f, 0xFFF4F4F7, 0xFF3A3A42);
				cuff(d, 10.2f, 10.8f, 0xFFE0384A);
				for (int i = 0; i < 3; i++) d.box(-1.0f, 9.4f + i * 0.6f, -3.25f - i * 0.15f, 1.0f, 9.7f + i * 0.6f, -2.9f - i * 0.15f, 0xFFE0384A);
			}
			case "cowboy" -> {
				shoe(d, 6.6f, 0xFF8A5A33, 0xFF4E321C);
				d.box(-1.8f, 12.0f, 1.0f, 1.8f, 12.9f, 2.6f, 0xFF4E321C);
				cuff(d, 7.3f, 7.9f, 0xFFC9A04F);
				d.ball(0, 9.5f, -2.5f, 0.6f, 0.6f, 0.2f, 0xFFC9A04F);
			}
			case "rain" -> shoe(d, 6.0f, 0xFFF7C928, 0xFF2E2E34);
			case "slippers" -> {
				d.box(-2.4f, 9.6f, -2.4f, 2.4f, 11.6f, 2.4f, 0xFFF59AC0);
				d.ball(0, 11.0f, -0.6f, 3.0f, 1.6f, 3.5f, fur(0xFFF59AC0, 0.06f));
				d.ball(0, 9.6f, -3.4f, 1.0f, 1.0f, 1.0f, fur(0xFFFFFFFF, 0.15f));
			}
			case "gold" -> {
				shoe(d, 8.2f, GOLD, 0xFFB07F1A);
				cuff(d, 8.0f, 8.7f, 0xFFFFE08A);
			}
			default -> {}
		}
	}

	// ==================================================================== спина

	private static void straps(Draw d, int c) {
		for (int s = -1; s <= 1; s += 2) {
			d.box(s * 1.8f, -0.35f, -2.3f, s * 3.0f, 0.35f, 2.4f, c);
			d.box(s * 1.8f, 0.3f, -2.4f, s * 3.0f, 7.0f, -2.05f, c);
		}
	}

	static void back(Draw d, String id, float t, float speed) {
		switch (id) {
			case "backpack", "cat_pack" -> {
				boolean cat = id.equals("cat_pack");
				int c = cat ? 0xFF2C2C33 : 0xFF3A6FD8, c2 = cat ? 0xFF3B3B44 : 0xFF5A8CF0, strap = cat ? 0xFF19191D : 0xFF2A4FA0;
				straps(d, strap);
				d.ball(0, 5.6f, 3.7f, 3.6f, 4.7f, 1.9f, grad(shade(c, 1.1f), shade(c, 0.85f)));
				d.ball(0, 7.6f, 5.3f, 2.6f, 1.7f, 0.8f, c2);
				d.ball(0, 2.4f, 4.4f, 3.0f, 1.6f, 1.2f, c2);
				if (cat) {
					for (int s = -1; s <= 1; s += 2) {
						d.tube(s * 2.2f, 1.6f, 3.7f, 1.2f, -1.6f, 0.05f, c, c, true);
						eye(d, s * 1.1f, 6.4f, 6.0f, 0.55f);
					}
					d.ball(0, 7.6f, 6.05f, 0.4f, 0.3f, 0.2f, PINK);
				}
			}
			case "chest_pack" -> {
				int wood = 0xFFA4733B, dark = 0xFF6E4A22;
				straps(d, dark);
				d.box(-3.8f, 1f, 2f, 3.8f, 9.5f, 6.5f, wood);
				d.box(-3.9f, 4.0f, 1.9f, 3.9f, 4.6f, 6.6f, dark);
				d.box(-0.8f, 3.6f, 6.5f, 0.8f, 5.6f, 6.9f, 0xFFD8D8DE);
			}
			case "jetpack" -> {
				int m = 0xFFA4AAB4, red = 0xFFD12A2A;
				d.box(-2.8f, 2f, 2f, 2.8f, 8f, 3f, 0xFF6E747E);
				for (int s = -1; s <= 1; s += 2) {
					float x = s * 2.0f;
					d.tube(x, 2.5f, 4.4f, 1.6f, 8.8f, 1.6f, shade(m, 1.1f), shade(m, 0.85f), false);
					d.ball(x, 2.5f, 4.4f, 1.6f, 1.4f, 1.6f, red);
					d.tube(x, 8.8f, 4.4f, 1.2f, 10.0f, 0.9f, 0xFF4A4E56, 0xFF4A4E56, false);
				}
				d.glow(true);
				float f = 2.4f + 1.0f * Math.abs(MathHelper.sin(t * 0.9f)) + speed * 3f;
				for (int s = -1; s <= 1; s += 2) {
					d.tube(s * 2.0f, 10.0f, 4.4f, 0.9f, 10.0f + f, 0.05f, 0xFFFFE47A, 0xFFFF6A1E, false);
				}
				d.glow(false);
			}
			case "angel" -> {
				float flap = 24 + 10 * MathHelper.sin(t * 0.12f);
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 1.4f, 2.6f, 2.4f);
					d.rotY(-s * flap);
					d.scale(s, 1, 1);
					angelWing(d);
					d.pop();
				}
			}
			case "dragon" -> {
				float flap = 30 + 14 * MathHelper.sin(t * 0.09f);
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 1.4f, 2.6f, 2.4f);
					d.rotY(-s * flap);
					d.scale(s, 1, 1);
					dragonWing(d, 0xFF3B1E4A, 0xFF8A4FC0, 0xFF5A2E80, 1.35f);
					d.pop();
				}
			}
			default -> {}
		}
	}

	/** Крыло ангела из перьев трёх рядов: короткие сверху, длинные маховые снизу. */
	private static void angelWing(Draw d) {
		int base = 0xFFFFFFFF, tip = 0xFFD9E3F2;
		// длинные маховые
		for (int k = 0; k < 11; k++) {
			float a = -40 + k * 10;
			float len = 13f + 6f * MathHelper.sin(k / 10f * MathHelper.PI) - k * 0.5f;
			d.push();
			d.translate(1.0f, 0.5f, 0.3f + k * 0.04f);
			d.rotZ(a);
			d.feather(len, 3.0f, base, tip);
			d.pop();
		}
		for (int k = 0; k < 8; k++) {
			float a = -35 + k * 11;
			d.push();
			d.translate(0.8f, 0.3f, -0.1f);
			d.rotZ(a);
			d.feather(8.5f + 2f * MathHelper.sin(k / 7f * MathHelper.PI), 2.8f, base, mix(base, tip, 0.5f));
			d.pop();
		}
		d.ball(3.0f, 0.0f, -0.2f, 3.6f, 2.0f, 0.6f, fur(0xFFFFFFFF, 0.04f));
	}

	/** Крыло дракона: кости веером и перепонка между ними. */
	private static void dragonWing(Draw d, int bone, int mem, int memDark, float size) {
		float[] ang = {-35, -5, 22, 48};
		float[] len = {12, 13, 11, 8};
		float px = 0, py = 0;
		float[] tx = new float[4], ty = new float[4];
		for (int i = 0; i < 4; i++) {
			float a = ang[i] * MathHelper.RADIANS_PER_DEGREE;
			tx[i] = MathHelper.cos(a) * len[i] * size;
			ty[i] = MathHelper.sin(a) * len[i] * size;
		}
		// перепонка
		for (int i = 0; i < 3; i++) {
			float mx = (tx[i] + tx[i + 1]) * 0.42f, my = (ty[i] + ty[i + 1]) * 0.42f + 1.2f * size;
			d.quad(px, py, 0.1f, tx[i], ty[i], 0.1f, mx, my, 0.1f, tx[i + 1], ty[i + 1], 0.1f, memDark, mem, mix(mem, memDark, 0.4f), mem);
		}
		// кости
		for (int i = 0; i < 4; i++) {
			d.push();
			d.rotZ(ang[i] - 90);
			d.tube(0, 0, 0, 0.35f * size, len[i] * size, 0.12f * size, bone, bone, false);
			d.pop();
		}
		d.push();
		d.rotZ(-120);
		d.tube(0, 0, 0, 0.3f * size, 2.5f * size, 0.02f, bone, bone, true);
		d.pop();
	}

	// ==================================================================== питомцы

	/** Нога: от бедра (top) вниз до земли, качается на ходу. */
	private static void leg(Draw d, float x, float z, float top, float r, float ang, int c) {
		d.push();
		d.translate(x, top, z);
		d.rotX(ang);
		d.tube(0, 0, 0, r, 24f - top - r * 0.6f, r * 0.85f, c, shade(c, 0.85f), false);
		d.ball(0, 24f - top - r * 0.6f, -r * 0.2f, r * 1.05f, r * 0.65f, r * 1.25f, shade(c, 0.9f));
		d.pop();
	}

	static void pet(Draw d, String id, float t, float limb, float speed) {
		float amt = Math.min(1f, speed);
		float walk = MathHelper.sin(limb) * amt * 35f;
		float bob = Math.abs(MathHelper.sin(limb)) * amt * 0.5f;
		switch (id) {
			case "pug" -> {
				int fawn = 0xFFDDBE8F, mask = 0xFF2E2622;
				leg(d, -1.5f, -2.3f, 20.3f, 0.8f, walk, fawn);
				leg(d, 1.5f, -2.3f, 20.3f, 0.8f, -walk, fawn);
				leg(d, -1.5f, 2.6f, 20.3f, 0.85f, -walk, fawn);
				leg(d, 1.5f, 2.6f, 20.3f, 0.85f, walk, fawn);
				d.push();
				d.translate(0, -bob, 0);
				d.ball(0, 18.6f, 0.4f, 2.7f, 2.5f, 3.9f, fur(fawn, 0.05f));
				d.ring(0, 16.4f, 4.0f, 0.75f, 0.38f, (u, v) -> fawn);
				d.push();
				d.translate(0, 17.2f, -3.2f);
				d.rotZ(5 * MathHelper.sin(t * 0.05f));
				d.ball(0, -1.3f, -1.2f, 2.6f, 2.4f, 2.3f, fur(fawn, 0.05f));
				d.ball(0, -0.4f, -3.2f, 1.6f, 1.15f, 1.0f, mask);
				d.ball(0, -0.9f, -4.1f, 0.55f, 0.38f, 0.3f, BLACK);
				for (int s = -1; s <= 1; s += 2) {
					eye(d, s * 1.15f, -1.9f, -3.15f, 0.5f);
					d.push();
					d.translate(s * 2.0f, -3.0f, -1.0f);
					d.rotZ(s * 35);
					d.ball(0, 0.8f, 0, 0.7f, 1.2f, 0.45f, mask);
					d.pop();
				}
				d.pop();
				d.pop();
			}
			case "petrik" -> {
				int furC = 0xFFF2F2F4, grey = 0xFFBFBFC8;
				float hop = Math.abs(MathHelper.sin(limb * 0.8f)) * amt * 3.2f;
				d.push();
				d.translate(0, -hop, 0);
				d.ball(0, 19.8f, 0.8f, 2.4f, 2.6f, 3.0f, fur(furC, 0.04f));
				for (int s = -1; s <= 1; s += 2) {
					d.ball(s * 1.7f, 21.2f, 2.0f, 1.2f, 1.8f, 2.0f, fur(grey, 0.04f));
					d.ball(s * 1.6f, 23.4f, 1.8f, 0.8f, 0.6f, 1.8f, furC);
					d.ball(s * 0.9f, 23.2f, -1.7f, 0.6f, 0.8f, 0.9f, furC);
				}
				d.ball(0, 19.6f, 3.9f, 1.1f, 1.1f, 1.1f, fur(0xFFFFFFFF, 0.1f));
				d.push();
				d.translate(0, 16.4f, -2.4f);
				d.rotX(4 * MathHelper.sin(t * 0.07f));
				d.ball(0, 0, 0, 2.0f, 1.9f, 1.9f, fur(furC, 0.04f));
				for (int s = -1; s <= 1; s += 2) {
					d.ball(s * 0.9f, 0.7f, -1.3f, 0.9f, 0.7f, 0.7f, furC);
					eye(d, s * 1.05f, -0.3f, -1.55f, 0.42f);
					d.push();
					d.translate(s * 0.8f, -1.5f, 0.2f);
					d.rotZ(s * (12 + 5 * MathHelper.sin(t * 0.06f + s)));
					d.rotX(-10);
					d.ball(0, -2.6f, 0, 0.7f, 2.7f, 0.4f, s < 0 ? grey : furC);
					d.ball(0, -2.5f, -0.3f, 0.35f, 2.0f, 0.15f, PINK);
					d.pop();
				}
				d.ball(0, 0.4f, -1.95f, 0.3f, 0.22f, 0.15f, PINK);
				d.pop();
				d.pop();
			}
			case "cat" -> {
				int o = 0xFFE89A3C, o2 = 0xFFC7702A, w = 0xFFFFF4E4;
				Draw.Paint stripes = (u, v) -> ((int) (u * 12)) % 2 == 0 ? o : o2;
				leg(d, -1.2f, -2.6f, 20.0f, 0.65f, walk, o);
				leg(d, 1.2f, -2.6f, 20.0f, 0.65f, -walk, o);
				leg(d, -1.2f, 2.6f, 20.0f, 0.7f, -walk, o);
				leg(d, 1.2f, 2.6f, 20.0f, 0.7f, walk, o);
				d.push();
				d.translate(0, -bob, 0);
				d.ball(0, 19.0f, 0.2f, 1.9f, 1.9f, 3.8f, stripes);
				d.ball(0, 20.0f, -1.0f, 1.4f, 1.2f, 2.0f, w);
				for (int i = 0; i < 6; i++) {
					float a = (40 + i * 12 + 6 * MathHelper.sin(t * 0.1f + i * 0.4f)) * MathHelper.RADIANS_PER_DEGREE;
					d.ball(0, 18.6f - MathHelper.sin(a) * i * 0.9f, 3.6f + MathHelper.cos(a) * i * 0.6f, 0.5f, 0.5f, 0.5f, i == 5 ? o2 : o);
				}
				d.ball(0, 16.0f, -3.9f, 2.1f, 1.9f, 1.9f, stripes);
				d.ball(0, 16.9f, -5.4f, 1.0f, 0.7f, 0.6f, w);
				d.ball(0, 16.5f, -5.95f, 0.3f, 0.22f, 0.15f, PINK);
				for (int s = -1; s <= 1; s += 2) {
					eye(d, s * 0.95f, 15.6f, -5.5f, 0.42f);
					d.tube(s * 1.3f, 14.6f, -3.8f, 0.8f, 12.6f, 0.05f, o, o2, true);
				}
				d.pop();
			}
			case "fox" -> {
				int o = 0xFFE5732A, w = 0xFFF7F2EA, b = 0xFF2A1E18;
				leg(d, -1.2f, -2.6f, 20.0f, 0.6f, walk, b);
				leg(d, 1.2f, -2.6f, 20.0f, 0.6f, -walk, b);
				leg(d, -1.2f, 2.6f, 20.0f, 0.65f, -walk, b);
				leg(d, 1.2f, 2.6f, 20.0f, 0.65f, walk, b);
				d.push();
				d.translate(0, -bob, 0);
				d.ball(0, 18.9f, 0.2f, 2.0f, 2.0f, 3.9f, fur(o, 0.05f));
				d.ball(0, 20.0f, -1.6f, 1.4f, 1.1f, 1.9f, w);
				d.push();
				d.translate(0, 18.0f, 3.6f);
				d.rotX(-35 + 8 * MathHelper.sin(t * 0.12f));
				d.ball(0, 0, 2.8f, 1.6f, 1.6f, 3.2f, (u, v) -> v > 0.75f ? w : o);
				d.ball(0, 0, 5.6f, 1.0f, 1.0f, 0.9f, w);
				d.pop();
				d.ball(0, 15.8f, -4.0f, 2.2f, 1.9f, 1.9f, fur(o, 0.05f));
				d.push();
				d.translate(0, 16.6f, -5.3f);
				d.rotX(-90);
				d.tube(0, 0, 0, 1.1f, 2.4f, 0.3f, w, w, true);
				d.pop();
				d.ball(0, 16.6f, -7.8f, 0.35f, 0.3f, 0.3f, b);
				for (int s = -1; s <= 1; s += 2) {
					eye(d, s * 0.95f, 15.3f, -5.6f, 0.4f);
					d.tube(s * 1.3f, 14.3f, -3.9f, 0.9f, 11.9f, 0.05f, o, b, true);
				}
				d.pop();
			}
			case "penguin" -> {
				int b = 0xFF1E2230, w = 0xFFF7F7F9, y = 0xFFF2A72E;
				float sway = MathHelper.sin(limb) * amt * 10f;
				d.push();
				d.translate(0, 24f, 0);
				d.rotZ(sway);
				d.translate(0, -24f, 0);
				for (int s = -1; s <= 1; s += 2) d.ball(s * 1.2f, 23.6f, -1.0f, 0.9f, 0.4f, 1.5f, y);
				d.ball(0, 19.2f, 0, 2.7f, 4.2f, 2.6f, (u, v) -> {
					float fz = MathHelper.sin(u * MathHelper.TAU);
					return fz < -0.45f && v > 0.2f ? w : b;
				});
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 2.5f, 17.2f, 0);
					d.rotZ(s * (12 + Math.abs(sway)));
					d.ball(0, 2.0f, 0, 0.5f, 2.6f, 1.2f, b);
					d.pop();
				}
				d.ball(0, 14.0f, 0, 2.1f, 2.0f, 2.0f, b);
				for (int s = -1; s <= 1; s += 2) eye(d, s * 0.8f, 13.6f, -1.8f, 0.38f);
				d.push();
				d.translate(0, 14.6f, -1.8f);
				d.rotX(-90);
				d.tube(0, 0, 0, 0.6f, 1.4f, 0.05f, y, y, true);
				d.pop();
				d.pop();
			}
			case "dragon" -> {
				int g = 0xFF3FAE6A, g2 = 0xFF2C8050, belly = 0xFFF2D27A;
				d.push();
				d.translate(0, -10f + 1.2f * MathHelper.sin(t * 0.1f), 0);
				float flap = 30 * MathHelper.sin(t * 0.45f);
				d.ball(0, 19.4f, 0.4f, 1.8f, 1.8f, 3.0f, (u, v) -> v > 0.6f ? belly : g);
				for (int i = 0; i < 6; i++) d.ball(0, 19.4f + i * 0.2f, 3.2f + i * 0.8f, 0.9f - i * 0.12f, 0.9f - i * 0.12f, 0.8f, g2);
				d.ball(0, 16.5f, -2.9f, 1.8f, 1.6f, 1.7f, g);
				d.ball(0, 17.0f, -4.5f, 1.1f, 0.9f, 1.2f, g);
				for (int s = -1; s <= 1; s += 2) {
					eye(d, s * 0.9f, 16.0f, -4.3f, 0.42f);
					d.push();
					d.translate(s * 0.9f, 15.0f, -2.4f);
					d.rotX(30);
					d.tube(0, 0, 0, 0.35f, -1.8f, 0.03f, 0xFFF7F0D8, 0xFFF7F0D8, true);
					d.pop();
					d.push();
					d.translate(s * 1.3f, 18.0f, 0.2f);
					d.scale(s, 1, 1);
					d.rotZ(-(15 + flap));
					d.rotX(90);
					dragonWing(d, g2, 0xFF8FD8A8, 0xFF5FB582, 0.45f);
					d.pop();
				}
				d.pop();
			}
			case "bee" -> {
				int y = 0xFFF5C524, b = 0xFF2A2420;
				d.push();
				d.translate(0, -10f + 1.0f * MathHelper.sin(t * 0.13f), 0);
				d.push();
				d.translate(0, 18.8f, 0.6f);
				d.rotX(90);
				d.ball(0, 0, 0, 1.9f, 2.6f, 1.9f, (u, v) -> ((int) (v * 6)) % 2 == 0 ? y : b);
				d.pop();
				d.ball(0, 18.4f, -2.2f, 1.4f, 1.4f, 1.3f, b);
				for (int s = -1; s <= 1; s += 2) {
					eye(d, s * 0.7f, 18.0f, -3.3f, 0.35f);
					d.tube(s * 0.5f, 17.2f, -2.8f, 0.12f, 15.6f, 0.12f, b, b, false);
					d.ball(s * 0.6f, 15.5f, -3.0f, 0.3f, 0.3f, 0.3f, b);
					d.push();
					d.translate(s * 0.6f, 17.0f, 0.4f);
					d.rotZ(-s * (25 + 30 * MathHelper.sin(t * 1.7f)));
					d.ball(s * 2.0f, 0, 0, 2.2f, 0.12f, 1.1f, 0xCCEAF4FF);
					d.pop();
				}
				d.pop();
			}
			default -> {}
		}
	}
}
