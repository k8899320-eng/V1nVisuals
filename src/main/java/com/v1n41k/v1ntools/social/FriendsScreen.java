package com.v1n41k.v1ntools.social;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Друзья и чат V1nVisuals: список друзей слева, переписка и звонок справа. */
public class FriendsScreen extends Screen {
	private static final int ACCENT = 0xFF8A9BEA, TEXT = 0xFFF1F1F4, DIM = 0xFF8C8C9A, FAINT = 0xFF5C5C68;
	private static final int GREEN = 0xFF62E3A0, RED = 0xFFFF6B6B;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
	private static final int LW = 150, ROW = 18;

	private final Screen parent;
	private TextFieldWidget addField, msgField;
	private String selected;
	private String addResult;
	private String sendError;
	private boolean menuOpen;
	private int listScroll, chatScroll;
	private int mouseX, mouseY;

	private record Btn(int x, int y, int w, int h, Runnable action) {}
	private final List<Btn> buttons = new ArrayList<>();

	public FriendsScreen(Screen parent) {
		super(Text.literal("Друзья"));
		this.parent = parent;
	}

	private int panelW() { return Math.min(500, width - 24); }
	private int left() { return (width - panelW()) / 2; }
	private int rightX() { return left() + LW + 10; }
	private int rightW() { return panelW() - LW - 10; }

	@Override
	protected void init() {
		SocialService.screenOpen = true;
		SocialService.pollNow();
		String oldAdd = addField != null ? addField.getText() : "";
		String oldMsg = msgField != null ? msgField.getText() : "";

		addField = new TextFieldWidget(textRenderer, left(), 32, LW - 24, 16, Text.literal("Ник друга"));
		addField.setMaxLength(16);
		addField.setPlaceholder(Text.literal("ник друга").withColor(FAINT));
		addField.setText(oldAdd);
		addDrawableChild(addField);

		msgField = new TextFieldWidget(textRenderer, rightX(), height - 34, rightW() - 74, 18, Text.literal("Сообщение"));
		msgField.setMaxLength(300);
		msgField.setPlaceholder(Text.literal("Напиши сообщение…").withColor(FAINT));
		msgField.setText(oldMsg);
		addDrawableChild(msgField);
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		msgField.visible = selected != null;
		super.render(ctx, mx, my, delta);
		mouseX = mx;
		mouseY = my;
		buttons.clear();
		SocialService.openChat = selected;
		if (selected != null) SocialService.markRead(selected);

		drawLeft(ctx);
		drawRight(ctx);
	}

	// ======================================================================== слева: друзья

	private void drawLeft(DrawContext ctx) {
		int x = left();
		ctx.drawText(textRenderer, "Друзья", x, 16, TEXT, false);
		String meText = "ты: " + SocialService.me();
		ctx.drawText(textRenderer, textRenderer.trimToWidth(meText, LW - 50), x + LW - Math.min(LW - 50, textRenderer.getWidth(meText)), 16, FAINT, false);
		button(ctx, "+", x + LW - 20, 32, 20, 16, this::addFriend);

		int y = 52;
		String err = SocialService.error();
		String status = err != null ? err : addResult;
		if (status != null) {
			List<OrderedText> lines = textRenderer.wrapLines(Text.literal(status), LW);
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				ctx.drawText(textRenderer, lines.get(i), x, y + i * 9, err != null ? 0xFFFFC266 : DIM, false);
			}
			y += Math.min(2, lines.size()) * 9 + 4;
		} else {
			y += 4;
		}

		// строки списка: [тип, имя]
		List<String[]> rows = new ArrayList<>();
		if (!SocialService.incoming().isEmpty()) {
			rows.add(new String[]{"h", "Заявки в друзья"});
			for (String n : SocialService.incoming()) rows.add(new String[]{"in", n});
		}
		rows.add(new String[]{"h", "Друзья" + (SocialService.friends().isEmpty() ? "" : " (" + SocialService.friends().size() + ")")});
		if (SocialService.friends().isEmpty()) rows.add(new String[]{"empty", SocialService.loaded() ? "Пока никого. Впиши ник и нажми +" : "Загрузка…"});
		for (SocialService.Friend f : SocialService.friends()) rows.add(new String[]{"f", f.name()});
		if (!SocialService.outgoing().isEmpty()) {
			rows.add(new String[]{"h", "Ждут ответа"});
			for (String n : SocialService.outgoing()) rows.add(new String[]{"out", n});
		}

		int top = y, bottom = height - 14;
		int visible = Math.max(1, (bottom - top) / ROW);
		listScroll = MathHelper.clamp(listScroll, 0, Math.max(0, rows.size() - visible));
		for (int i = listScroll; i < Math.min(rows.size(), listScroll + visible); i++) {
			String[] r = rows.get(i);
			int ry = top + (i - listScroll) * ROW;
			String name = r[1];
			switch (r[0]) {
				case "h" -> ctx.drawText(textRenderer, name, x, ry + 6, FAINT, false);
				case "empty" -> ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW), x, ry + 5, DIM, false);
				case "in" -> {
					Render2D.rect(ctx, x, ry, LW, ROW - 2, 4, 0xFF22243A);
					ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW - 50), x + 6, ry + 4, TEXT, false);
					button(ctx, "✔", x + LW - 42, ry + 1, 20, ROW - 4, () -> SocialService.respond(name, true));
					button(ctx, "✕", x + LW - 20, ry + 1, 20, ROW - 4, () -> SocialService.respond(name, false));
				}
				case "out" -> {
					ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW - 30), x + 6, ry + 4, DIM, false);
					button(ctx, "✕", x + LW - 20, ry + 1, 20, ROW - 4, () -> SocialService.respond(name, false));
				}
				default -> {
					boolean sel = name.equals(selected);
					boolean hover = Render2D.inside(mouseX, mouseY, x, ry, LW, ROW - 2);
					Render2D.rect(ctx, x, ry, LW, ROW - 2, 4, sel ? 0xFF262838 : hover ? 0xFF1E1E26 : 0xFF18181F);
					if (sel) Render2D.rect(ctx, x, ry + 4, 2, ROW - 10, 1, ACCENT);
					Render2D.rect(ctx, x + 6, ry + 6, 5, 5, 2, SocialService.isOnline(name) ? GREEN : 0xFF4A4A55);
					ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW - 44), x + 16, ry + 4, TEXT, false);
					int un = SocialService.unread(name);
					if (un > 0) {
						String u = un > 9 ? "9+" : String.valueOf(un);
						int uw = textRenderer.getWidth(u) + 6;
						Render2D.rect(ctx, x + LW - uw - 4, ry + 3, uw, 10, 5, ACCENT);
						ctx.drawText(textRenderer, u, x + LW - uw - 1, ry + 4, 0xFF0A0B10, false);
					}
					buttons.add(new Btn(x, ry, LW, ROW - 2, () -> {
						selected = name;
						menuOpen = false;
						chatScroll = 0;
						sendError = null;
						setFocused(msgField);
					}));
				}
			}
		}
	}

	// ======================================================================== справа: чат и звонок

	private void drawRight(DrawContext ctx) {
		int x = rightX(), w = rightW();
		ctx.fill(x - 6, 14, x - 5, height - 14, 0x22FFFFFF);

		if (selected == null) {
			int y = height / 2 - 30;
			ctx.drawText(textRenderer, "Выбери друга слева,", x + 10, y, DIM, false);
			ctx.drawText(textRenderer, "чтобы написать или позвонить.", x + 10, y + 11, DIM, false);
			ctx.drawText(textRenderer, "Добавить друга: впиши его ник и нажми +.", x + 10, y + 30, FAINT, false);
			ctx.drawText(textRenderer, "У друга тоже должен стоять V1nVisuals.", x + 10, y + 41, FAINT, false);
			drawCallBar(ctx, x, 16, w);
			button(ctx, "Назад", x + w - 60, height - 32, 60, 18, this::close);
			return;
		}
		if (!SocialService.friends().stream().anyMatch(f -> f.name().equals(selected))) {
			selected = null;
			return;
		}

		// шапка
		boolean online = SocialService.isOnline(selected);
		ctx.drawText(textRenderer, selected, x, 16, TEXT, false);
		ctx.drawText(textRenderer, online ? "в сети" : "не в сети", x, 27, online ? GREEN : FAINT, false);

		int bx = x + w;
		bx -= 18;
		button(ctx, "⋯", bx, 15, 18, 18, () -> menuOpen = !menuOpen);
		SocialService.Call call = SocialService.call();
		if (call == null) {
			bx -= 74;
			button(ctx, "☎ Позвонить", bx, 15, 70, 18, () -> SocialService.startCall(selected));
		}
		bx -= 44;
		button(ctx, "Назад", bx, 15, 40, 18, this::close);

		int y = 40;
		if (menuOpen) {
			final String who = selected;
			button(ctx, "Удалить из друзей", x, y, (w - 4) / 2, 16, () -> { SocialService.removeFriend(who); selected = null; menuOpen = false; });
			button(ctx, "Заблокировать", x + (w - 4) / 2 + 4, y, (w - 4) / 2, 16, () -> { SocialService.block(who, true); selected = null; menuOpen = false; });
			y += 20;
		}
		y = drawCallBar(ctx, x, y, w);

		// сообщения
		int top = y + 2, bottom = height - 40;
		Render2D.rect(ctx, x, top, w, bottom - top, 6, 0xFF101015);
		drawMessages(ctx, x + 6, top + 4, w - 12, bottom - 4);

		if (sendError != null) ctx.drawText(textRenderer, textRenderer.trimToWidth(sendError, w), x, height - 46 + 0, RED, false);
		button(ctx, "Отправить", x + w - 70, height - 34, 70, 18, this::sendMessage);
	}

	/** Полоска звонка. Возвращает y под ней. */
	private int drawCallBar(DrawContext ctx, int x, int y, int w) {
		SocialService.Call call = SocialService.call();
		String note = SocialService.callNote();
		if (call == null) {
			if (note != null) {
				Render2D.rect(ctx, x, y, w, 18, 5, 0xFF1A1A21);
				ctx.drawText(textRenderer, note, x + 8, y + 5, DIM, false);
				return y + 22;
			}
			return y;
		}
		String peer = SocialService.callPeer();
		Render2D.rect(ctx, x, y, w, 22, 6, 0xFF1C2A24);
		CallSession s = SocialService.session();
		if (SocialService.ringingForMe()) {
			ctx.drawText(textRenderer, "☎ Звонит " + peer, x + 8, y + 7, TEXT, false);
			button(ctx, "Принять", x + w - 128, y + 3, 60, 16, SocialService::acceptCall);
			button(ctx, "Отклонить", x + w - 64, y + 3, 60, 16, SocialService::hangup);
		} else if (s == null) {
			ctx.drawText(textRenderer, "☎ Вызываю " + peer + "…", x + 8, y + 7, TEXT, false);
			button(ctx, "Отменить", x + w - 64, y + 3, 60, 16, SocialService::hangup);
		} else {
			long sec = s.durationMs() / 1000;
			String t = (s.connected() ? "☎ " : "☎ соединяю… ") + peer + String.format("  %d:%02d", sec / 60, sec % 60);
			ctx.drawText(textRenderer, t, x + 8, y + 7, s.peerTalking() ? GREEN : TEXT, false);
			// уровень микрофона
			int lx = x + 8 + textRenderer.getWidth(t) + 8;
			Render2D.rect(ctx, lx, y + 9, 30, 4, 2, 0xFF2A2A33);
			Render2D.rect(ctx, lx, y + 9, Math.max(2, Math.round(30 * s.micLevel())), 4, 2, s.isMuted() ? FAINT : GREEN);
			button(ctx, s.isMuted() ? "Микр. выкл" : "Микр. вкл", x + w - 132, y + 3, 64, 16, () -> s.setMuted(!s.isMuted()));
			button(ctx, "Завершить", x + w - 64, y + 3, 60, 16, SocialService::hangup);
			if (s.micError() != null) {
				ctx.drawText(textRenderer, s.micError(), x + 8, y + 25, RED, false);
				return y + 36;
			}
		}
		return y + 26;
	}

	private void drawMessages(DrawContext ctx, int x, int top, int w, int bottom) {
		List<SocialService.Message> msgs = SocialService.chat(selected);
		if (msgs.isEmpty()) {
			ctx.drawText(textRenderer, "Сообщений пока нет. Напиши первым!", x + 4, top + 4, FAINT, false);
			return;
		}
		String me = SocialService.me();
		int maxW = Math.max(60, w * 3 / 4);

		// собираем строки снизу вверх
		record Line(OrderedText text, boolean mine, boolean first, String time, int bubbleW) {}
		List<List<Line>> blocks = new ArrayList<>();
		for (SocialService.Message m : msgs) {
			boolean mine = m.from().equals(me);
			String wpText = SocialService.waypointText(m.body());
			List<OrderedText> wrapped = textRenderer.wrapLines(
					wpText != null ? Text.literal(wpText).withColor(0x7FE0FF) : Text.literal(m.body()), maxW - 12);
			int bw = 0;
			for (OrderedText t : wrapped) bw = Math.max(bw, textRenderer.getWidth(t));
			String time = TIME.format(Instant.ofEpochSecond(m.at()));
			bw = Math.max(bw, textRenderer.getWidth(time));
			List<Line> lines = new ArrayList<>();
			for (int i = 0; i < wrapped.size(); i++) lines.add(new Line(wrapped.get(i), mine, i == 0, time, bw));
			blocks.add(lines);
		}
		int total = 0;
		for (List<Line> b : blocks) total += b.size() * 10 + 16;
		int view = bottom - top;
		chatScroll = MathHelper.clamp(chatScroll, 0, Math.max(0, total - view));

		ctx.enableScissor(x - 2, top - 2, x + w + 2, bottom);
		int y = bottom + chatScroll;
		for (int bi = blocks.size() - 1; bi >= 0; bi--) {
			List<Line> b = blocks.get(bi);
			int h = b.size() * 10 + 12;
			y -= h + 4;
			if (y > bottom) continue;
			if (y + h < top) break;
			Line l0 = b.get(0);
			int bw = l0.bubbleW() + 12;
			int bxx = l0.mine() ? x + w - bw : x;
			Render2D.rect(ctx, bxx, y, bw, h, 6, l0.mine() ? 0xFF2B3158 : 0xFF22222C);
			for (int i = 0; i < b.size(); i++) ctx.drawText(textRenderer, b.get(i).text(), bxx + 6, y + 4 + i * 10, TEXT, false);
			String time = l0.time();
			ctx.drawText(textRenderer, time, bxx + bw - 6 - textRenderer.getWidth(time), y + h - 9, FAINT, false);
		}
		ctx.disableScissor();
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		super.renderBackground(ctx, mx, my, delta);
		Render2D.outline(ctx, left() - 12, 8, panelW() + 24, height - 16, 8, 0x22FFFFFF, 0xF0121217);
	}

	// ======================================================================== действия

	private void addFriend() {
		String n = addField.getText().trim();
		if (n.isEmpty()) return;
		addResult = "Отправляю…";
		SocialService.addFriend(n, r -> addResult = r);
		addField.setText("");
	}

	private void sendMessage() {
		if (selected == null) return;
		String text = msgField.getText();
		if (text.isBlank()) return;
		sendError = null;
		SocialService.send(selected, text, e -> sendError = e);
		msgField.setText("");
		chatScroll = 0;
	}

	private void button(DrawContext ctx, String label, int x, int y, int w, int h, Runnable action) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, h);
		Render2D.rect(ctx, x, y, w, h, 4, hover ? 0xFF2C2C38 : 0xFF23232C);
		String t = textRenderer.trimToWidth(label, w - 4);
		ctx.drawText(textRenderer, t, x + (w - textRenderer.getWidth(t)) / 2, y + (h - 8) / 2 + 1, TEXT, false);
		buttons.add(new Btn(x, y, w, h, action));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			for (int i = buttons.size() - 1; i >= 0; i--) {
				Btn b = buttons.get(i);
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
	public boolean keyPressed(KeyInput input) {
		if (input.isEnter()) {
			if (getFocused() == msgField) { sendMessage(); return true; }
			if (getFocused() == addField) { addFriend(); return true; }
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		if (mx < rightX()) listScroll += vertical > 0 ? -1 : 1;
		else chatScroll += (int) Math.round(vertical * 20);
		return true;
	}

	@Override
	public void removed() {
		SocialService.screenOpen = false;
		SocialService.openChat = null;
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
