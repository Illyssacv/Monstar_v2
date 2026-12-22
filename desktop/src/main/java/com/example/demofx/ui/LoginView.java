package com.example.demofx.ui;

import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.monstaring.dto.LoginRequest;
import com.monstaring.dto.LoginResponse;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Màn hình đăng nhập của ứng dụng JavaFX.
 * Cho phép nhập tài khoản, mật khẩu, tùy chỉnh API Server URL và hiển thị trạng thái kết nối backend.
 */
public class LoginView extends StackPane {

    private final Label serverBanner = UiHelper.banner();

    /**
     * Khởi tạo màn hình đăng nhập.
     *
     * @param session        context phiên dùng để lưu token và thông tin người dùng sau khi đăng nhập
     * @param onLoginSuccess callback chuyển sang {@link MainShell} khi xác thực thành công
     */
    public LoginView(SessionContext session, Runnable onLoginSuccess) {
        getStyleClass().add("login-root");
        setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(400);
        card.setMaxHeight(USE_PREF_SIZE);

        Label title = new Label("🐾 Mon Staring");
        title.getStyleClass().add("login-title");
        Label subtitle = new Label("Hệ thống quản lý Pet Shop");
        subtitle.getStyleClass().add("muted");

        TextField usernameField = new TextField();
        usernameField.setPromptText("Nhập tên đăng nhập");
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Nhập mật khẩu");

        TextField apiUrlField = new TextField(session.api().getBaseUrl());
        apiUrlField.setPromptText("http://localhost:8080/api");

        Label errorBanner = UiHelper.banner();

        Button loginBtn = UiHelper.primaryBtn("Đăng nhập");
        loginBtn.setMaxWidth(Double.MAX_VALUE);

        Runnable doLogin = () -> {
            UiHelper.hideBanner(errorBanner);
            String u = usernameField.getText() == null ? "" : usernameField.getText().trim();
            String p = passwordField.getText() == null ? "" : passwordField.getText();
            String url = apiUrlField.getText() == null ? "" : apiUrlField.getText().trim();
            if (!url.isEmpty()) session.api().setBaseUrl(url);

            if (u.isEmpty() || p.isEmpty()) {
                UiHelper.showError(errorBanner, "Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.");
                return;
            }
            loginBtn.setDisable(true);
            loginBtn.setText("Đang đăng nhập...");

            FxAsync.run(
                    () -> session.api().post("/auth/login", new LoginRequest(u, p), LoginResponse.class),
                    res -> {
                        loginBtn.setDisable(false);
                        loginBtn.setText("Đăng nhập");
                        session.setSession(res);
                        onLoginSuccess.run();
                    },
                    err -> {
                        loginBtn.setDisable(false);
                        loginBtn.setText("Đăng nhập");
                        UiHelper.showError(errorBanner, err);
                    }
            );
        };

        loginBtn.setOnAction(e -> doLogin.run());
        usernameField.setOnAction(e -> passwordField.requestFocus());
        passwordField.setOnAction(e -> doLogin.run());

        Label hint = new Label("Tài khoản mẫu: manager01 / cashier01 / assistant01 – mật khẩu: 123456");
        hint.getStyleClass().addAll("muted", "small");
        hint.setWrapText(true);

        card.getChildren().addAll(
                title,
                subtitle,
                serverBanner,
                UiHelper.field("Tên đăng nhập", usernameField),
                UiHelper.field("Mật khẩu", passwordField),
                UiHelper.field("API Server URL", apiUrlField),
                errorBanner,
                loginBtn,
                hint
        );

        getChildren().add(card);
        javafx.application.Platform.runLater(usernameField::requestFocus);
    }

    /**
     * Cập nhật banner trạng thái kết nối tới API server trên màn hình đăng nhập.
     *
     * @param ok   {@code true} hiển thị banner thông tin, {@code false} hiển thị banner lỗi
     * @param text nội dung thông báo trạng thái
     */
    public void setServerStatus(boolean ok, String text) {
        if (ok) {
            UiHelper.showInfo(serverBanner, text);
        } else {
            UiHelper.showError(serverBanner, text);
        }
    }
}
