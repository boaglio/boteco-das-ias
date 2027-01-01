package com.boaglio.boteco.das.ias.render;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/**
 * Draws the brand name and the edition line (release date and number) over the
 * bottom of the brand logo, so each release gets its own ready-to-share logo.
 * All sizes are relative to the logo's width, so any logo resolution works.
 */
final class LogoStamper {

    /** Used when installed; Java falls back to its default sans-serif otherwise. */
    private static final String FONT = "Noto Sans";
    private static final Color SHADE = new Color(10, 9, 14, 225);
    private static final Color SHADOW = new Color(0, 0, 0, 200);
    private static final Color EDITION_COLOR = new Color(0xFFD2C4);

    private LogoStamper() {
    }

    /** Writes a copy of {@code source} to {@code target} (PNG) with both lines of text on it. */
    static void stamp(Path source, Path target, String brand, String edition) throws IOException {
        var logo = ImageIO.read(source.toFile());
        if (logo == null) {
            throw new IOException("Logo is not a readable image: " + source);
        }
        var width = logo.getWidth();
        var height = logo.getHeight();
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.drawImage(logo, 0, 0, null);

            // Darken the bottom so the text stays readable over any logo.
            var shadeTop = height - Math.round(width * .32f);
            g.setPaint(new GradientPaint(0, shadeTop, new Color(10, 9, 14, 0), 0, height, SHADE));
            g.fillRect(0, shadeTop, width, height - shadeTop);

            var editionBaseline = height - width * .055f;
            drawCentered(g, edition, font(width * .052f, .06f), EDITION_COLOR, width, editionBaseline);
            drawCentered(g, brand, font(width * .088f, 0f), Color.WHITE, width, editionBaseline - width * .078f);
        } finally {
            g.dispose();
        }
        ImageIO.write(image, "png", target.toFile());
    }

    private static Font font(float size, float tracking) {
        return new Font(FONT, Font.BOLD, 1).deriveFont(size)
                .deriveFont(Map.of(TextAttribute.TRACKING, tracking));
    }

    private static void drawCentered(Graphics2D g, String text, Font font, Color color,
                                     int width, float baseline) {
        g.setFont(font);
        var x = (float) (width - g.getFontMetrics().getStringBounds(text, g).getWidth()) / 2;
        var offset = Math.max(1f, width / 300f);
        g.setColor(SHADOW);
        g.drawString(text, x + offset, baseline + offset);
        g.setColor(color);
        g.drawString(text, x, baseline);
    }
}
