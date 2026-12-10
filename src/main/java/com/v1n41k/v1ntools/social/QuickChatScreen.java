package com.v1n41k.v1ntools.social;

import com.v1n41k.v1ntools.ui.Render2D;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Быстрый чат (J): маленькое окно поверх игры, чтобы написать другу, не открывая большое меню.
 * Tab — следующий друг, Enter — отправить, Esc — закрыть.
 */
public class QuickChatScreen extends Screen {
	private static final int W = 260, LINES = 8;
	private TextFieldWidget field;
	private String who;
	private String status;
	private String lastText = "";

	public QuickChatScreen() {
		super(Text.literal("Быстрый чат"));
	}

	@Override
	protected void init() {
		if (who == null) {
			who = SocialService.lastChatWith();
			if (who == null || SocialService.friend(who) == null) {
				for (SocialService.Friend f : SocialService.friends()) { if (f.online()) { who = f.name(); break; } }
				if (who == null && !SocialService.friends().isEmpty()) who = SocialService.friends().get(0).name();
			}
		}
		field = new TextFieldWidget(textRenderer, 8, height - 40, W - 16, 16, Text.literal("Сообщение"));
		field.setMaxLength(300);
		field.setPlaceholder(Text.literal(who == null ? "нет друзей" : "сообщение для " + who).withColor(0xFF5C5C68));
		addDrawableChild(field);
		setInitialFocus(field);
		SocialService.screenOpen = true;
		SocialService.openChat = who;
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		// игра остаётся видна — фон не затемняем
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		int x = 4, h = LINES * 10 + 52;
		int y = height - 20 - h;
		Render2D.rect(ctx, x, y, W, h + 16, 6, 0xC0101014);
		String head = who == null ? "Друзей пока нет" : who + (SocialService.isOnline(who) ? "  ● в сети" : "  ○ не в сети");
		SocialService.Friend f = who != null ? SocialService.friend(who) : null;
		if (f != null && f.typing()) head = who + "  печатает…";
		ctx.drawText(textRenderer, head, x + 6, y + 5, 0xFFF1F1F4, false);
		ctx.drawText(textRenderer, "Tab — другой друг", x + W - 6 - textRenderer.getWidth("Tab — другой друг"), y + 5, 0xFF5C5C68, false);

		if (who != null) {
			SocialService.markRead(who);
			List<OrderedText> lines = new ArrayList<>();
			List<Integer> colors = new ArrayList<>();
			for (SocialService.Message m : SocialService.chat(who)) {
				boolean mine = m.from().equals(SocialService.me());
				for (OrderedText t : textRenderer.wrapLines(Text.literal((mine ? "Ты: " : m.from() + ": ") + SocialService.preview(m)), W - 14)) {
					lines.add(t);
					colors.add(mine ? 0xFFB8C2FF : 0xFFF1F1F4);
				}
			}
			int from = Math.max(0, lines.size() - LINES);
			for (int i = from; i < lines.size(); i++) {
				ctx.drawText(textRenderer, lines.get(i), x + 6, y + 18 + (i - from) * 10, colors.get(i), false);
			}
			if (lines.isEmpty()) ctx.drawText(textRenderer, "Сообщений пока нет.", x + 6, y + 18, 0xFF8C8C9A, false);
		}
		if (status != null) ctx.drawText(textRenderer, status, x + 6, height - 22, 0xFFFFC266, false);
		if (who != null && !field.getText().equals(lastText)) {
			lastText = field.getText();
			if (!lastText.isBlank()) SocialService.typing(who);
		}
		super.render(ctx, mx, my, delta);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.isEnter()) {
			if (who != null && !field.getText().isBlank()) {
				SocialService.send(who, field.getText(), e -> status = e);
				field.setText("");
			}
			return true;
		}
		if (input.getKeycode() == GLFW.GLFW_KEY_TAB) {
			List<SocialService.Friend> fr = SocialService.friends();
			if (!fr.isEmpty()) {
				int i = 0;
				for (int k = 0; k < fr.size(); k++) if (fr.get(k).name().equals(who)) i = k;
				who = fr.get((i + 1) % fr.size()).name();
				SocialService.openChat = who;
				field.setPlaceholder(Text.literal("сообщение для " + who).withColor(0xFF5C5C68));
			}
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void removed() {
		SocialService.screenOpen = false;
		SocialService.openChat = null;
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
