package com.monstaring.presentation.swing;

import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.*;
import java.awt.*;
import java.util.function.BiConsumer;

/** Màn hình đăng nhập (card giữa màn hình). */
public class LoginPanel extends JPanel {

    private final JTextField username = Ui.field("Tên đăng nhập");
    private final JPasswordField password = new JPasswordField(22);
    private final JButton loginBtn = Ui.primary("Đăng nhập");
    private final JTextArea status = new JTextArea();
    private final BiConsumer<String, String> onLogin;

    public LoginPanel(BiConsumer<String, String> onLogin) {
        super(new GridBagLayout());
        this.onLogin = onLogin;

        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mật khẩu");
        password.putClientProperty(FlatClientProperties.STYLE, "showRevealButton:true");
        username.setColumns(22);

        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setOpaque(false);
        status.setColumns(28);
        status.setVisible(false);

        JLabel brand = new JLabel("Mon Staring");
        brand.putClientProperty(FlatClientProperties.STYLE_CLASS, "h1");
        brand.setForeground(Color.decode(Ui.ACCENT_HEX));

        JPanel card = Ui.stack(
                brand,
                Ui.muted("Hệ thống quản lý Pet Shop"),
                new JLabel("Tên đăng nhập"), username,
                new JLabel("Mật khẩu"), password,
                status,
                loginBtn,
                Ui.muted("Tài khoản mẫu: manager01 / cashier01 / assistant01 – mật khẩu 123456"));
        loginBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        username.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        password.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        JPanel wrapper = Ui.card(card);
        wrapper.setPreferredSize(new Dimension(420, wrapper.getPreferredSize().height + 40));
        add(wrapper);

        loginBtn.addActionListener(e -> submit());
        username.addActionListener(e -> password.requestFocusInWindow());
        password.addActionListener(e -> submit());
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }

    private void submit() {
        String u = username.getText().trim();
        String p = new String(password.getPassword());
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
        show(msg, ready ? Ui.SUCCESS : (msg != null && msg.startsWith("Không") ? Ui.DANGER : Ui.MUTED));
    }

    public void showError(String msg) {
        show(msg, Ui.DANGER);
        password.selectAll();
        password.requestFocusInWindow();
    }

    public void reset() {
        password.setText("");
        status.setVisible(false);
        SwingUtilities.invokeLater(username::requestFocusInWindow);
    }

    private void show(String msg, Color color) {
        status.setVisible(msg != null);
        status.setText(msg);
        status.setForeground(color);
        revalidate();
    }
}
