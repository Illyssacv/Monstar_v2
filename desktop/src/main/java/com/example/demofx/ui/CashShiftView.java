package com.example.demofx.ui;

import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.LiveUpdates;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.monstaring.dto.OpenShiftRequest;
import com.monstaring.model.CashShift;
import com.monstaring.model.Role;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.util.List;

/** Mở ca, chốt ca và đối chiếu tiền mặt trong ngăn (Cashier+). */
public class CashShiftView extends VBox {

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final VBox current = UiHelper.card();
    private final TableView<CashShift> table = new TableView<>();
    private final Button closeForBtn = UiHelper.ghostBtn("Chốt giúp ca đang chọn");
    private CashShift shown;            // ca đang hiện, để tải lại ngầm không xóa chữ đang gõ
    private boolean loaded;

    public CashShiftView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);
        boolean manager = session.can(Role.MANAGER);

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Chưa có ca nào"));
        table.getColumns().add(UiHelper.textCol("Nhân viên", CashShift::employeeName, 150));
        table.getColumns().add(UiHelper.textCol("Mở ca", s -> FormatUtil.dateTime(s.openedAt()), 130));
        table.getColumns().add(UiHelper.textCol("Chốt ca", s -> s.closedAt() == null ? "Đang mở" : FormatUtil.dateTime(s.closedAt()), 130));
        table.getColumns().add(UiHelper.numCol("Đầu ca", s -> FormatUtil.money(s.openingCash()), 100));
        table.getColumns().add(UiHelper.numCol("Phải có", s -> FormatUtil.money(s.expectedCash()), 100));
        table.getColumns().add(UiHelper.numCol("Đếm được", s -> s.countedCash() == null ? "—" : FormatUtil.money(s.countedCash()), 100));
        table.getColumns().add(UiHelper.numCol("Chênh lệch", s -> s.difference() == null ? "—" : FormatUtil.difference(s.difference()), 120));
        table.getColumns().add(UiHelper.textCol("Ghi chú", CashShift::note, 150));
        VBox.setVgrow(table, Priority.ALWAYS);

        closeForBtn.setVisible(manager);
        closeForBtn.setDisable(true);
        table.getSelectionModel().selectedItemProperty().addListener((obs, o, s) ->
                closeForBtn.setDisable(s == null || s.closedAt() != null));
        closeForBtn.setOnAction(e -> close(table.getSelectionModel().getSelectedItem()));

        HBox historyHeader = new HBox(UiHelper.sectionTitle(manager ? "Các ca trong 30 ngày qua" : "Ca của bạn trong 30 ngày qua"),
                UiHelper.spacer(), closeForBtn);
        historyHeader.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(UiHelper.pageTitle("Ca thu ngân"), banner, current, historyHeader, table);
        load();
        session.live().refresh(this, this::load, LiveUpdates.ORDERS);
    }

    private void load() {
        FxAsync.run(() -> session.api().get("/cash-shifts/current", CashShift.class), this::showCurrent,
                err -> UiHelper.showError(banner, err));
        FxAsync.run(() -> session.api().get("/cash-shifts", new TypeReference<List<CashShift>>() {}),
                list -> { if (!list.equals(table.getItems())) table.getItems().setAll(list); },
                err -> UiHelper.showError(banner, err));
    }

    private void showCurrent(CashShift s) {
        if (loaded && java.util.Objects.equals(s, shown)) return;
        loaded = true;
        shown = s;
        if (s == null) {
            TextField cash = new TextField("0");
            Button open = UiHelper.primaryBtn("Mở ca");
            open.setOnAction(e -> open(cash.getText()));
            cash.setOnAction(e -> open(cash.getText()));
            HBox form = new HBox(8, new Label("Tiền đầu ca (₫)"), cash, open);
            form.setAlignment(Pos.CENTER_LEFT);
            Label hint = new Label("Đếm tiền lẻ đang có trong ngăn rồi mở ca. Từ lúc đó, tiền mặt bạn thu sẽ được cộng vào ca này.");
            hint.getStyleClass().add("muted");
            hint.setWrapText(true);
            current.getChildren().setAll(UiHelper.sectionTitle("Bạn chưa mở ca"), hint, form);
            return;
        }
        Button close = UiHelper.primaryBtn("Chốt ca");
        close.setOnAction(e -> close(shown));
        Label expected = new Label(FormatUtil.money(s.expectedCash()));
        expected.getStyleClass().add("total-big");
        current.getChildren().setAll(UiHelper.sectionTitle("Ca của bạn, mở lúc " + FormatUtil.dateTime(s.openedAt())),
                row("Tiền đầu ca", new Label(FormatUtil.money(s.openingCash()))),
                row("Thu tiền mặt", new Label(FormatUtil.money(s.cashIn()))),
                row("Hoàn tiền mặt", new Label((s.cashOut().signum() > 0 ? "-" : "") + FormatUtil.money(s.cashOut()))),
                row("Phải có trong ngăn", expected), close);
    }

    private static HBox row(String label, Label value) { return new HBox(new Label(label), UiHelper.spacer(), value); }

    private void open(String text) {
        BigDecimal cash = FormatUtil.parseMoney(text);
        if (cash == null) {
            UiHelper.showError(banner, "Tiền đầu ca phải là số tiền, ví dụ 500.000.");
            return;
        }
        FxAsync.run(() -> session.api().post("/cash-shifts", new OpenShiftRequest(cash), CashShift.class),
                s -> { UiHelper.showSuccess(banner, "Đã mở ca thu ngân"); load(); },
                err -> { UiHelper.showError(banner, err); load(); });
    }

    private void close(CashShift s) {
        // Tải lại trước khi đếm: có thể vừa có hóa đơn mới
        FxAsync.run(() -> session.api().get("/cash-shifts", new TypeReference<List<CashShift>>() {}),
                list -> PaymentDialogs.askClose(list.stream().filter(x -> x.id().equals(s.id())).findFirst().orElse(s)).ifPresent(request ->
                        FxAsync.run(() -> session.api().post("/cash-shifts/" + s.id() + "/close", request, CashShift.class),
                                closed -> {
                                    UiHelper.showSuccess(banner, "Đã chốt ca của " + closed.employeeName() + ": " + FormatUtil.difference(closed.difference()));
                                    load();
                                },
                                err -> { UiHelper.showError(banner, err); load(); })),
                err -> UiHelper.showError(banner, err));
    }
}
