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
    private final JTextField query = Ui.search("Mã HĐ, tên, SĐT", 13, this::load);
    private final BeanTable<Order> table = new BeanTable<Order>("Không có hóa đơn")
            .col("Mã HĐ", Order::code).width(150)
            .col("Thời gian", o -> Ui.dateTime(o.createdAt())).width(130)
            .col("Khách", o -> o.customerName() == null ? "Khách lẻ" : o.customerName()).width(110)
            .num("Thành tiền", o -> Ui.money(o.finalAmount()))
            .badge("Trạng thái", o -> STATUS.getOrDefault(o.status(), o.status()), OrdersView::statusColor).width(130);
    private final JPanel detail = new JPanel(new BorderLayout());

    public OrdersView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        Ui.setItems(status, List.of("PAID", "PENDING", "CANCELLED"), true);

        JButton filter = Ui.primary("Lọc");
        filter.addActionListener(e -> load());
        table.onSelect(o -> Ui.run(this, () -> s.orders.get(o.id()), this::renderDetail));

        detail.setOpaque(false);
        showEmptyDetail();
        JPanel detailCard = Ui.card(detail);
        detailCard.setPreferredSize(new Dimension(340, 0));

        JPanel center = new JPanel(new BorderLayout(20, 0));
        center.setOpaque(false);
        center.add(table.scroll());
        center.add(detailCard, BorderLayout.EAST);

        JPanel top = Ui.stack(Ui.header("Hóa đơn"),
                Ui.row(from, Ui.muted("đến"), to, status, query, filter));
        add(Ui.page(top, center));
        load();
    }

    private static Color statusColor(Order o) {
        return Ui.color(switch (o.status()) {
            case "PAID" -> "App.success";
            case "CANCELLED" -> "App.danger";
            default -> "App.warning";
        });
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
                .col("Sản phẩm", OrderItem::productName).width(170)
                .num("SL", i -> "×" + i.quantity()).width(50)
                .num("Thành tiền", i -> Ui.money(i.subtotal()));
        items.setRows(o.items());

        JLabel fin = Ui.label(Ui.money(o.finalAmount()), "total");

        JButton cancel = Ui.danger("Hủy hóa đơn");
        cancel.addActionListener(e -> cancel(o));
        JButton delete = Ui.danger("Xóa");
        delete.addActionListener(e -> delete(o));
        JPanel actions = Ui.row();
        if ("PAID".equals(o.status())) actions.add(cancel);
        if (s.can(Role.MANAGER)) actions.add(delete);

        JPanel head = Ui.stack(Ui.section(o.code()),
                Ui.form("Trạng thái", new JLabel(STATUS.getOrDefault(o.status(), o.status())),
                        "Thời gian", new JLabel(Ui.dateTime(o.createdAt())),
                        "Khách", new JLabel(o.customerName() == null ? "Khách lẻ" : o.customerName()),
                        "Thu ngân", new JLabel(o.employeeName()),
                        "Hình thức", new JLabel(Ui.payment(o.paymentMethod()))));
        JPanel foot = Ui.stack(
                Ui.form("Tổng tiền hàng", new JLabel(Ui.money(o.totalAmount())), "Giảm giá", new JLabel((o.discount().signum() == 0 ? "" : "−") + Ui.money(o.discount())), "Khách trả", fin),
                actions);

        detail.removeAll();
        ((BorderLayout) detail.getLayout()).setVgap(12);
        detail.add(head, BorderLayout.NORTH);
        detail.add(items.scroll());
        detail.add(foot, BorderLayout.SOUTH);
        detail.revalidate();
        detail.repaint();
    }

    private void cancel(Order o) {
        if (!Ui.confirm(this, "Hủy hóa đơn " + o.code() + "? Hàng sẽ được hoàn lại kho.", "Hủy hóa đơn")) return;
        Ui.run(this, () -> s.orders.changeStatus(o.id(), "CANCELLED", s.user().employeeId()), updated -> {
            Ui.ok("Đã hủy hóa đơn " + updated.code() + " và hoàn kho.");
            load();
        });
    }

    private void delete(Order o) {
        if (!Ui.confirm(this, "Xóa hóa đơn " + o.code() + " khỏi danh sách?", "Xóa")) return;
        Ui.exec(this, () -> s.orders.delete(o.id()), () -> {
            Ui.ok("Đã xóa hóa đơn " + o.code());
            load();
        });
    }
}
