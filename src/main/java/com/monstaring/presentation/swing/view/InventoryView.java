package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.application.dto.InventoryRequest;
import com.monstaring.domain.model.InventoryTransaction;
import com.monstaring.domain.model.Product;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

/** UC-08: phiếu nhập / xuất / kiểm kê, hàng sắp hết, lịch sử kho. */
public class InventoryView extends JPanel {

    private static final Map<String, String> TYPES = Map.of(
            "IMPORT", "Nhập kho",
            "EXPORT", "Xuất kho",
            "ADJUST", "Điều chỉnh",
            "SALE", "Bán hàng");

    private final AppServices s;
    private final JComboBox<Product> product = Ui.combo(p -> p.name() + " (tồn " + p.stockQuantity() + ")", "-- Chọn sản phẩm --");
    private final JComboBox<String> type = Ui.combo(t -> switch (t) {
        case "IMPORT" -> "Nhập kho (+)";
        case "EXPORT" -> "Xuất kho – hỏng, trả NCC (−)";
        default -> "Điều chỉnh kiểm kê (+/−)";
    }, "");
    private final JTextField qty = Ui.field("vd. 20");
    private final JTextField note = Ui.field("Không bắt buộc");
    private final BeanTable<Product> lowStock = new BeanTable<Product>("Không có sản phẩm nào sắp hết")
            .col("Sản phẩm", Product::name).width(200)
            .badge("Còn lại", p -> p.stockQuantity() + " " + p.unit(),
                    p -> Ui.color(p.stockQuantity() == 0 ? "App.danger" : "App.warning")).width(80);
    private final BeanTable<InventoryTransaction> history = new BeanTable<InventoryTransaction>("Chưa có giao dịch kho")
            .col("Thời gian", t -> Ui.dateTime(t.createdAt())).width(120)
            .col("Sản phẩm", InventoryTransaction::productName).width(190)
            .badge("Loại", t -> TYPES.getOrDefault(t.type(), t.type()),
                    t -> Ui.color(switch (t.type()) {
                        case "IMPORT" -> "App.success";
                        case "EXPORT" -> "App.danger";
                        case "ADJUST" -> "App.warning";
                        default -> "App.muted";
                    }))
            .num("Số lượng", t -> (t.quantity() > 0 ? "+" : "") + t.quantity()).width(70)
            .col("Nhân viên", InventoryTransaction::employeeName)
            .col("Ghi chú", InventoryTransaction::note).width(140);

    public InventoryView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        Ui.setItems(type, List.of("IMPORT", "EXPORT", "ADJUST"), false);

        JButton submit = Ui.primary("Lưu phiếu kho");
        submit.addActionListener(e -> submit());
        JPanel form = Ui.fields(2, "Sản phẩm", product, "Loại phiếu", type, "Số lượng", qty, "Ghi chú", note);
        JPanel formCard = Ui.card(Ui.stack(form, Ui.row(submit)));

        JScrollPane lowScroll = lowStock.scroll();
        lowScroll.setPreferredSize(new Dimension(340, 0));

        JPanel top = new JPanel(new BorderLayout(20, 0));
        top.setOpaque(false);
        top.add(Ui.titled(Ui.section("Lập phiếu kho"), formCard));
        top.add(Ui.titled(Ui.section("Sắp hết hàng (còn 10 trở xuống)"), lowScroll), BorderLayout.EAST);

        add(Ui.page(Ui.stack(Ui.header("Kho hàng"), top), Ui.titled(Ui.section("Lịch sử kho"), history.scroll())));
        load();
    }

    private void submit() {
        Product p = Ui.selected(product);
        if (p == null) {
            Ui.error(this, "Vui lòng chọn sản phẩm.");
            return;
        }
        int q;
        try {
            q = Integer.parseInt(qty.getText().trim());
        } catch (NumberFormatException ex) {
            Ui.error(this, "Số lượng phải là số nguyên.");
            return;
        }
        InventoryRequest req = new InventoryRequest(p.id(), Ui.selected(type), q, Ui.str(note));
        Ui.run(this, () -> s.inventory.adjust(req, s.user().employeeId()), updated -> {
            Ui.ok("Đã cập nhật kho: " + updated.name() + " còn " + updated.stockQuantity() + " " + updated.unit());
            qty.setText("");
            note.setText("");
            load();
        });
    }

    private void load() {
        Ui.run(this, () -> s.products.search(null, null), list -> Ui.setItems(product, list, true));
        Ui.run(this, () -> s.products.lowStock(10), lowStock::setRows);
        Ui.run(this, () -> s.inventory.history(null), history::setRows);
    }
}
