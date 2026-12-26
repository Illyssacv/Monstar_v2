package com.example.demofx.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.Optional;

/**
 * Tập hợp các factory method dựng nhanh control JavaFX đồng nhất theo {@code styles.css}
 * (nút bấm, card, tiêu đề trang, banner thông báo, hộp thoại xác nhận, cột bảng).
 */
public final class UiHelper {

    private UiHelper() {}

    public static Label pageTitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("page-title");
        return l;
    }

    public static Label sectionTitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("section-title");
        return l;
    }

    public static Button primaryBtn(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-primary");
        return b;
    }

    public static Button ghostBtn(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-ghost");
        return b;
    }

    public static Button dangerBtn(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-danger");
        return b;
    }

    public static Button smallGhostBtn(String text) {
        Button b = ghostBtn(text);
        b.getStyleClass().add("btn-small");
        return b;
    }

    public static Button smallDangerBtn(String text) {
        Button b = dangerBtn(text);
        b.getStyleClass().add("btn-small");
        return b;
    }

    public static VBox card(Node... children) {
        VBox box = new VBox(12, children);
        box.getStyleClass().add("card");
        return box;
    }

    public static VBox field(String label, Control input) {
        Label l = new Label(label);
        l.getStyleClass().add("muted");
        if (input instanceof Region r) {
            r.setMaxWidth(Double.MAX_VALUE);
        }
        VBox box = new VBox(4, l, input);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    public static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    public static HBox pageHeader(String title, Node... rightNodes) {
        HBox h = new HBox(10);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getChildren().addAll(pageTitle(title), spacer());
        h.getChildren().addAll(rightNodes);
        return h;
    }

    public static Label banner() {
        Label l = new Label();
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.setVisible(false);
        l.setManaged(false);
        return l;
    }

    public static void showError(Label banner, String message) {
        banner.getStyleClass().removeAll("banner-success", "banner-info", "banner-error");
        banner.getStyleClass().add("banner-error");
        banner.setText(message);
        banner.setVisible(true);
        banner.setManaged(true);
    }

    public static void showSuccess(Label banner, String message) {
        banner.getStyleClass().removeAll("banner-error", "banner-info", "banner-success");
        banner.getStyleClass().add("banner-success");
        banner.setText(message);
        banner.setVisible(true);
        banner.setManaged(true);
    }

    public static void showInfo(Label banner, String message) {
        banner.getStyleClass().removeAll("banner-error", "banner-success", "banner-info");
        banner.getStyleClass().add("banner-info");
        banner.setText(message);
        banner.setVisible(true);
        banner.setManaged(true);
    }

    public static void hideBanner(Label banner) {
        banner.setVisible(false);
        banner.setManaged(false);
        banner.setText("");
    }

    public static boolean confirm(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        Theme.apply(alert.getDialogPane());
        Optional<ButtonType> res = alert.showAndWait();
        return res.isPresent() && res.get() == ButtonType.OK;
    }

    /** Hỏi một dòng chữ: chọn sẵn hoặc tự gõ. Rỗng nếu người dùng đóng hộp thoại hoặc không nhập gì. */
    public static Optional<String> askText(String title, String message, String okText, String cancelText, String... suggestions) {
        ComboBox<String> input = new ComboBox<>();
        input.getItems().addAll(suggestions);
        input.setEditable(true);
        input.setMaxWidth(Double.MAX_VALUE);
        input.setPromptText("Chọn hoặc tự gõ...");

        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle(title);
        Theme.apply(dialog.getDialogPane());
        dialog.getDialogPane().getButtonTypes().addAll(ok, new ButtonType(cancelText, ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.getDialogPane().setContent(new VBox(10, new Label(message), input));
        dialog.getDialogPane().setPrefWidth(420);
        dialog.getDialogPane().lookupButton(ok).disableProperty().bind(input.getEditor().textProperty().map(String::isBlank));
        dialog.setResultConverter(b -> b == ok ? input.getEditor().getText().trim() : null);
        return dialog.showAndWait();
    }

    /** Hỏi người giao và mã vận đơn (không bắt buộc). Trả về {hãng, mã}, mã có thể null. */
    public static Optional<String[]> askShipment(String title, String... carriers) {
        ComboBox<String> carrier = new ComboBox<>();
        carrier.getItems().addAll(carriers);
        carrier.setEditable(true);
        carrier.setMaxWidth(Double.MAX_VALUE);
        carrier.getEditor().setText(carriers[0]);
        TextField code = new TextField();

        ButtonType ok = new ButtonType("Bắt đầu giao", ButtonBar.ButtonData.OK_DONE);
        Dialog<String[]> dialog = new Dialog<>();
        dialog.setTitle(title);
        Theme.apply(dialog.getDialogPane());
        dialog.getDialogPane().getButtonTypes().addAll(ok, new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.getDialogPane().setContent(new VBox(10,
                field("Người giao / hãng vận chuyển (khách xem được)", carrier),
                field("Mã vận đơn (GHTK, Shopee Express: tự cập nhật trạng thái)", code)));
        dialog.getDialogPane().setPrefWidth(420);
        dialog.getDialogPane().lookupButton(ok).disableProperty().bind(carrier.getEditor().textProperty().map(String::isBlank));
        dialog.setResultConverter(b -> b == ok
                ? new String[]{carrier.getEditor().getText().trim(), code.getText().isBlank() ? null : code.getText().trim()} : null);
        return dialog.showAndWait();
    }

    public static Label badge(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    public static <T> TableColumn<T, String> textCol(String title, javafx.util.Callback<T, String> extractor, double prefWidth) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(
                extractor.call(cd.getValue()) == null ? "" : extractor.call(cd.getValue())));
        if (prefWidth > 0) col.setPrefWidth(prefWidth);
        return col;
    }

    public static <T> TableColumn<T, String> numCol(String title, javafx.util.Callback<T, String> extractor, double prefWidth) {
        TableColumn<T, String> col = textCol(title, extractor, prefWidth);
        col.setStyle("-fx-alignment: CENTER-RIGHT;");
        return col;
    }

    public static void pad(VBox root) {
        root.setSpacing(14);
        root.setPadding(new Insets(0));
    }
}
