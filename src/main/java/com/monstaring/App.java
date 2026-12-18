package com.monstaring;

import com.formdev.flatlaf.FlatLaf;
import com.monstaring.config.AppConfig;
import com.monstaring.ui.MainFrame;
import com.monstaring.ui.Ui;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.util.Map;

/** Điểm khởi động ứng dụng desktop Swing (FlatLaf look and feel). */
public final class App {

    private App() {}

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

        SwingUtilities.invokeLater(() -> new MainFrame(config).setVisible(true));
    }
}
