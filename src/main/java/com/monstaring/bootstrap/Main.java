package com.monstaring.bootstrap;

import com.monstaring.infrastructure.config.AppConfig;
import com.monstaring.presentation.swing.MainFrame;
import com.monstaring.presentation.swing.Ui;

import javax.swing.SwingUtilities;
import java.util.concurrent.atomic.AtomicReference;

/** Điểm khởi động: cài FlatLaf, mở cửa sổ; kết nối DB + ráp dependency chạy ở nền trong MainFrame. */
public final class Main {

    private Main() {}

    public static void main(String[] args) {
        AppConfig config = new AppConfig();

        Ui.applyTheme("dark".equalsIgnoreCase(config.getOrDefault("ui.theme", "light")));

        AtomicReference<Container> container = new AtomicReference<>();
        SwingUtilities.invokeLater(() -> new MainFrame(
                () -> {
                    container.set(new Container(config));
                    return container.get().services();
                },
                () -> {
                    if (container.get() != null) container.get().close();
                }).setVisible(true));
    }
}
