package com.monstaring.presentation.swing;

import com.monstaring.application.AppServices;
import com.monstaring.application.dto.LoginRequest;

import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Callable;

/**
 * Cửa sổ chính: kết nối DB ở nền, hiện màn đăng nhập, sau đó là Shell (sidebar + màn hình).
 * Không biết hạ tầng: nhận {@code connect} (tạo AppServices) và {@code onClose} (giải phóng tài nguyên) từ bootstrap.
 */
public class MainFrame extends JFrame {

    private AppServices services;
    private final LoginPanel login = new LoginPanel(this::onLogin);

    public MainFrame(Callable<AppServices> connect, Runnable onClose) {
        super("Mon Staring – Quản lý Pet Shop");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        java.awt.Rectangle screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1360, screen.width), Math.min(840, screen.height));
        setMinimumSize(new java.awt.Dimension(1100, 720));
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                onClose.run();
                System.exit(0);
            }
        });

        setContentPane(login);
        login.setStatus(false, "Đang kết nối MySQL...");
        Ui.run(this, connect,
                s -> {
                    services = s;
                    login.setStatus(true, null);
                },
                err -> login.setStatus(false, "Không kết nối được MySQL: " + rootMessage(err)
                        + "\nKiểm tra MySQL đang chạy và db.url / db.username / db.password "
                        + "trong application.properties (hoặc application-local.properties), rồi mở lại app."));
    }

    private void onLogin(String username, String password) {
        Ui.run(this, () -> services.auth.login(new LoginRequest(username, password)),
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
        SwingUtilities.updateComponentTreeUI(login); // theme có thể đã đổi khi login không nằm trong cửa sổ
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
