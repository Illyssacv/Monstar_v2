package com.example.demofx;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.example.demofx.ui.LoginView;
import com.example.demofx.ui.MainShell;
import com.monstaring.BackendServer;
import com.monstaring.config.AppConfig;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.net.BindException;
import java.util.Objects;

/**
 * Điểm khởi chạy giao diện JavaFX của ứng dụng Mon Staring – Pet Shop Management.
 * <p>
 * Khi {@code api.embedded=true} trong {@code application.properties}, ứng dụng sẽ tự động
 * khởi chạy {@link BackendServer} nội bộ trên luồng nền; nếu cổng đã được sử dụng, client sẽ
 * kết nối trực tiếp tới API server đang chạy sẵn.
 */
public class HelloApplication extends Application {

    private Stage stage;
    private SessionContext session;
    private String stylesheet;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        AppConfig config = new AppConfig();
        String apiBaseUrl = config.getOrDefault("api.base-url",
                "http://localhost:" + config.getInt("server.port") + "/api");
        boolean embedded = config.getBoolean("api.embedded", true);

        ApiClient apiClient = new ApiClient(apiBaseUrl);
        this.session = new SessionContext(apiClient);
        this.stylesheet = Objects.requireNonNull(
                HelloApplication.class.getResource("styles.css")).toExternalForm();

        apiClient.setOnUnauthorized(() -> Platform.runLater(this::showLogin));

        stage.setTitle("Mon Staring – Pet Shop Management");
        stage.setMinWidth(1024);
        stage.setMinHeight(680);

        LoginView loginView = showLogin();
        stage.show();

        if (embedded) {
            loginView.setServerStatus(true, "Đang khởi động API server nội bộ (" + apiBaseUrl + ")...");
            FxAsync.run(
                    () -> {
                        try {
                            BackendServer.start(config);
                            return "API server nội bộ đã sẵn sàng: " + apiBaseUrl;
                        } catch (BindException be) {
                            return "Kết nối tới API server đang chạy sẵn: " + apiBaseUrl;
                        }
                    },
                    msg -> loginView.setServerStatus(true, msg),
                    err -> loginView.setServerStatus(false,
                            "Không khởi động được API nội bộ (" + err + "). Kiểm tra PostgreSQL & application.properties, hoặc chạy server riêng.")
            );
        } else {
            loginView.setServerStatus(true, "Chế độ kết nối API server ngoài: " + apiBaseUrl);
        }
    }

    private LoginView showLogin() {
        LoginView login = new LoginView(session, this::showMain);
        setRoot(login);
        return login;
    }

    private void showMain() {
        MainShell shell = new MainShell(session, this::showLogin);
        setRoot(shell);
    }

    private void setRoot(Parent root) {
        if (stage.getScene() == null) {
            Scene scene = new Scene(root, 1240, 760);
            scene.getStylesheets().add(stylesheet);
            stage.setScene(scene);
        } else {
            stage.getScene().setRoot(root);
        }
    }

    @Override
    public void stop() {
        FxAsync.shutdown();
        BackendServer.stop();
    }
}
