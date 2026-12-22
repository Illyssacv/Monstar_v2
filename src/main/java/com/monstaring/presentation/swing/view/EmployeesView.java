package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.application.dto.EmployeeRequest;
import com.monstaring.domain.model.Employee;
import com.monstaring.domain.model.Role;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;

/** UC-04: tài khoản nhân viên (Manager). */
public class EmployeesView extends JPanel {

    private final AppServices s;
    private final JCheckBox showAll = new JCheckBox("Hiện cả tài khoản đã khóa");
    private final BeanTable<Employee> table = new BeanTable<Employee>("Chưa có nhân viên")
            .col("Họ tên", Employee::fullName).width(150)
            .col("Tài khoản", Employee::username)
            .col("Vai trò", e -> AppServices.roleLabel(e.role()))
            .col("Số điện thoại", Employee::phone)
            .col("Email", Employee::email).width(150)
            .badge("Trạng thái", e -> "ACTIVE".equals(e.status()) ? "Đang làm" : "Đã khóa",
                    e -> Ui.color("ACTIVE".equals(e.status()) ? "App.success" : "App.muted"));

    public EmployeesView(AppServices s) {
        super(new BorderLayout());
        this.s = s;

        JButton add = Ui.primary("Thêm nhân viên");
        JButton edit = new JButton("Sửa");
        JButton lock = Ui.danger("Khóa tài khoản");
        add.addActionListener(e -> openForm(null));
        edit.addActionListener(e -> { openForm(table.selected()); });
        lock.addActionListener(e -> { deactivate(table.selected()); });
        table.enableWhenSelected(edit, lock);
        table.onDoubleClick(this::openForm);
        showAll.addActionListener(e -> load());

        add(Ui.page(Ui.stack(Ui.header("Nhân viên", add), Ui.bar(showAll, Ui.row(edit, lock))), table.scroll()));
        load();
    }

    private void load() {
        Ui.run(this, () -> s.employees.list(null, showAll.isSelected()), table::setRows);
    }

    private void openForm(Employee e) {
        JTextField fullName = Ui.field("");
        JTextField username = Ui.field("");
        JPasswordField password = new JPasswordField(22);
        JComboBox<Role> role = Ui.combo(AppServices::roleLabel, "");
        Ui.setItems(role, java.util.List.of(Role.values()), false);
        JTextField phone = Ui.field("");
        JTextField email = Ui.field("");
        JTextField card = Ui.field(e == null ? "vd. NV004" : "Để trống = giữ nguyên");
        JComboBox<String> status = Ui.combo(x -> "ACTIVE".equals(x) ? "Đang làm" : "Đã khóa", "");
        Ui.setItems(status, java.util.List.of("ACTIVE", "INACTIVE"), false);

        if (e != null) {
            fullName.setText(e.fullName());
            username.setText(e.username());
            username.setEnabled(false);
            password.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "Để trống = giữ nguyên");
            role.setSelectedItem(e.role());
            phone.setText(e.phone() == null ? "" : e.phone());
            email.setText(e.email() == null ? "" : e.email());
            status.setSelectedItem(e.status());
        } else {
            role.setSelectedItem(Role.ASSISTANT);
        }

        JPanel form = e == null
                ? Ui.fields(2, "Họ tên *", fullName, "Tên đăng nhập *", username, "Mật khẩu *", password, "Vai trò", role,
                "Số điện thoại", phone, "Email", email, "Mã thẻ chấm công", card)
                : Ui.fields(2, "Họ tên *", fullName, "Tên đăng nhập", username, "Mật khẩu mới", password, "Vai trò", role,
                "Số điện thoại", phone, "Email", email, "Mã thẻ chấm công", card, "Trạng thái", status);
        Ui.save(this, e == null ? "Thêm nhân viên" : "Sửa nhân viên #" + e.id(), form, () -> {
            String pw = new String(password.getPassword());
            EmployeeRequest req = new EmployeeRequest(fullName.getText().trim(), username.getText().trim(),
                    pw.isEmpty() ? null : pw, Ui.selected(role), Ui.str(phone), Ui.str(email), Ui.str(card),
                    e == null ? "ACTIVE" : Ui.selected(status));
            return () -> e == null ? s.employees.create(req) : s.employees.update(e.id(), req);
        }, saved -> {
            Ui.ok("Đã lưu nhân viên: " + saved.fullName());
            load();
        });
    }

    private void deactivate(Employee e) {
        if (!Ui.confirm(this, "Khóa tài khoản " + e.username() + "? Nhân viên này sẽ không đăng nhập được nữa.", "Khóa")) return;
        Ui.exec(this, () -> s.employees.deactivate(e.id(), s.user().employeeId()), () -> {
            Ui.ok("Đã khóa tài khoản " + e.username());
            load();
        });
    }
}
