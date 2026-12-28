package com.example.demofx.ui;

import com.example.demofx.api.ApiClient;
import com.example.demofx.api.FormatUtil;
import com.example.demofx.api.FxAsync;
import com.example.demofx.api.SessionContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.monstaring.model.ProfitReport;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UC-01 Báo cáo doanh thu & phân tích bán hàng (Manager).
 */
public class ReportsView extends VBox {

    private record TopProductRow(String name, int quantity, BigDecimal revenue) {}

    private final SessionContext session;
    private final Label banner = UiHelper.banner();
    private final DatePicker fromPicker = new DatePicker(LocalDate.now().withDayOfMonth(1));
    private final DatePicker toPicker = new DatePicker(LocalDate.now());

    private final Label revenueVal = new Label("0 đ");
    private final Label orderCountVal = new Label("0");
    private final Label avgOrderVal = new Label("0 đ");
    private final Label profitVal = new Label("—");

    private final BarChart<String, Number> barChart;
    private final TableView<TopProductRow> topTable = new TableView<>();

    public ReportsView(SessionContext session) {
        this.session = session;
        UiHelper.pad(this);

        Button viewBtn = UiHelper.primaryBtn("Xem báo cáo");
        viewBtn.setOnAction(e -> load());
        HBox toolbar = new HBox(8, new Label("Từ:"), fromPicker, new Label("Đến:"), toPicker, viewBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        // Stat cards
        HBox stats = new HBox(14,
                statCard("Doanh thu", revenueVal),
                statCard("Số hóa đơn", orderCountVal),
                statCard("Trung bình / HĐ", avgOrderVal),
                statCard("Lãi gộp", profitVal)
        );

        // Bar chart
        CategoryAxis xAxis = new CategoryAxis();
        NumberAxis yAxis = new NumberAxis();
        barChart = new BarChart<>(xAxis, yAxis);
        barChart.setLegendVisible(false);
        barChart.setAnimated(false);
        barChart.setPrefHeight(300);

        VBox chartCard = UiHelper.card(UiHelper.sectionTitle("Doanh thu theo ngày"), barChart);
        HBox.setHgrow(chartCard, Priority.ALWAYS);

        // Top products
        topTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        topTable.setPlaceholder(new Label("Chưa có dữ liệu"));
        topTable.setPrefHeight(300);
        topTable.getColumns().add(UiHelper.textCol("Sản phẩm", TopProductRow::name, 200));
        topTable.getColumns().add(UiHelper.numCol("SL", r -> String.valueOf(r.quantity()), 60));
        topTable.getColumns().add(UiHelper.numCol("Doanh thu", r -> FormatUtil.money(r.revenue()), 110));

        VBox topCard = UiHelper.card(UiHelper.sectionTitle("Top sản phẩm bán chạy"), topTable);
        topCard.setPrefWidth(410);

        HBox split = new HBox(16, chartCard, topCard);
        VBox.setVgrow(split, Priority.ALWAYS);

        getChildren().addAll(UiHelper.pageHeader("Báo cáo doanh thu"), toolbar, banner, stats, split);
        load();
    }

    private VBox statCard(String title, Label valueLbl) {
        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("muted");
        valueLbl.getStyleClass().add("stat-value");
        VBox card = UiHelper.card(titleLbl, valueLbl);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private void load() {
        UiHelper.hideBanner(banner);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("from", FormatUtil.isoDate(fromPicker.getValue()));
        params.put("to", FormatUtil.isoDate(toPicker.getValue()));

        FxAsync.run(
                () -> session.api().get("/reports/sales" + ApiClient.qs(params), JsonNode.class),
                this::render,
                err -> UiHelper.showError(banner, err)
        );
        FxAsync.run(
                () -> session.api().get("/reports/profit" + ApiClient.qs(params), ProfitReport.class),
                report -> {
                    int unknown = report.summary().unknownQuantity();
                    profitVal.setText(FormatUtil.money(report.summary().profit()) + (unknown > 0 ? " *" : ""));
                    profitVal.setTooltip(unknown == 0 ? null : new Tooltip("Chưa tính " + unknown + " món không rõ giá nhập"));
                },
                err -> UiHelper.showError(banner, err)
        );
    }

    private void render(JsonNode data) {
        JsonNode summary = data.path("summary");
        revenueVal.setText(FormatUtil.money(summary.path("revenue").decimalValue()));
        orderCountVal.setText(String.valueOf(summary.path("orderCount").asInt()));
        avgOrderVal.setText(FormatUtil.money(summary.path("averageOrder").decimalValue()));

        barChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (JsonNode d : data.path("byDay")) {
            String dateStr = d.path("date").asText("");
            String label = dateStr.length() >= 10 ? dateStr.substring(5) : dateStr;
            series.getData().add(new XYChart.Data<>(label, d.path("revenue").decimalValue()));
        }
        barChart.getData().add(series);

        List<TopProductRow> top = new ArrayList<>();
        for (JsonNode p : data.path("topProducts")) {
            top.add(new TopProductRow(
                    p.path("name").asText(""),
                    p.path("quantity").asInt(0),
                    p.path("revenue").decimalValue()
            ));
        }
        topTable.setItems(FXCollections.observableArrayList(top));
    }
}
