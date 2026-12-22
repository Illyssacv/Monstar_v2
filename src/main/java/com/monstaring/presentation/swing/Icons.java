package com.monstaring.presentation.swing;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Consumer;

/** Icon nét mảnh vẽ bằng Java2D trên lưới 20×20 (nét ở mọi độ phân giải, màu theo component). */
public enum Icons implements Icon {

    CART(g -> {
        line(g, 1.5, 3, 4, 3, 6.3, 12.5, 15.5, 12.5, 17.8, 6, 4.8, 6);
        dot(g, 7.5, 16.2, 1.2);
        dot(g, 14.3, 16.2, 1.2);
    }),
    RECEIPT(g -> {
        line(g, 4, 18, 4, 2.5, 16, 2.5, 16, 18, 13, 16, 10, 18, 7, 16, 4, 18);
        line(g, 7, 6.5, 13, 6.5);
        line(g, 7, 10.5, 13, 10.5);
    }),
    PERSON(g -> {
        g.draw(new Ellipse2D.Double(6.5, 2.5, 7, 7));
        g.draw(new Arc2D.Double(3, 12, 14, 12, 0, 180, Arc2D.CHORD));
    }),
    BAG(g -> {
        line(g, 4, 6.5, 16, 6.5, 17, 17.5, 3, 17.5, 4, 6.5);
        g.draw(new Arc2D.Double(7, 2.5, 6, 8, 0, 180, Arc2D.OPEN));
    }),
    TAG(g -> {
        line(g, 2.5, 2.5, 10, 2.5, 17.5, 10, 10, 17.5, 2.5, 10, 2.5, 2.5);
        dot(g, 6.5, 6.5, 1.2);
    }),
    BOX(g -> {
        g.draw(new RoundRectangle2D.Double(2, 3, 16, 4.5, 1.5, 1.5));
        line(g, 3.5, 7.5, 3.5, 17, 16.5, 17, 16.5, 7.5);
        line(g, 8, 11, 12, 11);
    }),
    CLOCK(g -> {
        g.draw(new Ellipse2D.Double(2.5, 2.5, 15, 15));
        line(g, 10, 6, 10, 10, 13, 12);
    }),
    BADGE(g -> {
        g.draw(new RoundRectangle2D.Double(2, 4, 16, 12.5, 3, 3));
        g.draw(new Ellipse2D.Double(5, 7, 3.6, 3.6));
        line(g, 4.8, 13.5, 8.8, 13.5);
        line(g, 11.5, 8.5, 15, 8.5);
        line(g, 11.5, 12, 15, 12);
    }),
    CHART(g -> {
        line(g, 2.5, 17.5, 17.5, 17.5);
        line(g, 5.5, 14, 5.5, 10.5);
        line(g, 10, 14, 10, 3.5);
        line(g, 14.5, 14, 14.5, 7.5);
    }),
    THEME(g -> {
        g.draw(new Ellipse2D.Double(3, 3, 14, 14));
        g.fill(new Arc2D.Double(3, 3, 14, 14, -90, 180, Arc2D.PIE));
    }),
    LOGOUT(g -> {
        line(g, 11, 3, 4, 3, 4, 17, 11, 17);
        line(g, 8.5, 10, 17.5, 10);
        line(g, 14.2, 6.7, 17.5, 10, 14.2, 13.3);
    }),
    CLOSE(g -> {
        line(g, 6, 6, 14, 14);
        line(g, 14, 6, 6, 14);
    }),
    PLUS(g -> {
        line(g, 10, 5.5, 10, 14.5);
        line(g, 5.5, 10, 14.5, 10);
    }),
    MINUS(g -> line(g, 5.5, 10, 14.5, 10)),
    PAW(g -> {
        g.fill(new Ellipse2D.Double(1.6, 6.8, 3.8, 5));
        g.fill(new Ellipse2D.Double(5.6, 2.2, 3.9, 5.4));
        g.fill(new Ellipse2D.Double(10.5, 2.2, 3.9, 5.4));
        g.fill(new Ellipse2D.Double(14.6, 6.8, 3.8, 5));
        Path2D pad = new Path2D.Double();
        pad.moveTo(10, 9);
        pad.curveTo(13, 9, 15.6, 12.6, 15.6, 15.2);
        pad.curveTo(15.6, 18.6, 12, 17.4, 10, 17.4);
        pad.curveTo(8, 17.4, 4.4, 18.6, 4.4, 15.2);
        pad.curveTo(4.4, 12.6, 7, 9, 10, 9);
        g.fill(pad);
    });

    private final Consumer<Graphics2D> painter;

    Icons(Consumer<Graphics2D> painter) { this.painter = painter; }

    @Override public int getIconWidth() { return 20; }
    @Override public int getIconHeight() { return 20; }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        boolean selected = c instanceof AbstractButton b && b.isSelected();
        boolean enabled = c == null || c.isEnabled();
        paint(g, x, y, 20, !enabled ? Ui.color("App.muted") : selected ? Ui.color("App.brand") : c.getForeground());
    }

    /** Vẽ ở kích thước bất kỳ (logo, họa tiết màn đăng nhập). */
    void paint(Graphics g0, double x, double y, double size, Color color) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.translate(x, y);
        g.scale(size / 20, size / 20);
        g.setColor(color);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        painter.accept(g);
        g.dispose();
    }

    private static void line(Graphics2D g, double... xy) {
        for (int i = 0; i + 3 < xy.length; i += 2) g.draw(new Line2D.Double(xy[i], xy[i + 1], xy[i + 2], xy[i + 3]));
    }

    private static void dot(Graphics2D g, double cx, double cy, double r) {
        g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    }

    private static final Color[] HUES = {
            new Color(0x0F766E), new Color(0xB7791F), new Color(0x5B5BD6),
            new Color(0xC2416B), new Color(0x2B7BB9), new Color(0x6B8E23)};

    /** Ô vuông màu với 2 chữ cái đầu; cùng {@code group} thì cùng màu (vd. theo danh mục). */
    public static Icon monogram(String text, int group, int size) {
        StringBuilder letters = new StringBuilder();
        for (String w : text.trim().split("\\s+")) {
            if (letters.length() < 2 && !w.isEmpty() && Character.isLetter(w.charAt(0))) letters.append(Character.toUpperCase(w.charAt(0)));
        }
        Color hue = HUES[Math.floorMod(group, HUES.length)];
        return new Icon() {
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }
            @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setColor(Ui.mix(Ui.color("App.card"), hue, Ui.isDark() ? 0.4 : 0.16));
                g.fillRoundRect(x, y, size, size, size / 3, size / 3);
                g.setColor(Ui.isDark() ? Ui.mix(hue, Color.WHITE, 0.65) : Ui.mix(hue, Color.BLACK, 0.2));
                g.setFont(c.getFont().deriveFont(Font.BOLD, size * 0.36f));
                FontMetrics fm = g.getFontMetrics();
                g.drawString(letters.toString(), x + (size - fm.stringWidth(letters.toString())) / 2,
                        y + (size - fm.getHeight()) / 2 + fm.getAscent());
                g.dispose();
            }
        };
    }
}
