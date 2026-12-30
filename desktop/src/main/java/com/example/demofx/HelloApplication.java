package com.example.demofx;

import com.monstaring.log.Log;
import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.example.demofx.ui.ChangePasswordView;
import com.example.demofx.ui.LoginView;
import com.example.demofx.ui.MainShell;
import com.example.demofx.ui.Theme;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * Điểm khởi chạy giao diện JavaFX của ứng dụng Mon Staring – Pet Shop Management.
 * App chỉ là client: dữ liệu và nghiệp vụ nằm ở backend Spring Boot, gọi qua REST API.
 */
public class HelloApplication extends Application {

    private static final Log log = Log.of(HelloApplication.class);

    private Stage stage;
    private SessionContext session;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> log.panic("Lỗi không ai xử lý ở luồng {}", thread.getName(), e));
        String apiBaseUrl = readApiBaseUrl();
        log.info("Mở app, API server {}", apiBaseUrl);

        ApiClient apiClient = new ApiClient(apiBaseUrl);
        this.session = new SessionContext(apiClient);

        apiClient.setOnUnauthorized(() -> Platform.runLater(() -> {
            session.clear();
            showLogin();
        }));

        stage.setTitle("Mon Staring – Pet Shop Management");
        stage.setMinWidth(1024);
        stage.setMinHeight(680);

        LoginView loginView = showLogin();
        stage.show();

        FxAsync.run(apiClient::isReachable, reachable -> loginView.setServerStatus(reachable, reachable
                ? "Đã kết nối API server: " + apiBaseUrl
                : "Chưa kết nối được API server (" + apiBaseUrl + "). Hãy chạy backend trước."), null);
    }

    /** Biến môi trường API_BASE_URL, nếu không có thì đọc application.properties. */
    private static String readApiBaseUrl() {
        String env = System.getenv("API_BASE_URL");
        if (env != null && !env.isBlank()) return env.trim();
        Properties props = new Properties();
        try (InputStream in = HelloApplication.class.getResourceAsStream("/application.properties")) {
            props.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return props.getProperty("api.base-url").trim();
    }

    private LoginView showLogin() {
        LoginView login = new LoginView(session, this::afterLogin);
        setRoot(login);
        return login;
    }

    private void afterLogin() {
        if (session.user().mustChangePassword()) setRoot(new ChangePasswordView(session, this::showMain));
        else showMain();
    }

    private void showMain() {
        MainShell shell = new MainShell(session, this::showLogin);
        setRoot(shell);
    }

    private void setRoot(Parent root) {
        Theme.apply(root);
        if (stage.getScene() == null) {
            Scene scene = new Scene(root, 1240, 760);
            scene.getStylesheets().add(Theme.stylesheet());
            stage.setScene(scene);
        } else {
            stage.getScene().setRoot(root);
        }
    }

    @Override
    public void stop() {
        log.info("Đóng app");
        FxAsync.shutdown();
    }
}
