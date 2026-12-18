package com.monstaring.ui;

import com.monstaring.Services;
import com.monstaring.config.AppConfig;
import com.monstaring.db.Database;

import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** Cửa sổ chính: kết nối DB ở nền, hiện màn đăng nhập, sau đó là Shell (sidebar + màn hình). */
public class MainFrame extends JFrame {

    private Services services;
    private final LoginPanel login = new LoginPanel(this::onLogin);

    public MainFrame(AppConfig config) {
        super("Mon Staring – Quản lý Pet Shop");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1280, 800);
        setMinimumSize(new java.awt.Dimension(1024, 680));
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                Database.close();
                System.exit(0);
            }
        });

        setContentPane(login);
        login.setStatus(false, "Đang kết nối MySQL...");
        Ui.run(this, () -> new Services(config),
                s -> {
                    services = s;
                    login.setStatus(true, null);
                },
                err -> login.setStatus(false, "Không kết nối được MySQL: " + rootMessage(err)
                        + "\nKiểm tra MySQL đang chạy và db.url / db.username / db.password "
                        + "trong application.properties (hoặc application-local.properties), rồi mở lại app."));
    }

    private void onLogin(String username, String password) {
        Ui.run(this, () -> services.auth.login(new com.monstaring.dto.LoginRequest(username, password)),
                res -> {
                    services.setUser(res);
                    showShell();
                },
                err -> login.showError(Ui.message(err)));
    }

    private void showShell() {
        setContentPane(new Shell(services, this::logout));
        revalidate();
        repaint();
    }

    private void logout() {
        services.logout();
        login.reset();
        setContentPane(login);
        revalidate();
        repaint();
    }

    private static String rootMessage(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t.getMessage();
    }
}
