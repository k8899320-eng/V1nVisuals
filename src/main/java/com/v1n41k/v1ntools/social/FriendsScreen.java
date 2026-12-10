package com.v1n41k.v1ntools.social;

import com.v1n41k.v1ntools.skin.SkinService;
import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Друзья и чат V1nVisuals: список друзей слева, переписка, звонок и действия справа. */
public class FriendsScreen extends Screen {
	private static final int ACCENT = 0xFF8A9BEA, TEXT = 0xFFF1F1F4, DIM = 0xFF8C8C9A, FAINT = 0xFF5C5C68;
	private static final int GREEN = 0xFF62E3A0, RED = 0xFFFF6B6B, CYAN = 0xFF7FE0FF;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
	private static final int LW = 170, ROW = 26;

	private final Screen parent;
	private TextFieldWidget addField, msgField, statusField;
	private String selected;
	private String addResult;
	private String sendError;
	private boolean menuOpen;
	private int listScroll, chatScroll;
	private int mouseX, mouseY;
	private long replyTo;
	private String lastMsgText = "";

	private record Btn(int x, int y, int w, int h, Runnable action) {}
	private final List<Btn> buttons = new ArrayList<>();

	public FriendsScreen(Screen parent) {
		this(parent, null);
	}

	public FriendsScreen(Screen parent, String select) {
		super(Text.literal("Друзья"));
		this.parent = parent;
		this.selected = select;
	}

	private int panelW() { return Math.min(580, width - 24); }
	private int left() { return (width - panelW()) / 2; }
	private int rightX() { return left() + LW + 10; }
	private int rightW() { return panelW() - LW - 10; }

	@Override
	protected void init() {
		SocialService.screenOpen = true;
		SocialService.pollNow();
		String oldAdd = addField != null ? addField.getText() : "";
		String oldMsg = msgField != null ? msgField.getText() : "";
		String oldStatus = statusField != null ? statusField.getText() : SocialService.myStatus();

		statusField = new TextFieldWidget(textRenderer, left(), 30, LW, 14, Text.literal("Статус"));
		statusField.setMaxLength(40);
		statusField.setPlaceholder(Text.literal("твой статус (Enter)").withColor(FAINT));
		statusField.setText(oldStatus);
		addDrawableChild(statusField);

		addField = new TextFieldWidget(textRenderer, left(), 66, LW - 24, 16, Text.literal("Ник друга"));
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
		if (selected != null && SocialService.unread(selected) > 0) SocialService.markRead(selected);
		if (selected != null && !msgField.getText().equals(lastMsgText)) {
			lastMsgText = msgField.getText();
			if (!lastMsgText.isBlank()) SocialService.typing(selected);
		}

		drawLeft(ctx);
		drawRight(ctx);
	}

	// ======================================================================== аватарка

	/** Голова скина друга (или квадрат с буквой, если своего скина нет). */
	static void avatar(DrawContext ctx, net.minecraft.client.font.TextRenderer tr, String name, String skinPath, int x, int y, int size) {
		Identifier tex = SkinService.skinTextureByPath(skinPath);
		if (tex != null) {
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x, y, 8f, 8f, size, size, 8, 8, 64, 64);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x, y, 40f, 8f, size, size, 8, 8, 64, 64);
		} else {
			int hash = name.hashCode();
			int color = Render2D.mix(0xFF3A4170, 0xFF2E6B57, (hash & 0xFF) / 255f);
			Render2D.rect(ctx, x, y, size, size, 3, color);
			String l = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
			ctx.drawText(tr, l, x + (size - tr.getWidth(l)) / 2, y + (size - 8) / 2 + 1, TEXT, false);
		}
	}

	// ======================================================================== слева: я и друзья

	private void drawLeft(DrawContext ctx) {
		int x = left();
		ctx.drawText(textRenderer, "Друзья", x, 14, TEXT, false);
		String meText = "ты: " + SocialService.me();
		ctx.drawText(textRenderer, textRenderer.trimToWidth(meText, LW - 50), x + LW - Math.min(LW - 50, textRenderer.getWidth(meText)), 14, FAINT, false);

		boolean dnd = SocialService.myDnd(), share = SocialService.myShare();
		int bw = (LW - 4) / 2;
		toggle(ctx, dnd ? "● Не беспокоить" : "○ Не беспокоить", x, 47, bw, 14, dnd ? RED : DIM,
				() -> SocialService.setStatus(statusField.getText().trim(), !dnd, share));
		toggle(ctx, share ? "● Где я: видно" : "○ Где я: скрыто", x + bw + 4, 47, bw, 14, share ? GREEN : DIM,
				() -> SocialService.setStatus(statusField.getText().trim(), dnd, !share));
		button(ctx, "+", x + LW - 20, 66, 20, 16, this::addFriend);

		int y = 86;
		String err = SocialService.error();
		String status = err != null ? err : addResult;
		if (status != null) {
			List<OrderedText> lines = textRenderer.wrapLines(Text.literal(status), LW);
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				ctx.drawText(textRenderer, lines.get(i), x, y + i * 9, err != null ? 0xFFFFC266 : DIM, false);
			}
			y += Math.min(2, lines.size()) * 9 + 3;
		}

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
		ctx.enableScissor(x - 2, top, x + LW + 2, bottom);
		int ry = top - listScroll;
		for (String[] r : rows) {
			int h = r[0].equals("f") ? ROW : 16;
			if (ry + h > top && ry < bottom) drawRow(ctx, r, x, ry, top, bottom);
			ry += h;
		}
		ctx.disableScissor();
		int total = ry + listScroll - top;
		listScroll = MathHelper.clamp(listScroll, 0, Math.max(0, total - (bottom - top)));
	}

	private void drawRow(DrawContext ctx, String[] r, int x, int ry, int top, int bottom) {
		String name = r[1];
		boolean clickable = ry >= top - 2 && ry + 14 <= bottom + 2;
		switch (r[0]) {
			case "h" -> ctx.drawText(textRenderer, name, x, ry + 5, FAINT, false);
			case "empty" -> ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW), x, ry + 4, DIM, false);
			case "in" -> {
				Render2D.rect(ctx, x, ry, LW, 14, 4, 0xFF22243A);
				ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW - 50), x + 6, ry + 3, TEXT, false);
				if (clickable) {
					button(ctx, "✔", x + LW - 42, ry, 20, 14, () -> SocialService.respond(name, true));
					button(ctx, "✕", x + LW - 20, ry, 20, 14, () -> SocialService.respond(name, false));
				}
			}
			case "out" -> {
				ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW - 30), x + 6, ry + 3, DIM, false);
				if (clickable) button(ctx, "✕", x + LW - 20, ry, 20, 14, () -> SocialService.respond(name, false));
			}
			default -> {
				SocialService.Friend f = SocialService.friend(name);
				if (f == null) return;
				boolean sel = name.equals(selected);
				boolean hover = Render2D.inside(mouseX, mouseY, x, ry, LW, ROW - 2);
				Render2D.rect(ctx, x, ry, LW, ROW - 2, 4, sel ? 0xFF262838 : hover ? 0xFF1E1E26 : 0xFF18181F);
				if (sel) Render2D.rect(ctx, x, ry + 6, 2, ROW - 14, 1, ACCENT);
				avatar(ctx, textRenderer, name, f.skinPath(), x + 5, ry + 4, 16);
				int dot = f.dnd() ? RED : f.online() ? GREEN : 0xFF4A4A55;
				Render2D.rect(ctx, x + 17, ry + 16, 6, 6, 3, 0xFF18181F);
				Render2D.rect(ctx, x + 18, ry + 17, 4, 4, 2, dot);
				ctx.drawText(textRenderer, textRenderer.trimToWidth(name, LW - 50), x + 26, ry + 3, TEXT, false);
				String sub = f.typing() ? "печатает…" : !f.status().isBlank() ? f.status()
						: f.online() ? (f.activity().isBlank() ? "в сети" : f.activity()) : "не в сети";
				ctx.drawText(textRenderer, textRenderer.trimToWidth(sub, LW - 34), x + 26, ry + 13,
						f.typing() ? CYAN : f.dnd() ? 0xFFB07070 : DIM, false);
				int un = SocialService.unread(name);
				if (un > 0) {
					String u = un > 9 ? "9+" : String.valueOf(un);
					int uw = textRenderer.getWidth(u) + 6;
					Render2D.rect(ctx, x + LW - uw - 4, ry + 3, uw, 10, 5, ACCENT);
					ctx.drawText(textRenderer, u, x + LW - uw - 1, ry + 4, 0xFF0A0B10, false);
				}
				if (clickable) buttons.add(new Btn(x, ry, LW, ROW - 2, () -> select(name)));
			}
		}
	}

	private void select(String name) {
		selected = name;
		menuOpen = false;
		chatScroll = 0;
		replyTo = 0;
		sendError = null;
		setFocused(msgField);
		SocialService.markRead(name);
	}

	// ======================================================================== справа

	private void drawRight(DrawContext ctx) {
		int x = rightX(), w = rightW();
		ctx.fill(x - 6, 14, x - 5, height - 14, 0x22FFFFFF);

		if (selected == null || SocialService.friend(selected) == null) {
			selected = null;
			int y = height / 2 - 34;
			ctx.drawText(textRenderer, "Выбери друга слева,", x + 10, y, DIM, false);
			ctx.drawText(textRenderer, "чтобы написать или позвонить.", x + 10, y + 11, DIM, false);
			ctx.drawText(textRenderer, "Добавить друга: впиши его ник и нажми +.", x + 10, y + 30, FAINT, false);
			ctx.drawText(textRenderer, "У друга тоже должен стоять V1nVisuals.", x + 10, y + 41, FAINT, false);
			ctx.drawText(textRenderer, "В игре: J — быстрый чат.", x + 10, y + 60, FAINT, false);
			drawCallBar(ctx, x, 16, w);
			button(ctx, "Назад", x + w - 60, height - 32, 60, 18, this::close);
			return;
		}
		SocialService.Friend f = SocialService.friend(selected);

		avatar(ctx, textRenderer, selected, f.skinPath(), x, 14, 20);
		ctx.drawText(textRenderer, selected, x + 26, 14, TEXT, false);
		String sub = f.typing() ? "печатает…" : f.dnd() ? "не беспокоить" : f.online()
				? (f.activity().isBlank() ? "в сети" : f.activity()) : "не в сети";
		ctx.drawText(textRenderer, textRenderer.trimToWidth(sub, Math.max(40, w - 200)), x + 26, 25, f.typing() ? CYAN : f.online() ? GREEN : FAINT, false);

		int bx = x + w;
		bx -= 18;
		button(ctx, "⋯", bx, 14, 18, 18, () -> menuOpen = !menuOpen);
		bx -= 44;
		button(ctx, "Назад", bx, 14, 40, 18, this::close);
		final String who = selected;
		if (SocialService.inCall() && !SocialService.callPeers().contains(who)) {
			bx -= 84;
			button(ctx, "+ В звонок", bx, 14, 80, 18, () -> SocialService.startCall(who));
		} else if (!SocialService.inCall() && !SocialService.calling() && !SocialService.ringingForMe()) {
			bx -= 84;
			button(ctx, "☎ Позвонить", bx, 14, 80, 18, () -> SocialService.startCall(who));
		}

		int y = 38;
		if (menuOpen) {
			button(ctx, "Удалить из друзей", x, y, (w - 4) / 2, 16, () -> { SocialService.removeFriend(who); selected = null; menuOpen = false; });
			button(ctx, "Заблокировать", x + (w - 4) / 2 + 4, y, (w - 4) / 2, 16, () -> { SocialService.block(who, true); selected = null; menuOpen = false; });
			y += 20;
		}

		String[] acts = {"? Где ты?", "» Позвать в мир", "▣ Предмет", "▨ Скрин"};
		int aw = (w - 9) / 4;
		Runnable[] run = {
				() -> { sendError = "Спросил, где он"; SocialService.askWhere(who, e -> sendError = e); },
				() -> { String e = SocialService.invite(who, er -> sendError = er); sendError = e != null ? e : "Приглашение отправлено"; },
				() -> { String e = SocialService.sendHeldItem(who, er -> sendError = er); sendError = e; },
				() -> { sendError = "Отправляю скриншот…"; SocialService.sendScreenshot(who, s -> sendError = s); }
		};
		for (int i = 0; i < 4; i++) button(ctx, acts[i], x + i * (aw + 3), y, aw, 14, run[i]);
		y += 18;
		y = drawCallBar(ctx, x, y, w);

		int top = y + 2, bottom = height - (replyTo > 0 ? 58 : 40);
		Render2D.rect(ctx, x, top, w, bottom - top, 6, 0xFF101015);
		drawMessages(ctx, x + 6, top + 4, w - 12, bottom - 4);

		if (replyTo > 0) {
			SocialService.Message m = SocialService.message(replyTo);
			Render2D.rect(ctx, x, height - 56, w - 74, 16, 4, 0xFF1C1F2E);
			String q = "↪ " + (m != null ? m.from() + ": " + SocialService.preview(m) : "сообщение");
			ctx.drawText(textRenderer, textRenderer.trimToWidth(q, w - 100), x + 6, height - 52, DIM, false);
			button(ctx, "✕", x + w - 94, height - 56, 16, 16, () -> replyTo = 0);
		}
		if (sendError != null) ctx.drawText(textRenderer, textRenderer.trimToWidth(sendError, w), x, height - 12, 0xFFFFC266, false);
		button(ctx, "Отправить", x + w - 70, height - 34, 70, 18, this::sendMessage);
	}

	/** Полоска звонка. Возвращает y под ней. */
	private int drawCallBar(DrawContext ctx, int x, int y, int w) {
		String note = SocialService.callNote();
		CallSession s = SocialService.session();
		if (SocialService.ringingForMe()) {
			Render2D.rect(ctx, x, y, w, 22, 6, 0xFF1C2A24);
			ctx.drawText(textRenderer, "☎ Звонит " + SocialService.ringingFrom(), x + 8, y + 7, TEXT, false);
			button(ctx, "Принять", x + w - 128, y + 3, 60, 16, SocialService::acceptCall);
			button(ctx, "Отклонить", x + w - 64, y + 3, 60, 16, SocialService::hangup);
			return y + 26;
		}
		if (SocialService.calling() && s == null) {
			Render2D.rect(ctx, x, y, w, 22, 6, 0xFF1C2A24);
			ctx.drawText(textRenderer, "☎ Вызываю " + SocialService.callingWho() + "…", x + 8, y + 7, TEXT, false);
			button(ctx, "Отменить", x + w - 64, y + 3, 60, 16, SocialService::hangup);
			return y + 26;
		}
		if (s != null) {
			Render2D.rect(ctx, x, y, w, 22, 6, 0xFF1C2A24);
			long sec = s.durationMs() / 1000;
			List<String> peers = SocialService.callPeers();
			List<String> talking = s.talkingPeers();
			int tx = x + 8;
			String head = (s.connected() ? "☎ " : "☎ соединяю… ") + String.format("%d:%02d  ", sec / 60, sec % 60);
			ctx.drawText(textRenderer, head, tx, y + 7, TEXT, false);
			tx += textRenderer.getWidth(head);
			int maxX = x + w - 140;
			for (String p : peers) {
				String t = (talking.contains(p) ? "♪" : "") + p + "  ";
				if (tx + textRenderer.getWidth(t) > maxX) break;
				ctx.drawText(textRenderer, t, tx, y + 7, talking.contains(p) ? GREEN : DIM, false);
				tx += textRenderer.getWidth(t);
			}
			if (tx + 24 < maxX) {
				Render2D.rect(ctx, tx, y + 9, 24, 4, 2, 0xFF2A2A33);
				Render2D.rect(ctx, tx, y + 9, Math.max(2, Math.round(24 * s.micLevel())), 4, 2, s.selfTalking() ? GREEN : FAINT);
			}
			button(ctx, s.isMuted() ? "Микр. выкл" : "Микр. вкл", x + w - 132, y + 3, 64, 16, () -> s.setMuted(!s.isMuted()));
			button(ctx, "Завершить", x + w - 64, y + 3, 60, 16, SocialService::hangup);
			if (s.micError() != null) {
				ctx.drawText(textRenderer, s.micError(), x + 8, y + 25, RED, false);
				return y + 36;
			}
			return y + 26;
		}
		if (note != null) {
			Render2D.rect(ctx, x, y, w, 18, 5, 0xFF1A1A21);
			ctx.drawText(textRenderer, note, x + 8, y + 5, DIM, false);
			return y + 22;
		}
		return y;
	}

	// ======================================================================== сообщения

	private record Block(SocialService.Message m, boolean mine, List<OrderedText> lines, int w, int h, String quote) {}

	private Block layout(SocialService.Message m, String me, int maxW) {
		boolean mine = m.from().equals(me);
		List<OrderedText> lines = new ArrayList<>();
		int w = 50, h;
		String quote = null;
		if (m.replyTo() > 0) {
			SocialService.Message q = SocialService.message(m.replyTo());
			quote = "↪ " + (q != null ? SocialService.preview(q) : "…");
		}
		switch (m.kind()) {
			case "item" -> {
				ItemCard.Card c = ItemCard.decode(m.body());
				w = 150;
				h = 22 + (c != null ? Math.min(4, c.enchants().size()) * 9 : 0);
			}
			case "image" -> {
				Invites.Picture p = Invites.picture(m.body());
				int pw = Math.min(maxW - 12, 180);
				int ph = p != null ? Math.round(p.h() * (pw / (float) p.w())) : 60;
				w = pw;
				h = ph + 12;
			}
			case "invite" -> { w = 170; h = 28; }
			case "where" -> { w = mine ? 60 : 136; h = mine ? 10 : 28; }
			default -> {
				String text = m.kind().equals("wp") ? wpText(m.body()) : m.body();
				lines = textRenderer.wrapLines(m.kind().equals("wp") ? Text.literal(text).withColor(0x7FE0FF) : Text.literal(text), maxW - 12);
				for (OrderedText t : lines) w = Math.max(w, textRenderer.getWidth(t));
				h = lines.size() * 10;
			}
		}
		if (quote != null) { w = Math.max(w, Math.min(maxW - 12, textRenderer.getWidth(quote))); h += 11; }
		h += 11; // строка времени
		if (!SocialService.reactionsOf(m.id()).isEmpty()) h += 12;
		return new Block(m, mine, lines, Math.min(w, maxW - 12), h, quote);
	}

	private static String wpText(String body) {
		String[] w = body.split("\\|", -1);
		if (w.length < 5) return body;
		String d = w[4].endsWith("the_nether") ? " (Незер)" : w[4].endsWith("the_end") ? " (Энд)" : "";
		return "◆ Метка «" + w[0] + "»: " + w[1] + " " + w[2] + " " + w[3] + d;
	}

	private void drawMessages(DrawContext ctx, int x, int top, int w, int bottom) {
		List<SocialService.Message> msgs = SocialService.chat(selected);
		if (msgs.isEmpty()) {
			ctx.drawText(textRenderer, "Сообщений пока нет. Напиши первым!", x + 4, top + 4, FAINT, false);
			return;
		}
		String me = SocialService.me();
		int maxW = Math.max(90, w * 3 / 4);
		List<Block> blocks = new ArrayList<>();
		int total = 0;
		for (SocialService.Message m : msgs) {
			Block b = layout(m, me, maxW);
			blocks.add(b);
			total += b.h() + 12;
		}
		int view = bottom - top;
		chatScroll = MathHelper.clamp(chatScroll, 0, Math.max(0, total - view));
		long readUpto = SocialService.readUpto(selected);

		ctx.enableScissor(x - 2, top - 2, x + w + 2, bottom);
		int y = bottom + chatScroll;
		Block hovered = null;
		int hx = 0, hy = 0;
		for (int bi = blocks.size() - 1; bi >= 0; bi--) {
			Block b = blocks.get(bi);
			int bw = b.w() + 12, bh = b.h() + 8;
			y -= bh + 4;
			if (y > bottom) continue;
			if (y + bh < top) break;
			int bxx = b.mine() ? x + w - bw : x;
			Render2D.rect(ctx, bxx, y, bw, bh, 6, b.mine() ? 0xFF2B3158 : 0xFF22222C);
			boolean inView = y >= top - 2 && y + bh <= bottom + 2;
			drawBlock(ctx, b, bxx + 6, y + 4, readUpto, inView);
			if (Render2D.inside(mouseX, mouseY, bxx, y, bw, bh) && mouseY > top && mouseY < bottom) {
				hovered = b;
				hx = bxx;
				hy = y;
			}
		}
		ctx.disableScissor();

		// панель над сообщением под курсором: реакции и «ответить»
		if (hovered != null) {
			final long id = hovered.m().id();
			int n = SocialService.REACTIONS.length;
			int bw = n * 14 + 20;
			int px = hovered.mine() ? Math.max(x, hx + hovered.w() + 12 - bw) : hx;
			int py = Math.max(top, hy - 15);
			Render2D.rect(ctx, px, py, bw, 14, 5, 0xF0181820);
			for (int i = 0; i < n; i++) {
				final String r = SocialService.REACTIONS[i];
				int ix = px + 3 + i * 14;
				boolean hov = Render2D.inside(mouseX, mouseY, ix, py, 13, 14);
				ctx.drawText(textRenderer, SocialService.REACTION_ICONS[i], ix + 2, py + 3, hov ? 0xFFFFFFFF : 0xFFFF8FA8, false);
				buttons.add(new Btn(ix, py, 13, 14, () -> SocialService.react(id, r)));
			}
			int rx = px + 3 + n * 14;
			ctx.drawText(textRenderer, "↩", rx + 3, py + 3, Render2D.inside(mouseX, mouseY, rx, py, 14, 14) ? 0xFFFFFFFF : CYAN, false);
			buttons.add(new Btn(rx, py, 14, 14, () -> { replyTo = id; setFocused(msgField); }));
		}
	}

	private void drawBlock(DrawContext ctx, Block b, int x, int y0, long readUpto, boolean clickable) {
		SocialService.Message m = b.m();
		int y = y0;
		if (b.quote() != null) {
			ctx.fill(x, y, x + 2, y + 9, 0xFF7FE0FF);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(b.quote(), b.w() - 6), x + 5, y + 1, DIM, false);
			y += 11;
		}
		switch (m.kind()) {
			case "item" -> {
				ItemCard.Card c = ItemCard.decode(m.body());
				if (c != null) {
					Render2D.rect(ctx, x, y, 20, 20, 4, 0xFF15151B);
					ctx.drawItem(c.icon(), x + 2, y + 2);
					ctx.drawStackOverlay(textRenderer, c.icon(), x + 2, y + 2);
					ctx.drawText(textRenderer, textRenderer.trimToWidth(c.name(), b.w() - 26), x + 24, y + 2, 0xFFFFE08A, false);
					ctx.drawText(textRenderer, "предмет", x + 24, y + 12, FAINT, false);
					int ey = y + 22;
					for (int i = 0; i < Math.min(4, c.enchants().size()); i++) {
						ctx.drawText(textRenderer, textRenderer.trimToWidth(c.enchants().get(i), b.w()), x, ey, 0xFFB48BFF, false);
						ey += 9;
					}
				}
			}
			case "image" -> {
				Invites.Picture p = Invites.picture(m.body());
				int pw = b.w();
				if (p != null) {
					int ph = Math.round(p.h() * (pw / (float) p.w()));
					ctx.drawTexture(RenderPipelines.GUI_TEXTURED, p.id(), x, y, 0f, 0f, pw, ph, p.w(), p.h(), p.w(), p.h());
					if (clickable) buttons.add(new Btn(x, y, pw, ph, () -> Util.getOperatingSystem().open(URI.create(Invites.publicUrl(m.body())))));
					ctx.drawText(textRenderer, "нажми — открыть", x, y + ph + 2, FAINT, false);
				} else {
					Render2D.rect(ctx, x, y, pw, 60, 4, 0xFF15151B);
					ctx.drawText(textRenderer, "▨ загрузка…", x + 6, y + 26, DIM, false);
				}
			}
			case "invite" -> {
				String[] p = m.body().split("\\|", 2);
				String label = p.length > 1 ? p[1] : p[0];
				ctx.drawText(textRenderer, textRenderer.trimToWidth("» Зовёт в мир: " + label, b.w()), x, y, CYAN, false);
				if (!b.mine() && clickable) button(ctx, "Зайти", x, y + 12, 60, 14, () -> Invites.join(p[0], label));
				else ctx.drawText(textRenderer, b.mine() ? "приглашение отправлено" : p[0], x, y + 14, FAINT, false);
			}
			case "where" -> {
				ctx.drawText(textRenderer, "? Где ты?", x, y, CYAN, false);
				if (!b.mine() && clickable) {
					final String from = m.from();
					button(ctx, "Отправить координаты", x, y + 12, 130, 14, () -> SocialService.sendMyPosition(from, "Я здесь"));
				}
			}
			default -> {
				for (int i = 0; i < b.lines().size(); i++) ctx.drawText(textRenderer, b.lines().get(i), x, y + i * 10, TEXT, false);
			}
		}
		// время и «прочитано»
		boolean hasRx = !SocialService.reactionsOf(m.id()).isEmpty();
		int timeY = y0 + b.h() - 9 - (hasRx ? 12 : 0);
		String time = TIME.format(Instant.ofEpochSecond(m.at()));
		boolean read = b.mine() && m.id() <= readUpto;
		if (b.mine()) time += read ? "  ✔✔" : "  ✔";
		int tw = textRenderer.getWidth(time);
		ctx.drawText(textRenderer, time, x + b.w() - tw, timeY, read ? CYAN : FAINT, false);
		if (hasRx) {
			Map<String, String> rx = SocialService.reactionsOf(m.id());
			int rxX = x;
			for (int i = 0; i < SocialService.REACTIONS.length; i++) {
				int count = 0;
				for (String v : rx.values()) if (v.equals(SocialService.REACTIONS[i])) count++;
				if (count == 0) continue;
				String t = SocialService.REACTION_ICONS[i] + (count > 1 ? String.valueOf(count) : "");
				int rw = textRenderer.getWidth(t) + 6;
				Render2D.rect(ctx, rxX, timeY + 11, rw, 10, 4, 0xFF34344A);
				ctx.drawText(textRenderer, t, rxX + 3, timeY + 12, 0xFFFF8FA8, false);
				rxX += rw + 3;
			}
		}
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		super.renderBackground(ctx, mx, my, delta);
		Render2D.outline(ctx, left() - 12, 6, panelW() + 24, height - 12, 8, 0x22FFFFFF, 0xF0121217);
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
		SocialService.send(selected, text, "text", replyTo, e -> sendError = e);
		msgField.setText("");
		lastMsgText = "";
		replyTo = 0;
		chatScroll = 0;
	}

	private void button(DrawContext ctx, String label, int x, int y, int w, int h, Runnable action) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, h);
		Render2D.rect(ctx, x, y, w, h, 4, hover ? 0xFF2C2C38 : 0xFF23232C);
		String t = textRenderer.trimToWidth(label, w - 4);
		ctx.drawText(textRenderer, t, x + (w - textRenderer.getWidth(t)) / 2, y + (h - 8) / 2 + 1, TEXT, false);
		buttons.add(new Btn(x, y, w, h, action));
	}

	private void toggle(DrawContext ctx, String label, int x, int y, int w, int h, int color, Runnable action) {
		boolean hover = Render2D.inside(mouseX, mouseY, x, y, w, h);
		Render2D.rect(ctx, x, y, w, h, 4, hover ? 0xFF22222C : 0xFF1A1A21);
		ctx.drawText(textRenderer, textRenderer.trimToWidth(label, w - 6), x + 4, y + (h - 8) / 2 + 1, color, false);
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
			if (getFocused() == statusField) {
				SocialService.setStatus(statusField.getText().trim(), SocialService.myDnd(), SocialService.myShare());
				setFocused(null);
				return true;
			}
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		if (mx < rightX()) listScroll -= (int) Math.round(vertical * 16);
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
