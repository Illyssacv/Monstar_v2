package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.domain.model.Category;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;

/** UC-03: danh mục sản phẩm (Manager). */
public class CategoriesView extends JPanel {

    private final AppServices s;
    private final BeanTable<Category> table = new BeanTable<Category>("Chưa có danh mục")
            .col("Tên danh mục", Category::name)
            .col("Mô tả", Category::description);

    public CategoriesView(AppServices s) {
        super(new BorderLayout());
        this.s = s;

        JButton add = Ui.primary("+ Thêm danh mục");
        JButton edit = new JButton("Sửa");
        JButton del = Ui.danger("Xóa");
        add.addActionListener(e -> openForm(null));
        edit.addActionListener(e -> { if (table.selected() != null) openForm(table.selected()); });
        del.addActionListener(e -> { if (table.selected() != null) delete(table.selected()); });
        table.onDoubleClick(this::openForm);

        add(Ui.page(Ui.header("Danh mục", add, edit, del), table.scroll()));
        load();
    }

    private void load() {
        Ui.run(this, s.categories::list, table::setRows);
    }

    private void openForm(Category c) {
        JTextField name = Ui.field("");
        JTextField desc = Ui.field("");
        if (c != null) {
            name.setText(c.name());
            desc.setText(c.description() == null ? "" : c.description());
        }
        if (!Ui.dialog(this, c == null ? "Thêm danh mục" : "Sửa danh mục", Ui.form("Tên danh mục *", name, "Mô tả", desc))) return;
        Category payload = new Category(c == null ? null : c.id(), name.getText().trim(), Ui.str(desc));
        Ui.run(this, () -> c == null ? s.categories.create(payload) : s.categories.update(c.id(), payload), saved -> {
            Ui.ok("Đã lưu danh mục: " + saved.name());
            load();
        });
    }

    private void delete(Category c) {
        if (!Ui.confirm(this, "Xóa danh mục \"" + c.name() + "\"?")) return;
        Ui.exec(this, () -> s.categories.delete(c.id()), () -> {
            Ui.ok("Đã xóa danh mục: " + c.name());
            load();
        });
    }
}
