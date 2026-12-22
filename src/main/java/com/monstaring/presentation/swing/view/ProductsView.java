package com.monstaring.presentation.swing.view;

import com.monstaring.application.AppServices;
import com.monstaring.application.dto.ProductRequest;
import com.monstaring.domain.exception.BusinessException;
import com.monstaring.domain.model.Category;
import com.monstaring.domain.model.Product;
import com.monstaring.domain.model.Role;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.util.List;

/** UC-02, UC-09: tra cứu sản phẩm, cảnh báo tồn thấp; Manager thêm/sửa/xóa. */
public class ProductsView extends JPanel {

    private static final int LOW_STOCK = 10;

    private final AppServices s;
    private final JTextField search = Ui.search("Tên hoặc barcode, rồi Enter", 24, this::load);
    private final JComboBox<Category> filter = Ui.combo(Category::name, "Tất cả danh mục");
    private final BeanTable<Product> table = new BeanTable<Product>("Không có sản phẩm")
            .col("Tên sản phẩm", Product::name).width(240)
            .col("Danh mục", Product::categoryName).width(130)
            .col("Barcode", Product::barcode).width(130)
            .num("Giá bán", p -> Ui.money(p.price()))
            .badge("Tồn kho", p -> p.stockQuantity() == 0 ? "Hết hàng" : p.stockQuantity() + " " + (p.unit() == null ? "" : p.unit()),
                    p -> p.stockQuantity() == 0 ? Ui.color("App.danger") : p.stockQuantity() <= LOW_STOCK ? Ui.color("App.warning") : null);
    private List<Category> categories = List.of();

    public ProductsView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        boolean manager = s.can(Role.MANAGER);

        JButton add = Ui.primary("Thêm sản phẩm");
        JButton edit = new JButton("Sửa");
        JButton del = Ui.danger("Xóa");
        add.addActionListener(e -> openForm(null));
        edit.addActionListener(e -> openForm(table.selected()));
        del.addActionListener(e -> delete(table.selected()));
        table.enableWhenSelected(edit, del);
        if (manager) table.onDoubleClick(this::openForm);

        filter.addActionListener(e -> load());

        JPanel top = Ui.stack(
                manager ? Ui.header("Sản phẩm", add) : Ui.header("Sản phẩm"),
                Ui.bar(Ui.row(search, filter), manager ? Ui.row(edit, del) : Ui.row()));
        add(Ui.page(top, table.scroll()));

        Ui.run(this, s.categories::list, cats -> {
            categories = cats;
            Ui.setItems(filter, cats, true);
            load();
        });
    }

    private void load() {
        Category cat = Ui.selected(filter);
        Ui.run(this, () -> s.products.search(Ui.str(search), cat == null ? null : cat.id()), table::setRows);
    }

    private void openForm(Product p) {
        JTextField name = Ui.field("");
        JComboBox<Category> cat = Ui.combo(Category::name, "-- Chọn danh mục --");
        Ui.setItems(cat, categories, false);
        JTextField barcode = Ui.field("");
        JTextField price = Ui.field("vd. 150000");
        JTextField stock = Ui.field("0");
        JTextField unit = Ui.field("cái");
        JTextField desc = Ui.field("");

        if (p != null) {
            name.setText(p.name());
            categories.stream().filter(c -> c.id().equals(p.categoryId())).findFirst().ifPresent(cat::setSelectedItem);
            barcode.setText(p.barcode() == null ? "" : p.barcode());
            price.setText(p.price().toPlainString());
            unit.setText(p.unit() == null ? "" : p.unit());
            desc.setText(p.description() == null ? "" : p.description());
        } else {
            unit.setText("cái");
            stock.setText("0");
        }

        JPanel form = p == null
                ? Ui.fields(2, "Tên sản phẩm *", name, "Danh mục *", cat, "Barcode", barcode,
                "Giá bán (₫) *", price, "Tồn kho ban đầu", stock, "Đơn vị", unit, "Mô tả", desc)
                : Ui.fields(2, "Tên sản phẩm *", name, "Danh mục *", cat, "Barcode", barcode,
                "Giá bán (₫) *", price, "Đơn vị", unit, "Mô tả", desc);

        Ui.save(this, p == null ? "Thêm sản phẩm" : "Sửa sản phẩm #" + p.id(), form, () -> {
            Category c = Ui.selected(cat);
            if (c == null) throw BusinessException.badRequest("Vui lòng chọn danh mục.");
            BigDecimal priceVal;
            int stockVal;
            try {
                priceVal = new BigDecimal(price.getText().trim());
                stockVal = p == null ? Integer.parseInt(stock.getText().trim()) : p.stockQuantity();
            } catch (NumberFormatException ex) {
                throw BusinessException.badRequest("Giá bán và tồn kho phải là số.");
            }
            ProductRequest req = new ProductRequest(c.id(), name.getText().trim(), Ui.str(barcode), priceVal,
                    stockVal, Ui.str(unit) == null ? "cái" : Ui.str(unit), Ui.str(desc), null,
                    p == null ? null : p.version());
            return () -> p == null ? s.products.create(req) : s.products.update(p.id(), req);
        }, saved -> {
            Ui.ok("Đã lưu sản phẩm: " + saved.name());
            load();
        });
    }

    private void delete(Product p) {
        if (!Ui.confirm(this, "Xóa sản phẩm \"" + p.name() + "\"?", "Xóa")) return;
        Ui.exec(this, () -> s.products.delete(p.id()), () -> {
            Ui.ok("Đã xóa sản phẩm: " + p.name());
            load();
        });
    }
}
