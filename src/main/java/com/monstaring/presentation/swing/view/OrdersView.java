package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.domain.model.Order;
import com.monstaring.domain.model.OrderItem;
import com.monstaring.domain.model.Role;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** UC-07: tra cứu hóa đơn, xem chi tiết, hủy (hoàn kho), xóa mềm. */
public class OrdersView extends JPanel {

    private static final Map<String, String> STATUS = Map.of(
            "PAID", "Đã thanh toán", "PENDING", "Chờ", "CANCELLED", "Đã hủy");

    private final AppServices s;
    private final JSpinner from = Ui.dateSpinner(LocalDate.now().withDayOfMonth(1));
    private final JSpinner to = Ui.dateSpinner(LocalDate.now());
    private final JComboBox<String> status = Ui.combo(STATUS::get, "Mọi trạng thái");
    private final JTextField query = Ui.field("Mã HĐ, tên / SĐT khách...");
    private final BeanTable<Order> table = new BeanTable<Order>("Không có hóa đơn")
            .col("Mã HĐ", Order::code)
            .col("Thời gian", o -> Ui.dateTime(o.createdAt()))
            .col("Khách", o -> o.customerName() == null ? "Khách lẻ" : o.customerName())
            .col("Thu ngân", Order::employeeName)
            .num("Thành tiền", o -> Ui.money(o.finalAmount()))
            .col("Trạng thái", o -> STATUS.getOrDefault(o.status(), o.status()))
            .rowColor(o -> "CANCELLED".equals(o.status()) ? Ui.DANGER : null);
    private final JPanel detail = new JPanel(new BorderLayout());

    public OrdersView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        Ui.setItems(status, List.of("PAID", "PENDING", "CANCELLED"), true);

        JButton filter = Ui.primary("Lọc");
        filter.addActionListener(e -> load());
        query.addActionListener(e -> load());
        table.onSelect(o -> Ui.run(this, () -> s.orders.get(o.id()), this::renderDetail));

        detail.setOpaque(false);
        showEmptyDetail();
        JPanel detailCard = Ui.card(detail);
        detailCard.setPreferredSize(new Dimension(400, 0));

        JPanel center = new JPanel(new BorderLayout(16, 0));
        center.setOpaque(false);
        center.add(table.scroll());
        center.add(detailCard, BorderLayout.EAST);

        JPanel top = Ui.stack(Ui.header("Hóa đơn"),
                Ui.row(new JLabel("Từ"), from, new JLabel("Đến"), to, status, query, filter));
        add(Ui.page(top, center));
        load();
    }

    private void load() {
        Ui.run(this, () -> s.orders.search(Ui.date(from), Ui.date(to), Ui.selected(status), Ui.str(query)), list -> {
            table.setRows(list);
            showEmptyDetail();
        });
    }

    private void showEmptyDetail() {
        detail.removeAll();
        detail.add(Ui.stack(Ui.section("Chi tiết hóa đơn"), Ui.muted("Chọn một hóa đơn để xem chi tiết.")), BorderLayout.NORTH);
        detail.revalidate();
        detail.repaint();
    }

    private void renderDetail(Order o) {
        BeanTable<OrderItem> items = new BeanTable<OrderItem>(null)
                .col("Sản phẩm", OrderItem::productName)
                .num("SL", i -> "x" + i.quantity())
                .num("Thành tiền", i -> Ui.money(i.subtotal()));
        items.setRows(o.items());

        JLabel fin = new JLabel(Ui.money(o.finalAmount()));
        fin.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE_CLASS, "h3");
        fin.setForeground(Color.decode(Ui.ACCENT_HEX));

        JButton cancel = Ui.danger("Hủy hóa đơn");
        cancel.addActionListener(e -> cancel(o));
        JButton delete = new JButton("Xóa (ẩn)");
        delete.addActionListener(e -> delete(o));
        JPanel actions = Ui.row();
        if ("PAID".equals(o.status())) actions.add(cancel);
        if (s.can(Role.MANAGER)) actions.add(delete);

        JPanel head = Ui.stack(Ui.section(o.code()),
                Ui.muted(Ui.dateTime(o.createdAt()) + " · " + o.paymentMethod() + " · " + STATUS.getOrDefault(o.status(), o.status())),
                Ui.muted("Khách: " + (o.customerName() == null ? "Khách lẻ" : o.customerName()) + " · Thu ngân: " + o.employeeName()));
        JPanel foot = Ui.stack(
                Ui.form("Tổng", new JLabel(Ui.money(o.totalAmount())), "Giảm giá", new JLabel("−" + Ui.money(o.discount())), "Thành tiền", fin),
                actions);

        detail.removeAll();
        detail.add(head, BorderLayout.NORTH);
        detail.add(items.scroll());
        detail.add(foot, BorderLayout.SOUTH);
        detail.revalidate();
        detail.repaint();
    }

    private void cancel(Order o) {
        if (!Ui.confirm(this, "Hủy hóa đơn " + o.code() + "? Hàng sẽ được hoàn lại kho.")) return;
        Ui.run(this, () -> s.orders.changeStatus(o.id(), "CANCELLED", s.user().employeeId()), updated -> {
            Ui.ok("Đã hủy hóa đơn " + updated.code() + " và hoàn kho.");
            load();
        });
    }

    private void delete(Order o) {
        if (!Ui.confirm(this, "Xóa (ẩn) hóa đơn " + o.code() + "?")) return;
        Ui.exec(this, () -> s.orders.delete(o.id()), () -> {
            Ui.ok("Đã xóa hóa đơn " + o.code());
            load();
        });
    }
}
