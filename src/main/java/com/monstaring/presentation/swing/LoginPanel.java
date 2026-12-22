package com.monstaring.presentation.swing;

import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.*;
import java.awt.*;
import java.util.function.BiConsumer;

/** Màn hình đăng nhập: mảng thương hiệu bên trái, form bên phải. */
public class LoginPanel extends JPanel {

    private final JTextField username = Ui.field("vd. cashier01");
    private final JPasswordField password = new JPasswordField(22);
    private final JButton loginBtn = Ui.primary("Đăng nhập");
    private final JTextArea status = new JTextArea();
    private final BiConsumer<String, String> onLogin;

    public LoginPanel(BiConsumer<String, String> onLogin) {
        super(new GridLayout(1, 2));
        this.onLogin = onLogin;

        password.putClientProperty(FlatClientProperties.STYLE, "showRevealButton:true");
        status.setEditable(false);
        status.setFocusable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setOpaque(false);
        status.setVisible(false);

        JTextArea hint = Ui.style(new JTextArea("Tài khoản mẫu: manager01, cashier01, assistant01\nMật khẩu: 123456"), "small");
        hint.setEditable(false);
        hint.setFocusable(false);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setOpaque(false);

        status.setMargin(new Insets(0, 0, 0, 0));
        hint.setMargin(new Insets(0, 0, 0, 0));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        add(form, c, 0, Ui.label("Đăng nhập", "title"));
        add(form, c, 4, Ui.muted("Dùng tài khoản nhân viên của bạn."));
        add(form, c, 24, Ui.fields(1, "Tên đăng nhập", username, "Mật khẩu", password));
        add(form, c, 14, status);
        loginBtn.setPreferredSize(new Dimension(360, 42));
        add(form, c, 14, loginBtn);
        add(form, c, 22, hint);

        JPanel right = new JPanel(new GridBagLayout());
        right.add(form);
        add(new Brand());
        add(right);

        loginBtn.addActionListener(e -> submit());
        username.addActionListener(e -> password.requestFocusInWindow());
        password.addActionListener(e -> submit());
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }

    private static void add(JPanel form, GridBagConstraints c, int gapTop, JComponent comp) {
        c.insets = new Insets(gapTop, 0, 0, 0);
        form.add(comp, c);
    }

    private void submit() {
        String u = username.getText().trim();
        String p = new String(password.getPassword());
        if (!loginBtn.isEnabled()) return;
        if (u.isEmpty() || p.isEmpty()) {
            showError("Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.");
            return;
        }
        status.setVisible(false);
        onLogin.accept(u, p);
    }

    /** ready=false: khóa nút đăng nhập (đang kết nối / lỗi kết nối DB). */
    public void setStatus(boolean ready, String msg) {
        loginBtn.setEnabled(ready);
        show(msg, msg != null && msg.startsWith("Không") ? "danger" : "muted");
    }

    public void showError(String msg) {
        show(msg, "danger");
        password.selectAll();
        password.requestFocusInWindow();
    }

    public void reset() {
        password.setText("");
        status.setVisible(false);
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }

    private void show(String msg, String styleClass) {
        status.setVisible(msg != null);
        status.setText(msg);
        Ui.style(status, styleClass);
        revalidate();
    }

    /** Mảng xanh với vệt chân mèo đi chéo từ dưới lên. */
    private static final class Brand extends JPanel {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(Ui.color("App.sidebar"));
            g.fillRect(0, 0, w, h);

            int steps = 7;
            double angle = Math.atan2(w * 0.8, h * 0.62);
            for (int i = 0; i < steps; i++) {
                double t = i / (double) (steps - 1), side = i % 2 == 0 ? -30 : 30;
                Graphics2D p = (Graphics2D) g.create();
                p.translate(w * (0.12 + 0.8 * t), h * (0.7 - 0.62 * t));
                p.rotate(angle);
                boolean last = i == steps - 1;
                Icons.PAW.paint(p, side - 26, -26, 52, Ui.color(last ? "App.brand" : "App.sidebarSelected"));
                p.dispose();
            }

            Font f = getFont();
            g.setColor(Color.WHITE);
            g.setFont(f.deriveFont(Font.BOLD, 40f));
            g.drawString("Mon Staring", 48, h - 84);
            g.setColor(Ui.color("App.sidebarText"));
            g.setFont(f.deriveFont(16f));
            g.drawString("Quản lý cửa hàng thú cưng", 50, h - 52);
            g.dispose();
        }
    }
}
