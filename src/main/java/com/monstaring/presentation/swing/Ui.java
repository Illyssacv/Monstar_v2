package com.monstaring.presentation.swing;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.monstaring.domain.exception.BusinessException;

import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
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
import java.util.function.Supplier;

/** Helper dùng chung cho các màn hình Swing: chạy nền, báo lỗi, form, combo, định dạng. */
public final class Ui {

    /** Nơi hiện thông báo thành công (Shell gắn vào). */
    static Consumer<String> statusSink = s -> {};

    private Ui() {}

    // ---------------- Theme ----------------
    /** Màu và kích thước nằm trong resources/themes/*.properties. */
    public static void applyTheme(boolean dark) {
        FlatLaf.registerCustomDefaultsSource("themes");
        if (dark) FlatDarkLaf.setup(); else FlatLightLaf.setup();
    }

    public static boolean isDark() {
        return FlatLaf.isLafDark();
    }

    public static void toggleTheme() {
        applyTheme(!isDark());
        FlatLaf.updateUI();
    }

    /** Màu của theme hiện tại, vd. "App.danger". */
    public static Color color(String key) {
        return UIManager.getColor(key);
    }

    static Color mix(Color a, Color b, double t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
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
        if (t instanceof BusinessException) return t.getMessage();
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

    /** Hỏi lại trước khi làm; nút mang đúng tên hành động. Enter mặc định = Quay lại. */
    public static boolean confirm(Component owner, String msg, String action) {
        Object[] options = {action, "Quay lại"};
        return JOptionPane.showOptionDialog(owner, msg, "Xác nhận", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[1]) == 0;
    }

    // ---------------- Component (kiểu chữ, màu: các [style] trong themes/FlatLaf.properties) ----------------
    public static <C extends JComponent> C style(C c, String styleClass) {
        c.putClientProperty(FlatClientProperties.STYLE_CLASS, styleClass);
        return c;
    }

    public static JLabel label(String text, String styleClass) {
        return style(new JLabel(text), styleClass);
    }

    public static JLabel section(String text) {
        return label(text, "section");
    }

    public static JLabel muted(String text) {
        return label(text, "muted");
    }

    public static JButton primary(String text) {
        return style(new JButton(text), "primary");
    }

    public static JButton danger(String text) {
        return style(new JButton(text), "danger");
    }

    /** Nút chỉ có icon; {@code name} là tooltip và tên cho trình đọc màn hình. */
    public static JButton iconButton(Icons icon, String name) {
        JButton b = new JButton(icon);
        b.setToolTipText(name);
        b.getAccessibleContext().setAccessibleName(name);
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        return b;
    }

    /** Ô tìm kiếm: Enter hoặc nút xóa (x) đều chạy {@code action}. */
    public static JTextField search(String placeholder, int columns, Runnable action) {
        JTextField f = field(placeholder);
        f.setColumns(columns);
        f.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON, new com.formdev.flatlaf.icons.FlatSearchIcon());
        f.putClientProperty(FlatClientProperties.TEXT_FIELD_CLEAR_CALLBACK, (Runnable) () -> {
            f.setText("");
            action.run();
        });
        f.addActionListener(e -> action.run());
        return f;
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
        p.add(label(title, "title"), BorderLayout.WEST);
        p.add(row(right), BorderLayout.EAST);
        return p;
    }

    /** Hàng ngang các component, cách nhau 8px. */
    public static JPanel row(JComponent... items) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        p.setOpaque(false);
        // FlowLayout chừa 8px ở hai mép: bù lại để hàng thẳng lề với tiêu đề và bảng
        p.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, -8));
        for (JComponent c : items) p.add(c);
        return p;
    }

    /** Hai nhóm component ở hai đầu một hàng. */
    public static JPanel bar(JComponent left, JComponent right) {
        JPanel p = new JPanel(new BorderLayout(12, 0));
        p.setOpaque(false);
        p.add(left, BorderLayout.WEST);
        p.add(right, BorderLayout.EAST);
        return p;
    }

    /** Tiêu đề khu vực ở trên, nội dung giãn bên dưới. */
    public static JPanel titled(JComponent head, JComponent body) {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setOpaque(false);
        p.add(head, BorderLayout.NORTH);
        p.add(body);
        return p;
    }

    /** Trang chuẩn: header + toolbar ở trên, nội dung ở giữa, cùng lề. */
    public static JPanel page(JComponent top, JComponent center) {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setBorder(BorderFactory.createEmptyBorder(22, 26, 24, 26));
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
            if (p.getComponentCount() > 0) p.add(Box.createVerticalStrut(12));
            p.add(c);
        }
        return p;
    }

    /** Khung nền trắng (tối: xám đậm), viền bo góc. */
    public static JPanel card(JComponent content) {
        JPanel p = style(new JPanel(new BorderLayout()), "card");
        p.add(content);
        return p;
    }

    /** Form 2 cột: nhãn – ô nhập. Tham số: "Nhãn", component, "Nhãn", component... */
    public static JPanel form(Object... pairs) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 0, 4, 0);
        c.anchor = GridBagConstraints.WEST;
        for (int i = 0; i < pairs.length; i += 2) {
            c.gridy = i / 2;
            c.gridx = 0;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            JLabel label = muted((String) pairs[i]);
            label.setLabelFor((JComponent) pairs[i + 1]);
            label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 14));
            p.add(label, c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            JComponent comp = (JComponent) pairs[i + 1];
            p.add(comp, c);
        }
        return p;
    }

    /** Form nhiều cột, nhãn nằm trên ô nhập. Tham số như {@link #form}. */
    public static JPanel fields(int cols, Object... pairs) {
        JPanel p = new JPanel(new GridLayout(0, cols, 16, 12));
        p.setOpaque(false);
        for (int i = 0; i < pairs.length; i += 2) {
            JComponent comp = (JComponent) pairs[i + 1];
            JLabel label = label((String) pairs[i], "small");
            label.setLabelFor(comp);
            JPanel cell = new JPanel(new BorderLayout(0, 4));
            cell.setOpaque(false);
            cell.add(label, BorderLayout.NORTH);
            cell.add(comp);
            p.add(cell);
        }
        return p;
    }

    /** Hộp thoại Lưu/Hủy chứa form, con trỏ đặt sẵn ở ô đầu. Trả về true nếu bấm Lưu. */
    private static boolean dialog(Component owner, String title, JPanel form) {
        Object[] options = {"Lưu", "Hủy"};
        JOptionPane pane = new JOptionPane(form, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION, null, options, options[0]) {
            @Override public void selectInitialValue() {
                super.selectInitialValue();
                ((JPanel) form.getComponent(0)).getComponent(1).requestFocusInWindow();
            }
        };
        JDialog d = pane.createDialog(owner, title);
        d.setVisible(true);
        d.dispose();
        return options[0].equals(pane.getValue());
    }

    /**
     * Mở form rồi lưu; lỗi thì báo và mở lại đúng form đó, dữ liệu đã nhập còn nguyên.
     * {@code read} đọc các ô nhập (trên luồng giao diện, được ném BusinessException) và trả về việc lưu để chạy nền.
     */
    public static <T> void save(Component owner, String title, JPanel form, Supplier<Callable<T>> read, Consumer<T> onOk) {
        if (!dialog(owner, title, form)) return;
        Consumer<Throwable> retry = err -> {
            error(owner, err);
            save(owner, title, form, read, onOk);
        };
        Callable<T> work;
        try {
            work = read.get();
        } catch (BusinessException e) {
            retry.accept(e);
            return;
        }
        run(owner, work, onOk, retry);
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
    public static String payment(String method) {
        return switch (method) {
            case "CASH" -> "Tiền mặt";
            case "QR" -> "Chuyển khoản QR";
            default -> "Thẻ";
        };
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public static String money(BigDecimal v) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.of("vi", "VN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(v == null ? BigDecimal.ZERO : v) + " ₫";
    }

    /** Đọc số tiền VND: 20000, 20.000, 20,000 hay 20 000 đều là hai mươi nghìn; dạng khác (vd. 12.5) bị từ chối. */
    public static BigDecimal parseMoney(String text) {
        String t = text.trim();
        if (!t.matches("\\d+|\\d{1,3}([., ]\\d{3})+")) throw BusinessException.badRequest("Số tiền không hợp lệ: \"" + t + "\"");
        return new BigDecimal(t.replaceAll("[., ]", ""));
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
