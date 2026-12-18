package com.monstaring.presentation.swing.view;

import com.formdev.flatlaf.FlatClientProperties;
import com.monstaring.application.AppServices;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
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
            .col("Sản phẩm", m -> m.get("name"))
            .num("Số lượng", m -> m.get("quantity"))
            .num("Doanh thu", m -> Ui.money((BigDecimal) m.get("revenue")));

    public ReportsView(AppServices s) {
        super(new BorderLayout());
        this.s = s;

        JButton view = Ui.primary("Xem báo cáo");
        view.addActionListener(e -> load());

        JPanel kpis = new JPanel(new GridLayout(1, 3, 16, 0));
        kpis.setOpaque(false);
        kpis.add(Ui.card(Ui.stack(Ui.muted("Doanh thu"), revenue)));
        kpis.add(Ui.card(Ui.stack(Ui.muted("Số hóa đơn"), orderCount)));
        kpis.add(Ui.card(Ui.stack(Ui.muted("Trung bình / hóa đơn"), average)));

        JPanel chartCard = Ui.card(chart);
        JScrollPane topScroll = top.scroll();
        topScroll.setPreferredSize(new Dimension(380, 0));
        JPanel topCard = new JPanel(new BorderLayout(0, 8));
        topCard.setOpaque(false);
        topCard.add(Ui.section("Top 5 sản phẩm bán chạy"), BorderLayout.NORTH);
        topCard.add(topScroll);

        JPanel center = new JPanel(new BorderLayout(16, 0));
        center.setOpaque(false);
        JPanel chartBox = new JPanel(new BorderLayout(0, 8));
        chartBox.setOpaque(false);
        chartBox.add(Ui.section("Doanh thu theo ngày"), BorderLayout.NORTH);
        chartBox.add(chartCard);
        center.add(chartBox);
        center.add(topCard, BorderLayout.EAST);

        JPanel topArea = Ui.stack(Ui.header("Báo cáo doanh thu"),
                Ui.row(new JLabel("Từ"), from, new JLabel("Đến"), to, view), kpis);
        add(Ui.page(topArea, center));
        load();
    }

    private static JLabel kpiValue() {
        JLabel l = new JLabel("—");
        l.putClientProperty(FlatClientProperties.STYLE_CLASS, "h2");
        return l;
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
            chart.setData((List<Map<String, Object>>) data.get("byDay"));
            top.setRows((List<Map<String, Object>>) data.get("topProducts"));
        });
    }

    /** Biểu đồ cột doanh thu theo ngày, vẽ bằng Java2D. */
    private static final class BarChart extends JComponent {
        private List<Map<String, Object>> data = List.of();

        BarChart() {
            setPreferredSize(new Dimension(500, 300));
        }

        void setData(List<Map<String, Object>> data) {
            this.data = data;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            int left = 64, bottom = 28, topPad = 18;
            FontMetrics fm = g.getFontMetrics();
            Color text = UIManager.getColor("Label.foreground");
            Color grid = UIManager.getColor("Component.borderColor");

            if (data.isEmpty()) {
                g.setColor(Ui.MUTED);
                String msg = "Không có doanh thu trong khoảng này";
                g.drawString(msg, (w - fm.stringWidth(msg)) / 2, h / 2);
                g.dispose();
                return;
            }

            double max = data.stream().mapToDouble(m -> ((BigDecimal) m.get("revenue")).doubleValue()).max().orElse(1);
            if (max <= 0) max = 1;
            int plotH = h - bottom - topPad, plotW = w - left - 8;

            // Lưới ngang + nhãn trục Y (4 mức)
            for (int i = 0; i <= 4; i++) {
                int y = topPad + plotH - plotH * i / 4;
                g.setColor(grid);
                g.drawLine(left, y, w - 8, y);
                g.setColor(Ui.MUTED);
                String label = shortMoney(max * i / 4);
                g.drawString(label, left - 8 - fm.stringWidth(label), y + fm.getAscent() / 2 - 1);
            }

            int n = data.size();
            double slot = (double) plotW / n;
            int barW = (int) Math.max(4, Math.min(48, slot * 0.6));
            int labelEvery = Math.max(1, (int) Math.ceil(n / (plotW / 48.0)));
            for (int i = 0; i < n; i++) {
                Map<String, Object> m = data.get(i);
                double v = ((BigDecimal) m.get("revenue")).doubleValue();
                int bh = (int) (plotH * v / max);
                int x = left + (int) (slot * i + (slot - barW) / 2);
                g.setColor(Color.decode(Ui.ACCENT_HEX));
                g.fillRoundRect(x, topPad + plotH - bh, barW, bh, 6, 6);
                if (i % labelEvery == 0) {
                    LocalDate d = (LocalDate) m.get("date");
                    String dl = String.format("%02d/%02d", d.getDayOfMonth(), d.getMonthValue());
                    g.setColor(text);
                    g.drawString(dl, x + barW / 2 - fm.stringWidth(dl) / 2, h - 8);
                }
            }
            g.dispose();
        }

        private static String shortMoney(double v) {
            if (v >= 1_000_000) return String.format("%.1ftr", v / 1_000_000);
            if (v >= 1_000) return String.format("%.0fk", v / 1_000);
            return String.format("%.0f", v);
        }
    }
}
