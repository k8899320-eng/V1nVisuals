package com.v1n41k.v1ntools.record;

import com.v1n41k.v1ntools.Config;
import com.v1n41k.v1ntools.V1nToolsClient;
import com.v1n41k.v1ntools.skin.SkinService;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/** Картинка водяного знака «V1nVisuals · ник» для записи. Рисуется один раз при запуске записи. */
final class Watermark {
	private Watermark() {}

	static Path make(Path dir, int videoHeight) {
		try {
			String text = "V1nVisuals";
			if (Config.INSTANCE.rec.watermarkNick) text += "  ·  " + SkinService.username();
			int size = Math.max(12, Math.round(videoHeight * 0.032f));
			Font bold = new Font(Font.SANS_SERIF, Font.BOLD, size);
			BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
			Graphics2D pg = probe.createGraphics();
			pg.setFont(bold);
			FontMetrics fm = pg.getFontMetrics();
			int w = fm.stringWidth(text) + size, h = fm.getHeight() + size / 3;
			pg.dispose();

			BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setFont(bold);
			int x = size / 2, y = size / 6 + fm.getAscent();
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
			g.setColor(Color.BLACK);
			g.drawString(text, x + Math.max(1, size / 14), y + Math.max(1, size / 14));
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f));
			// «V1n» белым, «Visuals» — фирменным сиреневым
			g.setColor(Color.WHITE);
			g.drawString("V1n", x, y);
			int vx = x + fm.stringWidth("V1n");
			g.setColor(new Color(0x8A9BEA));
			g.drawString("Visuals", vx, y);
			if (text.length() > "V1nVisuals".length()) {
				g.setColor(Color.WHITE);
				g.drawString(text.substring("V1nVisuals".length()), vx + fm.stringWidth("Visuals"), y);
			}
			g.dispose();
			Path out = dir.resolve("watermark.png");
			ImageIO.write(img, "png", out.toFile());
			return out;
		} catch (Throwable e) {
			V1nToolsClient.LOGGER.warn("V1nVisuals: водяной знак не создан", e);
			return null;
		}
	}
}
