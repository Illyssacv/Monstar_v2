package com.monstaring.bootstrap;

import com.formdev.flatlaf.FlatLaf;
import com.monstaring.infrastructure.config.AppConfig;
import com.monstaring.presentation.swing.MainFrame;
import com.monstaring.presentation.swing.Ui;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Điểm khởi động: cài FlatLaf, mở cửa sổ; kết nối DB + ráp dependency chạy ở nền trong MainFrame. */
public final class Main {

    private Main() {}

    public static void main(String[] args) {
        AppConfig config = new AppConfig();

        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", Ui.ACCENT_HEX));
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new java.awt.Insets(2, 2, 2, 2));
        UIManager.put("Table.rowHeight", 30);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 1));
        UIManager.put("TableHeader.height", 32);
        UIManager.put("TitlePane.unifiedBackground", true);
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
