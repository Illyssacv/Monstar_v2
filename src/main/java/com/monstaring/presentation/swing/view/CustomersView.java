package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.domain.model.Customer;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;

/** UC-06: khách hàng và điểm thưởng. */
public class CustomersView extends JPanel {

    private final AppServices s;
    private final JTextField search = Ui.field("Tên hoặc số điện thoại...");
    private final BeanTable<Customer> table = new BeanTable<Customer>("Không có khách hàng")
            .col("Họ tên", Customer::fullName)
            .col("Số điện thoại", Customer::phone)
            .col("Email", Customer::email)
            .col("Địa chỉ", Customer::address)
            .num("Điểm thưởng", Customer::loyaltyPoints);

    public CustomersView(AppServices s) {
        super(new BorderLayout());
        this.s = s;

        JButton add = Ui.primary("+ Thêm khách hàng");
        JButton edit = new JButton("Sửa");
        JButton del = Ui.danger("Xóa");
        add.addActionListener(e -> openForm(null));
        edit.addActionListener(e -> { if (table.selected() != null) openForm(table.selected()); });
        del.addActionListener(e -> { if (table.selected() != null) delete(table.selected()); });
        table.onDoubleClick(this::openForm);

        JButton find = new JButton("Tìm");
        find.addActionListener(e -> load());
        search.addActionListener(e -> load());

        add(Ui.page(Ui.stack(Ui.header("Khách hàng", add, edit, del), Ui.row(search, find)), table.scroll()));
        load();
    }

    private void load() {
        Ui.run(this, () -> s.customers.search(Ui.str(search)), table::setRows);
    }

    private void openForm(Customer c) {
        JTextField name = Ui.field("");
        JTextField phone = Ui.field("");
        JTextField email = Ui.field("");
        JTextField address = Ui.field("");
        if (c != null) {
            name.setText(c.fullName());
            phone.setText(c.phone() == null ? "" : c.phone());
            email.setText(c.email() == null ? "" : c.email());
            address.setText(c.address() == null ? "" : c.address());
        }
        if (!Ui.dialog(this, c == null ? "Thêm khách hàng" : "Sửa khách hàng",
                Ui.form("Họ tên *", name, "Số điện thoại", phone, "Email", email, "Địa chỉ", address))) return;
        Customer payload = new Customer(c == null ? null : c.id(), name.getText().trim(), Ui.str(phone),
                Ui.str(email), Ui.str(address), c == null ? 0 : c.loyaltyPoints());
        Ui.run(this, () -> c == null ? s.customers.create(payload) : s.customers.update(c.id(), payload), saved -> {
            Ui.ok("Đã lưu khách hàng: " + saved.fullName());
            load();
        });
    }

    private void delete(Customer c) {
        if (!Ui.confirm(this, "Xóa khách hàng " + c.fullName() + "?")) return;
        Ui.exec(this, () -> s.customers.delete(c.id()), () -> {
            Ui.ok("Đã xóa khách hàng: " + c.fullName());
            load();
        });
    }
}
