package com.example.demofx.ui;

import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.monstaring.dto.PasswordRequest;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Bắt buộc ở lần đăng nhập đầu hoặc sau khi quản lý đặt lại mật khẩu. */
public class ChangePasswordView extends StackPane {

    public ChangePasswordView(SessionContext session, Runnable onDone) {
        getStyleClass().add("login-root");
        setAlignment(Pos.CENTER);

        Label title = new Label("Đổi mật khẩu");
        title.getStyleClass().add("login-title");
        Label subtitle = new Label("Mật khẩu hiện tại chỉ là tạm thời. Bạn đặt mật khẩu riêng để bắt đầu dùng.");
        subtitle.getStyleClass().add("muted");
        subtitle.setWrapText(true);
        PasswordField current = new PasswordField(), next = new PasswordField(), repeat = new PasswordField();
        Label error = UiHelper.banner();
        Button save = UiHelper.primaryBtn("Đổi mật khẩu");
        save.setMaxWidth(Double.MAX_VALUE);
        save.setDefaultButton(true);
        save.setOnAction(e -> {
            UiHelper.hideBanner(error);
            if (!next.getText().equals(repeat.getText())) {
                UiHelper.showError(error, "Hai lần nhập mật khẩu mới không giống nhau");
                return;
            }
            save.setDisable(true);
            FxAsync.runVoid(
                    () -> session.api().postNoContent("/auth/password", new PasswordRequest(current.getText(), next.getText())),
                    onDone,
                    err -> {
                        save.setDisable(false);
                        UiHelper.showError(error, err);
                    }
            );
        });

        VBox card = new VBox(14, title, subtitle,
                UiHelper.field("Mật khẩu hiện tại", current),
                UiHelper.field("Mật khẩu mới (tối thiểu 8 ký tự)", next),
                UiHelper.field("Nhập lại mật khẩu mới", repeat),
                error, save);
        card.getStyleClass().add("login-card");
        card.setMaxWidth(400);
        card.setMaxHeight(USE_PREF_SIZE);
        getChildren().add(card);
    }
}
