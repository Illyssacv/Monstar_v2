package com.monstaring.service;

import com.monstaring.model.ProfitReport;
import com.monstaring.model.ProfitReport.Totals;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Ghi báo cáo doanh thu và lãi gộp thành file .xlsx: Tổng quan, Theo ngày, Theo sản phẩm. */
final class ReportExcel {

    private static final String[] COLUMNS = {"Số lượng", "Tiền hàng", "Giá vốn", "Lãi gộp", "Món không rõ giá nhập"};

    private ReportExcel() {}

    static byte[] write(Map<String, Object> sales, ProfitReport profit) {
        var out = new ByteArrayOutputStream();
        try (var book = new Workbook(out, "Mon Staring", null)) {
            Worksheet overview = book.newWorksheet("Tổng quan");
            overview.width(0, 34);
            overview.width(1, 18);
            overview.value(0, 0, "Từ ngày");
            date(overview, 0, 1, profit.from());
            overview.value(1, 0, "Đến ngày");
            date(overview, 1, 1, profit.to());
            Map<?, ?> summary = (Map<?, ?>) sales.get("summary");
            Totals t = profit.summary();
            BigDecimal serviceRevenue = ((List<?>) sales.get("services")).stream().map(x -> (BigDecimal) ((Map<?, ?>) x).get("revenue")).reduce(BigDecimal.ZERO, BigDecimal::add);
            Object[][] rows = {
                    {"Doanh thu (gồm phí giao)", summary.get("revenue")}, {"Số hóa đơn", summary.get("orderCount")},
                    {"Tiền dịch vụ thú cưng", serviceRevenue}, {"Tiền hàng", t.revenue()}, {"Giá vốn", t.cost()}, {"Lãi gộp", t.profit()}, {"Món không rõ giá nhập", t.unknownQuantity()}};
            for (int i = 0; i < rows.length; i++) {
                overview.value(i + 3, 0, (String) rows[i][0]);
                number(overview, i + 3, 1, (Number) rows[i][1]);
            }

            Worksheet days = table(book, "Theo ngày", "Ngày", 14);
            List<ProfitReport.Day> byDay = profit.byDay();
            for (int i = 0; i < byDay.size(); i++) {
                date(days, i + 1, 0, byDay.get(i).date());
                totals(days, i + 1, byDay.get(i).totals());
            }
            Worksheet products = table(book, "Theo sản phẩm", "Sản phẩm", 40);
            List<ProfitReport.Item> items = profit.byProduct();
            for (int i = 0; i < items.size(); i++) {
                products.value(i + 1, 0, items.get(i).name());
                totals(products, i + 1, items.get(i).totals());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Không ghi được file Excel", e);
        }
        return out.toByteArray();
    }

    private static Worksheet table(Workbook book, String name, String firstColumn, int width) {
        Worksheet s = book.newWorksheet(name);
        s.value(0, 0, firstColumn);
        s.width(0, width);
        for (int i = 0; i < COLUMNS.length; i++) {
            s.value(0, i + 1, COLUMNS[i]);
            s.width(i + 1, i == 4 ? 24 : 16);
        }
        s.range(0, 0, 0, COLUMNS.length).style().bold().set();
        s.freezePane(0, 1);
        return s;
    }

    private static void totals(Worksheet s, int row, Totals t) {
        Number[] values = {t.quantity(), t.revenue(), t.cost(), t.profit(), t.unknownQuantity()};
        for (int i = 0; i < values.length; i++) number(s, row, i + 1, values[i]);
    }

    private static void number(Worksheet s, int row, int col, Number n) {
        s.value(row, col, n instanceof BigDecimal d ? d.longValue() : n);
        s.style(row, col).format("#,##0").set();
    }

    private static void date(Worksheet s, int row, int col, LocalDate d) {
        s.value(row, col, d);
        s.style(row, col).format("dd/mm/yyyy").set();
    }
}
