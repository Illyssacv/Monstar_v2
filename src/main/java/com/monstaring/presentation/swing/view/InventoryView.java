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
    private final JTextField qty = Ui.field("Số lượng");
    private final JTextField note = Ui.field("Ghi chú");
    private final DefaultListModel<String> lowStock = new DefaultListModel<>();
    private final BeanTable<InventoryTransaction> history = new BeanTable<InventoryTransaction>("Chưa có giao dịch kho")
            .col("Thời gian", t -> Ui.dateTime(t.createdAt()))
            .col("Sản phẩm", InventoryTransaction::productName)
            .col("Loại", t -> TYPES.getOrDefault(t.type(), t.type()))
            .num("Số lượng", t -> (t.quantity() > 0 ? "+" : "") + t.quantity())
            .col("Nhân viên", InventoryTransaction::employeeName)
            .col("Ghi chú", InventoryTransaction::note)
            .rowColor(t -> t.quantity() < 0 ? Ui.DANGER : Ui.SUCCESS);

    public InventoryView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        Ui.setItems(type, List.of("IMPORT", "EXPORT", "ADJUST"), false);

        JButton submit = Ui.primary("Lưu phiếu kho");
        submit.addActionListener(e -> submit());
        JPanel form = Ui.form("Sản phẩm", product, "Loại phiếu", type, "Số lượng", qty, "Ghi chú", note);
        JPanel formCard = Ui.card(Ui.stack(Ui.section("Phiếu kho"), form, submit));

        JList<String> lowList = new JList<>(lowStock);
        lowList.setForeground(Ui.DANGER);
        JScrollPane lowScroll = new JScrollPane(lowList);
        lowScroll.setPreferredSize(new Dimension(300, 180));
        JPanel lowCard = Ui.card(Ui.stack(Ui.section("Sắp hết hàng (≤ 10)"), lowScroll));

        JPanel top = new JPanel(new GridLayout(1, 2, 16, 0));
        top.setOpaque(false);
        top.add(formCard);
        top.add(lowCard);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(Ui.section("Lịch sử kho"), BorderLayout.NORTH);
        center.add(history.scroll());

        add(Ui.page(Ui.stack(Ui.header("Kho hàng"), top), center));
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
        Ui.run(this, () -> s.products.lowStock(10), list -> {
            lowStock.clear();
            list.forEach(p -> lowStock.addElement(p.name() + ": " + p.stockQuantity() + " " + p.unit()));
        });
        Ui.run(this, () -> s.inventory.history(null), history::setRows);
    }
}
