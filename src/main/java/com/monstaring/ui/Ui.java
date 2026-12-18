package com.monstaring.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.monstaring.service.AppException;

import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;

/** Helper dùng chung cho các màn hình Swing: chạy nền, báo lỗi, form, combo, định dạng. */
public final class Ui {

    public static final String ACCENT_HEX = "#2F6FED";
    public static final Color SUCCESS = new Color(0x1E9E5A);
    public static final Color DANGER = new Color(0xD64545);
    public static final Color MUTED = new Color(0x8A8F98);

    /** Thanh trạng thái của MainFrame (thông báo thành công). */
    static Consumer<String> statusSink = s -> {};

    private Ui() {}

    // ---------------- Theme ----------------
    public static void applyTheme(boolean dark) {
        if (dark) FlatDarkLaf.setup(); else FlatLightLaf.setup();
    }

    public static boolean isDark() {
        return FlatLaf.isLafDark();
    }

    public static void toggleTheme() {
        applyTheme(!isDark());
        FlatLaf.updateUI();
    }

    // ---------------- Chạy nền (không khóa giao diện khi truy vấn DB) ----------------
    public static <T> void run(Component owner, Callable<T> work, Consumer<T> onOk) {
        run(owner, work, onOk, err -> error(owner, err));
    }

    public static <T> void run(Component owner, Callable<T> work, Consumer<T> onOk, Consumer<Throwable> onErr) {
        Window w = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
        if (w != null) w.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }

            @Override protected void done() {
                if (w != null) w.setCursor(Cursor.getDefaultCursor());
                try {
                    onOk.accept(get());
                } catch (ExecutionException e) {
                    onErr.accept(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    /** Chạy tác vụ không trả về giá trị. */
    public static void exec(Component owner, ThrowingRunnable work, Runnable onOk) {
        run(owner, () -> { work.run(); return Boolean.TRUE; }, x -> onOk.run());
    }

    @FunctionalInterface
    public interface ThrowingRunnable { void run() throws Exception; }

    // ---------------- Thông báo ----------------
    public static String message(Throwable t) {
        if (t instanceof AppException) return t.getMessage();
        if (t instanceof SQLException e) {
            return switch (e.getErrorCode()) {
                case 1062 -> "Dữ liệu bị trùng (đã tồn tại).";
                case 1451 -> "Không thể xóa: dữ liệu đang được dùng ở nơi khác.";
                case 1452 -> "Dữ liệu liên kết không hợp lệ.";
                case 3819 -> "Giá trị không hợp lệ (vi phạm ràng buộc).";
                default -> "Lỗi cơ sở dữ liệu: " + e.getMessage();
            };
        }
        t.printStackTrace();
        return "Lỗi: " + t.getMessage();
    }

    public static void error(Component owner, Throwable t) {
        error(owner, message(t));
    }

    public static void error(Component owner, String msg) {
        JOptionPane.showMessageDialog(owner, msg, "Lỗi", JOptionPane.ERROR_MESSAGE);
    }

    public static void ok(String msg) {
        statusSink.accept(msg);
    }

    public static boolean confirm(Component owner, String msg) {
        return JOptionPane.showConfirmDialog(owner, msg, "Xác nhận",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    // ---------------- Component ----------------
    public static JLabel title(String text) {
        JLabel l = new JLabel(text);
        l.putClientProperty(FlatClientProperties.STYLE_CLASS, "h2");
        return l;
    }

    public static JLabel section(String text) {
        JLabel l = new JLabel(text);
        l.putClientProperty(FlatClientProperties.STYLE_CLASS, "h4");
        return l;
    }

    public static JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(MUTED);
        return l;
    }

    public static JButton primary(String text) {
        JButton b = new JButton(text);
        b.putClientProperty(FlatClientProperties.STYLE,
                "background:" + ACCENT_HEX + ";foreground:#FFFFFF;font:bold;borderWidth:0;focusWidth:0");
        return b;
    }

    public static JButton danger(String text) {
        JButton b = new JButton(text);
        b.putClientProperty(FlatClientProperties.STYLE,
                "background:#D64545;foreground:#FFFFFF;borderWidth:0;focusWidth:0");
        return b;
    }

    public static JTextField field(String placeholder) {
        JTextField f = new JTextField(16);
        f.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        f.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        return f;
    }

    /** Text đã trim, rỗng → null. */
    public static String str(JTextField f) {
        String s = f.getText().trim();
        return s.isEmpty() ? null : s;
    }

    /** Tiêu đề trang bên trái, các nút bên phải. */
    public static JPanel header(String title, JComponent... right) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.add(title(title), BorderLayout.WEST);
        p.add(row(right), BorderLayout.EAST);
        return p;
    }

    /** Hàng ngang các component, cách nhau 8px. */
    public static JPanel row(JComponent... items) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        p.setOpaque(false);
        for (JComponent c : items) p.add(c);
        return p;
    }

    /** Trang chuẩn: header + toolbar ở trên, nội dung ở giữa, lề 20px. */
    public static JPanel page(JComponent top, JComponent center) {
        JPanel p = new JPanel(new BorderLayout(0, 14));
        p.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        p.add(top, BorderLayout.NORTH);
        p.add(center, BorderLayout.CENTER);
        return p;
    }

    public static JPanel stack(JComponent... items) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        for (JComponent c : items) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            // Chỉ bảng/danh sách (JScrollPane) được giãn cao; form, nút giữ chiều cao tự nhiên
            if (!(c instanceof JScrollPane)) c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
            p.add(c);
            p.add(Box.createVerticalStrut(10));
        }
        return p;
    }

    /** Khung "card" có viền bo góc. */
    public static JPanel card(JComponent content) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(
                new com.formdev.flatlaf.ui.FlatLineBorder(new Insets(0, 0, 0, 0), UIManager.getColor("Component.borderColor"), 1, 16),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)));
        p.add(content);
        return p;
    }

    /** Form 2 cột: nhãn – ô nhập. Tham số: "Nhãn", component, "Nhãn", component... */
    public static JPanel form(Object... pairs) {
        JPanel p = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 4, 5, 4);
        c.anchor = GridBagConstraints.WEST;
        for (int i = 0; i < pairs.length; i += 2) {
            c.gridy = i / 2;
            c.gridx = 0;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            p.add(new JLabel((String) pairs[i]), c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            JComponent comp = (JComponent) pairs[i + 1];
            if (comp instanceof JTextField tf && tf.getColumns() < 22) tf.setColumns(22);
            p.add(comp, c);
        }
        return p;
    }

    /** Hộp thoại OK/Hủy chứa form. Trả về true nếu bấm OK. */
    public static boolean dialog(Component owner, String title, JComponent form) {
        return JOptionPane.showConfirmDialog(owner, form, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    /** Combo hiển thị item bằng hàm label; item null hiển thị nullLabel. */
    public static <T> JComboBox<T> combo(Function<T, String> label, String nullLabel) {
        JComboBox<T> cb = new JComboBox<>();
        cb.setRenderer(new DefaultListCellRenderer() {
            @Override
            @SuppressWarnings("unchecked")
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
                String text = value == null ? nullLabel : label.apply((T) value);
                return super.getListCellRendererComponent(list, text, index, sel, focus);
            }
        });
        return cb;
    }

    public static <T> void setItems(JComboBox<T> cb, List<T> items, boolean withNull) {
        Object prev = cb.getSelectedItem();
        cb.removeAllItems();
        if (withNull) cb.addItem(null);
        items.forEach(cb::addItem);
        if (prev != null && items.contains(prev)) cb.setSelectedItem(prev);
        else if (withNull) cb.setSelectedIndex(0);
    }

    @SuppressWarnings("unchecked")
    public static <T> T selected(JComboBox<T> cb) {
        return (T) cb.getSelectedItem();
    }

    /** Ô chọn ngày dd/MM/yyyy. */
    public static JSpinner dateSpinner(LocalDate value) {
        JSpinner s = new JSpinner(new SpinnerDateModel());
        s.setEditor(new JSpinner.DateEditor(s, "dd/MM/yyyy"));
        s.setValue(Date.from(value.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        return s;
    }

    public static LocalDate date(JSpinner s) {
        return ((Date) s.getValue()).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    // ---------------- Định dạng ----------------
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public static String money(BigDecimal v) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("vi", "VN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(v == null ? BigDecimal.ZERO : v) + " ₫";
    }

    public static String date(LocalDate d) {
        return d == null ? "" : DATE.format(d);
    }

    public static String dateTime(OffsetDateTime t) {
        return t == null ? "" : DATE_TIME.format(t.atZoneSameInstant(ZoneId.systemDefault()));
    }

    public static String time(OffsetDateTime t) {
        return t == null ? "—" : TIME.format(t.atZoneSameInstant(ZoneId.systemDefault()));
    }

    public static String time(LocalTime t) {
        return t == null ? "" : TIME.format(t);
    }
}
