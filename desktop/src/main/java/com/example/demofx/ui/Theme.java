package com.example.demofx.ui;

import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.shape.SVGPath;
import javafx.geometry.Pos;

import java.util.Objects;
import java.util.prefs.Preferences;

/**
 * Giao diện sáng / tối. Màu nằm hết trong styles.css, ở đây chỉ bật tắt style class "dark" trên nút gốc.
 * Lựa chọn được nhớ theo tài khoản máy tính.
 */
public final class Theme {

    private static final Preferences PREFS = Preferences.userRoot().node("com/monstaring/desktop");
    private static final String KEY = "dark";
    private static final String SUN = "M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41"
            + "M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41";
    private static final String MOON = "M21 12.79A9 9 0 1 1 11.21 3A7 7 0 0 0 21 12.79z";

    private static boolean dark = PREFS.getBoolean(KEY, false);

    private Theme() {}

    /** Đường dẫn styles.css, dùng cho cửa sổ chính và các hộp thoại. */
    public static String stylesheet() {
        return Objects.requireNonNull(Theme.class.getResource("/com/example/demofx/styles.css")).toExternalForm();
    }

    public static void apply(Parent root) {
        root.getStyleClass().remove("dark");
        if (dark) root.getStyleClass().add("dark");
    }

    /** Hộp thoại là cửa sổ riêng nên phải nạp styles.css riêng. */
    static void apply(DialogPane pane) {
        pane.getStylesheets().add(stylesheet());
        apply((Parent) pane);
    }

    static Button toggleButton() {
        SVGPath icon = new SVGPath();
        icon.getStyleClass().add("theme-icon");
        Button button = new Button();
        button.setGraphic(icon);
        button.getStyleClass().add("theme-toggle");
        button.setMinWidth(Button.USE_PREF_SIZE);
        show(button, icon);
        button.setOnAction(e -> {
            dark = !dark;
            PREFS.putBoolean(KEY, dark);
            apply(button.getScene().getRoot());
            show(button, icon);
        });
        return button;
    }

    private static void show(Button button, SVGPath icon) {
        String text = dark ? "Chuyển sang giao diện sáng" : "Chuyển sang giao diện tối";
        icon.setContent(dark ? SUN : MOON);
        button.setTooltip(new Tooltip(text));
        button.setAccessibleText(text);
    }

    /** Logo đôi mắt mèo kèm chữ, giống trên web. */
    static Label brand(String text, String styleClass) {
        HBox eyes = new HBox(3, eye(false), eye(true));
        eyes.setAlignment(Pos.CENTER);
        Label label = new Label(text, eyes);
        label.setGraphicTextGap(10);
        label.getStyleClass().add(styleClass);
        return label;
    }

    private static javafx.scene.Node eye(boolean mirrored) {
        SVGPath shape = new SVGPath(), pupil = new SVGPath();
        shape.setContent("M0 5.1C3.4 0.4 12.6 0.6 18 8.3C12.8 12.6 3.8 12.2 0 5.1Z");
        shape.getStyleClass().add("logo-eye");
        pupil.setContent("M9 1.7C10.8 4.4 10.8 9 9 11.5C7.2 9 7.2 4.4 9 1.7Z");
        pupil.getStyleClass().add("logo-pupil");
        var group = new javafx.scene.Group(shape, pupil);
        group.setScaleX(mirrored ? -1 : 1);
        return group;
    }
}
