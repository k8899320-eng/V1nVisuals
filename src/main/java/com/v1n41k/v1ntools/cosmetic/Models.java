package com.v1n41k.v1ntools.cosmetic;

import net.minecraft.util.math.MathHelper;

/**
 * Модели косметики. Координаты в пикселях скина:
 * голова: x -4..4, y -8..0 (минус — вверх), z -4..4 (лицо смотрит в -z);
 * тело: x -4..4, y 0..12, z -2..2 (спина в +z); нога: x -2..2, y 0..12, z -2..2.
 */
final class Models {
	private Models() {}

	/** Кубик и его зеркальная копия по X. */
	private static void sym(Draw d, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
		d.box(x0, y0, z0, x1, y1, z1, c);
		d.box(-x0, y0, z0, -x1, y1, z1, c);
	}

	// ==================================================================== шапки

	static void hat(Draw d, String id, float t) {
		switch (id) {
			case "ushanka" -> {
				int fur = 0xFF6B4A2F, top = 0xFF4E3522;
				d.box(-4.6f, -10.2f, -4.6f, 4.6f, -8f, 4.6f, top);
				d.box(-5.2f, -8.8f, -5.2f, 5.2f, -7.0f, 5.2f, fur);
				sym(d, 4.2f, -7.0f, -2.6f, 5.3f, -2.4f, 2.6f, fur);
				d.box(-4.6f, -7.0f, 4.2f, 4.6f, -4.6f, 5.3f, fur);
				d.box(-0.9f, -8.6f, -5.6f, 0.9f, -7.2f, -5.2f, 0xFFE8B84A);
			}
			case "cat_white", "cat_black" -> {
				boolean w = id.equals("cat_white");
				int c = w ? 0xFFF4F4F6 : 0xFF232327, in = w ? 0xFFF5A6B8 : 0xFFE08A9E;
				d.box(-4.5f, -8.9f, -4.5f, 4.5f, -7.7f, 4.5f, c);
				for (int s = -1; s <= 1; s += 2) {
					d.box(s * 1.2f, -10.2f, -1f, s * 4.3f, -8.9f, 1f, c);
					d.box(s * 1.8f, -11.4f, -0.8f, s * 3.9f, -10.2f, 0.8f, c);
					d.box(s * 2.5f, -12.4f, -0.6f, s * 3.6f, -11.4f, 0.6f, c);
					d.box(s * 2.0f, -10.8f, -1.15f, s * 3.4f, -9.0f, -0.9f, in);
				}
			}
			case "mouse_white", "mouse_black" -> {
				boolean w = id.equals("mouse_white");
				int c = w ? 0xFFE9E9EE : 0xFF2A2A2F, in = 0xFFF2A0B4;
				d.box(-4.5f, -8.9f, -4.5f, 4.5f, -7.7f, 4.5f, c);
				for (int s = -1; s <= 1; s += 2) {
					d.box(s * 2.0f, -11.6f, -0.5f, s * 6.4f, -9.0f, 0.5f, c);
					d.box(s * 2.6f, -12.6f, -0.5f, s * 5.8f, -8.4f, 0.5f, c);
					d.box(s * 3.4f, -13.2f, -0.5f, s * 5.0f, -8.0f, 0.5f, c);
					d.box(s * 2.8f, -12.0f, -0.65f, s * 5.6f, -9.0f, -0.5f, in);
				}
			}
			case "bunny" -> {
				int band = 0xFFF28CB4, ear = 0xFFF7F7F9, in = 0xFFF5A6B8;
				d.box(-4.6f, -8.7f, -0.7f, 4.6f, -8.0f, 0.7f, band);
				sym(d, 4.0f, -8.0f, -0.7f, 4.6f, -4.5f, 0.7f, band);
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 2.2f, -8.5f, 0);
					d.rotZ(s * (8 + 3 * MathHelper.sin(t * 0.08f + s)));
					d.box(-1.1f, -8f, -0.5f, 1.1f, 0, 0.5f, ear);
					d.box(-0.6f, -7f, -0.65f, 0.6f, -0.6f, -0.5f, in);
					d.pop();
				}
			}
			case "crown" -> {
				int g = 0xFFF2C14E;
				d.box(-4.5f, -9.6f, -4.5f, 4.5f, -8f, -3.9f, g);
				d.box(-4.5f, -9.6f, 3.9f, 4.5f, -8f, 4.5f, g);
				sym(d, 3.9f, -9.6f, -4.5f, 4.5f, -8f, 4.5f, g);
				for (int i = -1; i <= 1; i++) {
					float x = i * 3.2f;
					d.box(x - 0.6f, -11.2f, -4.5f, x + 0.6f, -9.6f, -3.9f, g);
					d.box(x - 0.6f, -11.2f, 3.9f, x + 0.6f, -9.6f, 4.5f, g);
					sym(d, 3.9f, -11.2f, x - 0.6f, 4.5f, -9.6f, x + 0.6f, g);
				}
				d.box(-0.7f, -9.3f, -4.8f, 0.7f, -8.3f, -4.5f, 0xFFE0384A);
				sym(d, 2.3f, -9.2f, -4.7f, 3.1f, -8.4f, -4.5f, 0xFF3F7FE8);
			}
			case "tophat" -> {
				int b = 0xFF1C1C21;
				d.box(-6f, -8.7f, -6f, 6f, -8f, 6f, b);
				d.box(-3.7f, -15.5f, -3.7f, 3.7f, -8.7f, 3.7f, 0xFF26262C);
				d.box(-3.8f, -10.2f, -3.8f, 3.8f, -9.0f, 3.8f, 0xFFB3243A);
			}
			case "santa" -> {
				int red = 0xFFD12A2A, white = 0xFFF7F7F7;
				d.box(-4.7f, -9.2f, -4.7f, 4.7f, -7.6f, 4.7f, white);
				d.box(-4.1f, -11f, -4.1f, 4.1f, -9.2f, 4.1f, red);
				d.push();
				d.translate(0, -11f, 0);
				d.rotX(-35 - 4 * MathHelper.sin(t * 0.12f));
				d.box(-3f, -2.5f, -3f, 3f, 0, 3f, red);
				d.box(-2f, -5f, -2f, 2f, -2.5f, 2f, red);
				d.box(-1.1f, -7f, -1.1f, 1.1f, -5f, 1.1f, red);
				d.box(-1.5f, -9f, -1.5f, 1.5f, -6.6f, 1.5f, white);
				d.pop();
			}
			case "propeller" -> {
				d.box(-4.5f, -9.1f, -4.5f, 0, -7.8f, 4.5f, 0xFFE0384A);
				d.box(0, -9.1f, -4.5f, 4.5f, -7.8f, 4.5f, 0xFF3F7FE8);
				d.box(-4.5f, -8.2f, -8f, 4.5f, -7.8f, -4.5f, 0xFFF2C14E);
				d.box(-0.4f, -10.8f, -0.4f, 0.4f, -9.1f, 0.4f, 0xFF888890);
				d.push();
				d.translate(0, -10.9f, 0);
				d.rotY(t * 25f);
				d.box(-5.5f, -0.4f, -0.7f, 5.5f, 0, 0.7f, 0xFFF2C14E);
				d.box(-0.7f, -0.4f, -5.5f, 0.7f, 0, 5.5f, 0xFF4CC38A);
				d.pop();
			}
			case "headphones" -> {
				int b = 0xFF202026, cup = 0xFFF28CB4;
				d.box(-4.8f, -9.0f, -0.8f, 4.8f, -8.3f, 0.8f, b);
				sym(d, 4.2f, -8.3f, -0.8f, 4.8f, -6.0f, 0.8f, b);
				sym(d, 4.0f, -6.2f, -2.0f, 5.6f, -2.0f, 2.0f, cup);
				sym(d, 5.6f, -5.6f, -1.4f, 5.9f, -2.6f, 1.4f, b);
			}
			case "halo" -> {
				d.glow(true);
				d.push();
				d.translate(0, -11.5f + 0.5f * MathHelper.sin(t * 0.1f), 0);
				d.rotY(t * 2f);
				int g = 0xFFFFE27A;
				d.box(-4f, -0.4f, -4f, 4f, 0.4f, -3f, g);
				d.box(-4f, -0.4f, 3f, 4f, 0.4f, 4f, g);
				sym(d, 3f, -0.4f, -3f, 4f, 0.4f, 3f, g);
				d.pop();
				d.glow(false);
			}
			default -> {}
		}
	}

	// ==================================================================== ботинки (на одну ногу)

	static void boot(Draw d, String id) {
		switch (id) {
			case "valenki" -> {
				d.box(-2.4f, 6.5f, -2.4f, 2.4f, 12.3f, 2.4f, 0xFF8D8D95);
				d.box(-2.55f, 6.2f, -2.55f, 2.55f, 7.3f, 2.55f, 0xFF6E6E76);
			}
			case "sneakers" -> {
				d.box(-2.3f, 9.4f, -2.7f, 2.3f, 12.0f, 2.3f, 0xFFF4F4F6);
				d.box(-2.4f, 11.6f, -2.9f, 2.4f, 12.4f, 2.4f, 0xFF3A3A42);
				d.box(-2.45f, 10.2f, -1.6f, 2.45f, 10.9f, 1.2f, 0xFFE0384A);
				d.box(-1.0f, 9.2f, -2.8f, 1.0f, 10.0f, -2.6f, 0xFFE0384A);
			}
			case "cowboy" -> {
				d.box(-2.35f, 6.8f, -2.35f, 2.35f, 12.2f, 2.35f, 0xFF8A5A33);
				d.box(-1.9f, 10.4f, -3.6f, 1.9f, 12.2f, -2.3f, 0xFF8A5A33);
				d.box(-2.4f, 12.0f, -3.7f, 2.4f, 12.5f, 2.4f, 0xFF4E321C);
				d.box(-2.45f, 7.6f, -2.45f, 2.45f, 8.2f, 2.45f, 0xFFC9A04F);
			}
			case "rain" -> {
				d.box(-2.4f, 6.0f, -2.4f, 2.4f, 12.2f, 2.4f, 0xFFF7C928);
				d.box(-2.5f, 11.8f, -2.7f, 2.5f, 12.5f, 2.5f, 0xFF2E2E34);
			}
			case "slippers" -> {
				d.box(-2.7f, 9.8f, -3.1f, 2.7f, 12.4f, 2.6f, 0xFFF59AC0);
				d.box(-1.0f, 9.3f, -3.5f, 1.0f, 10.8f, -2.6f, 0xFFFFFFFF);
			}
			case "gold" -> {
				d.box(-2.35f, 8.4f, -2.45f, 2.35f, 12.3f, 2.35f, 0xFFF2C14E);
				d.box(-2.45f, 8.2f, -2.55f, 2.45f, 8.9f, 2.45f, 0xFFC99520);
			}
			default -> {}
		}
	}

	// ==================================================================== спина

	static void back(Draw d, String id, float t, float speed) {
		switch (id) {
			case "backpack", "cat_pack" -> {
				boolean cat = id.equals("cat_pack");
				int c = cat ? 0xFF2A2A30 : 0xFF3A6FD8, c2 = cat ? 0xFF3A3A42 : 0xFF5A8CF0, strap = cat ? 0xFF18181C : 0xFF2A4FA0;
				d.box(-3.5f, 1f, 2f, 3.5f, 10f, 5f, c);
				d.box(-2.6f, 5.5f, 5f, 2.6f, 9.2f, 6f, c2);
				sym(d, 1.8f, -0.3f, -2.3f, 3.0f, 0.3f, 2.3f, strap);
				sym(d, 1.8f, 0.3f, -2.4f, 3.0f, 7.0f, -2.0f, strap);
				if (cat) {
					for (int s = -1; s <= 1; s += 2) {
						d.box(s * 1.2f, 0f, 2.6f, s * 3.4f, 1f, 4.4f, c);
						d.box(s * 1.8f, -0.9f, 2.9f, s * 3.0f, 0f, 4.1f, c);
					}
					sym(d, 0.8f, 6.6f, 6.0f, 1.8f, 7.6f, 6.2f, 0xFFF2D04E);
					d.box(-0.4f, 7.9f, 6.0f, 0.4f, 8.4f, 6.2f, 0xFFF2A0B4);
				} else {
					d.box(-1.2f, 0.2f, 3f, 1.2f, 1f, 4f, strap);
				}
			}
			case "chest_pack" -> {
				int wood = 0xFFA4733B, dark = 0xFF6E4A22;
				sym(d, 1.8f, -0.3f, -2.3f, 3.0f, 0.3f, 2.3f, dark);
				sym(d, 1.8f, 0.3f, -2.4f, 3.0f, 7.0f, -2.0f, dark);
				d.box(-3.8f, 1f, 2f, 3.8f, 9.5f, 6.5f, wood);
				d.box(-3.9f, 4.0f, 1.9f, 3.9f, 4.6f, 6.6f, dark);
				d.box(-0.8f, 3.6f, 6.5f, 0.8f, 5.6f, 6.9f, 0xFFD8D8DE);
			}
			case "jetpack" -> {
				int m = 0xFF9AA0AA, red = 0xFFD12A2A;
				d.box(-2.8f, 2f, 2f, 2.8f, 8f, 3f, 0xFF6E747E);
				for (int s = -1; s <= 1; s += 2) {
					d.box(s * 0.4f, 1.5f, 2.8f, s * 3.6f, 9.5f, 6f, m);
					d.box(s * 0.9f, 0.2f, 3.3f, s * 3.1f, 1.5f, 5.5f, red);
					d.box(s * 1.0f, 9.5f, 3.4f, s * 3.0f, 10.2f, 5.4f, 0xFF4A4E56);
				}
				d.glow(true);
				float f = 2.2f + 1.2f * Math.abs(MathHelper.sin(t * 0.9f)) + speed * 3f;
				for (int s = -1; s <= 1; s += 2) {
					d.box(s * 1.2f, 10.2f, 3.6f, s * 2.8f, 10.2f + f, 5.2f, 0xFFFF8A1E);
					d.box(s * 1.6f, 10.2f, 4.0f, s * 2.4f, 10.2f + f * 0.6f, 4.8f, 0xFFFFE47A);
				}
				d.glow(false);
			}
			case "angel", "dragon" -> {
				boolean angel = id.equals("angel");
				float flap = (angel ? 22 : 28) + (angel ? 10 : 14) * MathHelper.sin(t * (angel ? 0.12f : 0.09f));
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 1.2f, 2.5f, 2.2f);
					d.rotY(-s * flap);
					d.scale(s, 1, 1);
					if (angel) {
						int w = 0xFFF8F8FA, w2 = 0xFFE4E6EE;
						d.box(0, 0, 0, 10, 2, 0.8f, w);
						d.box(0.5f, 2, 0, 9.5f, 4, 0.8f, w2);
						d.box(1.5f, 4, 0, 8.5f, 6.5f, 0.8f, w);
						d.box(2.5f, 6.5f, 0, 7.5f, 9, 0.8f, w2);
						d.box(3.5f, 9, 0, 6.5f, 11, 0.8f, w);
					} else {
						int bone = 0xFF3B1E4A, mem = 0xFF7A3FA6;
						d.box(0, 0, 0, 11, 1.2f, 1f, bone);
						d.box(10, -1.5f, 0, 11.5f, 1.2f, 1f, bone);
						d.box(0.5f, 1.2f, 0.2f, 10.5f, 4, 0.7f, mem);
						d.box(1.5f, 4, 0.2f, 9.5f, 7, 0.7f, mem);
						d.box(3, 7, 0.2f, 8, 10, 0.7f, mem);
						d.box(3.5f, 1.2f, 0.1f, 4.2f, 9.5f, 0.8f, bone);
						d.box(7.2f, 1.2f, 0.1f, 7.9f, 9.5f, 0.8f, bone);
					}
					d.pop();
				}
			}
			default -> {}
		}
	}

	// ==================================================================== питомцы

	/** Питомец стоит на земле в точке (0, 24, 0) модели игрока и смотрит туда же, куда игрок. */
	static void pet(Draw d, String id, float t, float limb, float speed) {
		float walk = MathHelper.sin(limb * 1.2f) * Math.min(1f, speed * 1.6f) * 40f;
		switch (id) {
			case "pug" -> {
				int fawn = 0xFFD9B98A, black = 0xFF2B2420;
				legs(d, 1.7f, 2.6f, 21f, 1.6f, walk, fawn);
				d.box(-2.6f, 17f, -3.6f, 2.6f, 21.2f, 3.6f, fawn);
				d.box(-0.8f, 15.8f, 3.2f, 0.8f, 17.4f, 4.6f, fawn);
				d.box(-0.8f, 15.0f, 2.4f, 0.8f, 16.2f, 3.6f, fawn);
				d.push();
				d.translate(0, 0.3f * MathHelper.sin(t * 0.15f), 0);
				d.box(-2.8f, 13.8f, -7.0f, 2.8f, 19.0f, -2.8f, fawn);
				d.box(-1.7f, 16.4f, -7.9f, 1.7f, 18.8f, -7.0f, black);
				d.box(-0.7f, 16.4f, -8.1f, 0.7f, 17.2f, -7.9f, 0xFF111111);
				sym(d, 0.9f, 15.0f, -7.1f, 1.9f, 16.0f, -6.9f, 0xFF111111);
				sym(d, 2.3f, 13.5f, -6.2f, 3.3f, 16.0f, -4.4f, black);
				d.pop();
			}
			case "petrik" -> {
				int fur = 0xFFF0F0F2, grey = 0xFFB9B9C2, pink = 0xFFF4A4B8;
				float hop = -Math.abs(MathHelper.sin(limb * 0.9f)) * 3.5f * Math.min(1f, speed * 2f);
				d.push();
				d.translate(0, hop, 0);
				d.box(-2.2f, 18.2f, -2.0f, 2.2f, 22.4f, 3.4f, fur);
				d.box(-2.7f, 19.4f, 0.8f, 2.7f, 23.2f, 4.0f, grey);
				sym(d, 0.5f, 21.0f, -2.6f, 1.5f, 24f, -1.4f, fur);
				sym(d, 1.0f, 23.0f, -0.2f, 2.5f, 24f, 3.8f, fur);
				d.box(-1.0f, 19.0f, 3.6f, 1.0f, 21.0f, 5.0f, 0xFFFFFFFF);
				d.box(-1.9f, 14.6f, -4.6f, 1.9f, 18.6f, -1.0f, fur);
				d.box(-0.4f, 16.4f, -4.8f, 0.4f, 17.0f, -4.6f, pink);
				sym(d, 0.8f, 15.4f, -4.7f, 1.6f, 16.2f, -4.5f, 0xFF1A1A1A);
				for (int s = -1; s <= 1; s += 2) {
					d.push();
					d.translate(s * 0.9f, 14.8f, -2.8f);
					d.rotZ(s * (10 + 4 * MathHelper.sin(t * 0.07f + s)));
					d.box(-0.6f, -5.0f, -0.4f, 0.6f, 0, 0.4f, s < 0 ? grey : fur);
					d.box(-0.3f, -4.4f, -0.55f, 0.3f, -0.4f, -0.4f, pink);
					d.pop();
				}
				d.pop();
			}
			case "cat" -> {
				int o = 0xFFE89A3C, o2 = 0xFFC9742A, w = 0xFFFFF4E4;
				legs(d, 1.2f, 2.8f, 21f, 1.2f, walk, o);
				d.box(-1.8f, 18f, -3.8f, 1.8f, 21f, 3.8f, o);
				d.box(-1.85f, 18.6f, -1f, 1.85f, 19.2f, 0f, o2);
				d.box(-1.85f, 18.6f, 1.4f, 1.85f, 19.2f, 2.4f, o2);
				d.push();
				d.translate(0, 18.6f, 3.6f);
				d.rotX(40 + 8 * MathHelper.sin(t * 0.1f));
				d.box(-0.5f, -6f, -0.5f, 0.5f, 0, 0.5f, o);
				d.pop();
				d.box(-2.2f, 14.6f, -6.6f, 2.2f, 18.6f, -3.0f, o);
				d.box(-1.0f, 16.8f, -7.0f, 1.0f, 18.4f, -6.6f, w);
				sym(d, 0.6f, 15.6f, -6.7f, 1.6f, 16.4f, -6.5f, 0xFF2F7A3A);
				sym(d, 0.8f, 13.4f, -5.2f, 2.0f, 14.6f, -4.0f, o);
			}
			case "fox" -> {
				int o = 0xFFE5732A, w = 0xFFF7F2EA, b = 0xFF2A1E18;
				legs(d, 1.3f, 2.8f, 21f, 1.2f, walk, b);
				d.box(-2.0f, 17.6f, -3.8f, 2.0f, 21f, 3.8f, o);
				d.box(-1.4f, 19.5f, -3.9f, 1.4f, 21.1f, -1.0f, w);
				d.push();
				d.translate(0, 18.4f, 3.6f);
				d.rotX(-60 + 6 * MathHelper.sin(t * 0.12f));
				d.box(-1.3f, -1.2f, 0, 1.3f, 1.2f, 6f, o);
				d.box(-1.3f, -1.2f, 6f, 1.3f, 1.2f, 7.5f, w);
				d.pop();
				d.box(-2.4f, 14.4f, -6.8f, 2.4f, 18.4f, -3.0f, o);
				d.box(-1.0f, 16.4f, -8.6f, 1.0f, 18.4f, -6.8f, w);
				d.box(-0.4f, 16.4f, -8.8f, 0.4f, 17.0f, -8.6f, b);
				sym(d, 0.9f, 15.4f, -6.9f, 1.8f, 16.2f, -6.7f, b);
				sym(d, 1.0f, 12.6f, -5.0f, 2.4f, 14.4f, -4.0f, o);
			}
			case "penguin" -> {
				int b = 0xFF1E2230, w = 0xFFF7F7F9, y = 0xFFF2A72E;
				float sway = MathHelper.sin(limb * 1.2f) * Math.min(1f, speed * 1.6f) * 12f;
				d.push();
				d.translate(0, 24f, 0);
				d.rotZ(sway);
				d.translate(0, -24f, 0);
				sym(d, 0.4f, 23.2f, -2.4f, 2.0f, 24f, 0.6f, y);
				d.box(-2.4f, 15.0f, -2.0f, 2.4f, 23.2f, 2.4f, b);
				d.box(-1.8f, 16.6f, -2.2f, 1.8f, 22.6f, -2.0f, w);
				sym(d, 2.4f, 16.0f, -1.2f, 3.0f, 21.0f, 1.6f, b);
				d.box(-2.0f, 11.4f, -2.0f, 2.0f, 15.0f, 2.0f, b);
				sym(d, 0.6f, 12.6f, -2.2f, 1.4f, 13.4f, -2.0f, w);
				d.box(-0.6f, 13.6f, -3.2f, 0.6f, 14.4f, -2.0f, y);
				d.pop();
			}
			case "dragon", "bee" -> {
				boolean dragon = id.equals("dragon");
				d.push();
				d.translate(0, -10f + 1.2f * MathHelper.sin(t * 0.1f), 0);
				float flap = 25 * MathHelper.sin(t * (dragon ? 0.5f : 1.6f));
				if (dragon) {
					int g = 0xFF3FAE6A, g2 = 0xFF2C8050, belly = 0xFFF2D27A;
					d.box(-1.6f, 18f, -2.5f, 1.6f, 21f, 3f, g);
					d.box(-1.0f, 20.6f, -2.0f, 1.0f, 21.2f, 2.0f, belly);
					d.box(-0.6f, 18.6f, 3f, 0.6f, 19.8f, 6f, g2);
					d.box(-1.8f, 15.4f, -5.6f, 1.8f, 18.6f, -2.2f, g);
					d.box(-1.0f, 16.8f, -6.8f, 1.0f, 18.4f, -5.6f, g);
					sym(d, 0.7f, 16.0f, -5.7f, 1.5f, 16.8f, -5.5f, 0xFFFFE15A);
					sym(d, 0.8f, 14.0f, -3.6f, 1.4f, 15.4f, -2.8f, 0xFFF7F0D8);
					for (int s = -1; s <= 1; s += 2) {
						d.push();
						d.translate(s * 1.6f, 18.2f, -0.5f);
						d.rotZ(s * flap);
						d.scale(s, 1, 1);
						d.box(0, -0.3f, -1.5f, 5f, 0.3f, 2.5f, 0xFF8FD8A8);
						d.pop();
					}
				} else {
					int y = 0xFFF5C524, b = 0xFF2A2420;
					d.box(-1.8f, 17f, -2.2f, 1.8f, 20.6f, 2.6f, y);
					d.box(-1.85f, 17f, -0.4f, 1.85f, 20.65f, 0.4f, b);
					d.box(-1.85f, 17f, 1.4f, 1.85f, 20.65f, 2.0f, b);
					d.box(-0.3f, 18.5f, 2.6f, 0.3f, 19.1f, 3.4f, b);
					sym(d, 0.6f, 17.8f, -2.3f, 1.4f, 18.6f, -2.2f, b);
					for (int s = -1; s <= 1; s += 2) {
						d.push();
						d.translate(s * 0.8f, 17f, 0f);
						d.rotZ(-s * (30 + flap));
						d.scale(s, 1, 1);
						d.box(0, -0.2f, -1f, 3.5f, 0.2f, 1.5f, 0xDDEAF6FF);
						d.pop();
					}
				}
				d.pop();
			}
			default -> {}
		}
	}

	/** Четыре ноги: качаются при ходьбе (верх ноги — шарнир). */
	private static void legs(Draw d, float dx, float dz, float top, float w, float walk, int color) {
		for (int i = 0; i < 4; i++) {
			float x = (i % 2 == 0 ? -dx : dx), z = (i < 2 ? -dz : dz);
			float ang = (i == 0 || i == 3) ? walk : -walk;
			d.push();
			d.translate(x, top, z);
			d.rotX(ang);
			d.box(-w / 2, 0, -w / 2, w / 2, 24f - top, w / 2, color);
			d.pop();
		}
	}
}
