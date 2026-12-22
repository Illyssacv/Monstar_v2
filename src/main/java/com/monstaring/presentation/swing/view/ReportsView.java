package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** UC-01: báo cáo doanh thu – KPI, biểu đồ theo ngày, top sản phẩm. */
public class ReportsView extends JPanel {

    private final AppServices s;
    private final JSpinner from = Ui.dateSpinner(LocalDate.now().withDayOfMonth(1));
    private final JSpinner to = Ui.dateSpinner(LocalDate.now());
    private final JLabel revenue = kpiValue();
    private final JLabel orderCount = kpiValue();
    private final JLabel average = kpiValue();
    private final BarChart chart = new BarChart();
    private final BeanTable<Map<String, Object>> top = new BeanTable<Map<String, Object>>("Chưa có dữ liệu")
            .col("Sản phẩm", m -> m.get("name")).width(170)
            .num("SL", m -> m.get("quantity")).width(50)
            .num("Doanh thu", m -> Ui.money((BigDecimal) m.get("revenue")));

    public ReportsView(AppServices s) {
        super(new BorderLayout());
        this.s = s;

        JButton view = Ui.primary("Xem báo cáo");
        view.addActionListener(e -> load());

        JPanel kpis = new JPanel(new GridLayout(1, 3, 20, 0));
        kpis.setOpaque(false);
        kpis.add(Ui.card(Ui.stack(Ui.muted("Doanh thu"), revenue)));
        kpis.add(Ui.card(Ui.stack(Ui.muted("Số hóa đơn"), orderCount)));
        kpis.add(Ui.card(Ui.stack(Ui.muted("Trung bình mỗi hóa đơn"), average)));

        JScrollPane topScroll = top.scroll();
        topScroll.setPreferredSize(new Dimension(390, 0));
        JPanel center = new JPanel(new BorderLayout(20, 0));
        center.setOpaque(false);
        center.add(Ui.titled(Ui.section("Doanh thu theo ngày"), Ui.card(chart)));
        center.add(Ui.titled(Ui.section("5 sản phẩm bán chạy nhất"), topScroll), BorderLayout.EAST);

        add(Ui.page(Ui.stack(Ui.bar(Ui.label("Báo cáo doanh thu", "title"), Ui.row(from, Ui.muted("đến"), to, view)), kpis), center));
        load();
    }

    private static JLabel kpiValue() {
        return Ui.label("—", "figure");
    }

    @SuppressWarnings("unchecked")
    private void load() {
        LocalDate f = Ui.date(from), t = Ui.date(to);
        if (f.isAfter(t)) {
            Ui.error(this, "Ngày bắt đầu phải trước ngày kết thúc.");
            return;
        }
        Ui.run(this, () -> s.reports.sales(f, t), data -> {
            Map<String, Object> sum = (Map<String, Object>) data.get("summary");
            revenue.setText(Ui.money((BigDecimal) sum.get("revenue")));
            orderCount.setText(String.valueOf(sum.get("orderCount")));
            average.setText(Ui.money((BigDecimal) sum.get("averageOrder")));
            chart.setData(f, t, (List<Map<String, Object>>) data.get("byDay"));
            top.setRows((List<Map<String, Object>>) data.get("topProducts"));
        });
    }

    /** Biểu đồ cột doanh thu theo ngày, vẽ bằng Java2D. Ngày không bán được gì vẫn chiếm một ô trên trục. */
    private static final class BarChart extends JComponent {
        private static final int LEFT = 56, RIGHT = 4, TOP = 12, BOTTOM = 28;

        private record Day(LocalDate date, double revenue, Object orders) {}

        private List<Day> days = List.of();
        private int hover = -1;

        BarChart() {
            setPreferredSize(new Dimension(500, 300));
            setToolTipText(""); // bật tooltip, nội dung ở getToolTipText(MouseEvent)
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) { setHover(dayAt(e.getX())); }
                @Override public void mouseExited(MouseEvent e) { setHover(-1); }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        void setData(LocalDate from, LocalDate to, List<Map<String, Object>> rows) {
            Map<LocalDate, Map<String, Object>> byDate = new HashMap<>();
            rows.forEach(m -> byDate.put((LocalDate) m.get("date"), m));
            hover = -1;
            days = rows.isEmpty() ? List.of() : from.datesUntil(to.plusDays(1)).map(d -> {
                Map<String, Object> m = byDate.get(d);
                return m == null ? new Day(d, 0, 0) : new Day(d, ((BigDecimal) m.get("revenue")).doubleValue(), m.get("orderCount"));
            }).toList();
            repaint();
        }

        private void setHover(int i) {
            if (i != hover) {
                hover = i;
                repaint();
            }
        }

        private int dayAt(int x) {
            if (days.isEmpty() || x < LEFT || x >= getWidth() - RIGHT) return -1;
            return Math.min(days.size() - 1, (x - LEFT) * days.size() / (getWidth() - LEFT - RIGHT));
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            int i = dayAt(e.getX());
            if (i < 0) return null;
            Day d = days.get(i);
            return Ui.date(d.date()) + ": " + Ui.money(BigDecimal.valueOf(d.revenue())) + ", " + d.orders() + " hóa đơn";
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(UIManager.getFont("Label.font").deriveFont(12f));
            FontMetrics fm = g.getFontMetrics();
            int w = getWidth(), h = getHeight();

            if (days.isEmpty()) {
                g.setColor(Ui.color("App.muted"));
                String msg = "Không có doanh thu trong khoảng này";
                g.drawString(msg, (w - fm.stringWidth(msg)) / 2, h / 2);
                g.dispose();
                return;
            }

            double step = niceStep(days.stream().mapToDouble(Day::revenue).max().orElse(0));
            double max = step * 4;
            int plotH = h - BOTTOM - TOP, plotW = w - LEFT - RIGHT;
            for (int i = 0; i <= 4; i++) {
                int y = TOP + plotH - plotH * i / 4;
                g.setColor(Ui.color("App.line"));
                g.drawLine(LEFT, y, w - RIGHT, y);
                g.setColor(Ui.color("App.muted"));
                String label = shortMoney(step * i);
                g.drawString(label, LEFT - 10 - fm.stringWidth(label), y + fm.getAscent() / 2 - 1);
            }

            int n = days.size();
            double slot = (double) plotW / n;
            double barW = Math.max(1, Math.min(32, slot * 0.7));
            int labelEvery = Math.max(1, (int) Math.ceil(n * 52.0 / plotW));
            for (int i = 0; i < n; i++) {
                Day d = days.get(i);
                double x = LEFT + slot * i + (slot - barW) / 2, bh = plotH * d.revenue() / max;
                if (bh > 0) {
                    g.setColor(Ui.color(i == hover ? "App.accentHover" : "App.accent"));
                    double r = Math.min(8, barW);
                    // Bo góc đầu cột, chân cột phẳng trên trục
                    Area bar = new Area(new RoundRectangle2D.Double(x, TOP + plotH - bh, barW, bh + r, r, r));
                    bar.intersect(new Area(new Rectangle2D.Double(x, TOP, barW, plotH)));
                    g.fill(bar);
                }
                if (i % labelEvery == 0) {
                    String label = String.format("%02d/%02d", d.date().getDayOfMonth(), d.date().getMonthValue());
                    g.setColor(Ui.color("App.muted"));
                    g.drawString(label, (int) (x + barW / 2 - fm.stringWidth(label) / 2.0), h - 8);
                }
            }
            g.dispose();
        }

        /** Khoảng chia trục Y tròn số (1, 2, 2.5, 5 × 10ⁿ) sao cho 4 khoảng phủ hết {@code max}. */
        private static double niceStep(double max) {
            if (max <= 0) return 1;
            double pow = Math.pow(10, Math.floor(Math.log10(max / 4)));
            for (double k : new double[]{1, 2, 2.5, 5}) if (k * pow * 4 >= max) return k * pow;
            return 10 * pow;
        }

        private static String shortMoney(double v) {
            DecimalFormat f = new DecimalFormat("#.##");
            if (v >= 1_000_000) return f.format(v / 1_000_000) + "tr";
            if (v >= 1_000) return f.format(v / 1_000) + "k";
            return f.format(v);
        }
    }
}
