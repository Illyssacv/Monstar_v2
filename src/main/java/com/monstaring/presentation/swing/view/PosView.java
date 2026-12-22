package com.monstaring.presentation.swing.view;

import com.formdev.flatlaf.FlatClientProperties;
import com.monstaring.application.AppServices;
import com.monstaring.application.dto.CheckoutRequest;
import com.monstaring.domain.exception.BusinessException;
import com.monstaring.domain.model.Category;
import com.monstaring.domain.model.Customer;
import com.monstaring.domain.model.Product;
import com.monstaring.presentation.swing.Icons;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** UC-05: bán hàng tại quầy – quét barcode / chọn sản phẩm, giỏ hàng, thanh toán. */
public class PosView extends JPanel {

    private static final class Line {
        Product product;
        int qty;
        Line(Product product) { this.product = product; this.qty = 1; }
        BigDecimal subtotal() { return product.price().multiply(BigDecimal.valueOf(qty)); }
    }

    private final AppServices s;
    private final JTextField search = Ui.search("Quét barcode hoặc gõ tên rồi Enter", 30, this::searchProducts);
    private final JComboBox<Category> category = Ui.combo(Category::name, "Tất cả danh mục");
    private final JPanel grid = new JPanel(new GridLayout(0, 3, 12, 12));
    private final List<Line> cart = new ArrayList<>();
    private final JPanel cartList = new JPanel();
    private final JLabel cartTitle = Ui.section("Giỏ hàng");
    private final JButton clear = Ui.danger("Xóa giỏ");
    private final JComboBox<Customer> customer = Ui.combo(c -> c.fullName() + " – " + c.phone(), "Khách lẻ");
    private final JTextField discount = Ui.field("0");
    private final ButtonGroup payment = new ButtonGroup();
    private final JTextField note = Ui.field("Không bắt buộc");
    private final JLabel total = new JLabel();
    private final JLabel finalAmount = Ui.label("", "total");
    private final JButton checkout = Ui.primary("Thanh toán");
    private final ActionListener onCategory = e -> searchProducts();
    private boolean paying;

    public PosView(AppServices s) {
        super(new BorderLayout());
        this.s = s;

        JPanel searchBar = new JPanel(new BorderLayout(8, 0));
        searchBar.setOpaque(false);
        searchBar.add(search);
        searchBar.add(category, BorderLayout.EAST);
        JPanel left = Ui.titled(Ui.stack(Ui.header("Bán tại quầy"), searchBar), productGrid());
        JPanel right = cartPanel();
        right.setPreferredSize(new Dimension(390, 0));

        JPanel body = new JPanel(new BorderLayout(20, 0));
        body.setBorder(BorderFactory.createEmptyBorder(22, 26, 24, 26));
        body.add(left);
        body.add(right, BorderLayout.EAST);
        add(body);

        renderCart();
        refresh();
    }

    /** Tải lại dữ liệu khi mở màn hình; giỏ hàng, khách và giảm giá đang nhập được giữ nguyên. */
    public void refresh() {
        Ui.run(this, s.categories::list, list -> {
            category.removeActionListener(onCategory);
            Ui.setItems(category, list, true);
            category.addActionListener(onCategory);
        });
        Ui.run(this, () -> s.customers.search(null), list -> {
            Customer prev = Ui.selected(customer);
            Ui.setItems(customer, list, true);
            if (prev != null) list.stream().filter(c -> c.id().equals(prev.id())).findFirst().ifPresent(customer::setSelectedItem);
        });
        if (!cart.isEmpty()) {
            // Giá / tồn kho có thể vừa được sửa ở màn khác; món đã bị xóa thì bỏ khỏi giỏ
            Ui.run(this, () -> s.products.search(null, null), list -> {
                Map<Integer, Product> byId = list.stream().collect(Collectors.toMap(Product::id, p -> p));
                cart.removeIf(l -> !byId.containsKey(l.product.id()));
                cart.forEach(l -> l.product = byId.get(l.product.id()));
                renderCart();
            });
        }
        searchProducts();
        SwingUtilities.invokeLater(search::requestFocusInWindow);
    }

    private JScrollPane productGrid() {
        grid.setOpaque(false);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.add(grid, BorderLayout.NORTH);
        JScrollPane scroll = plainScroll(wrap);
        // Số cột theo bề rộng (mỗi ô ít nhất ~200px)
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                int cols = Math.max(1, scroll.getViewport().getWidth() / 200);
                if (((GridLayout) grid.getLayout()).getColumns() != cols) {
                    grid.setLayout(new GridLayout(0, cols, 12, 12));
                    grid.revalidate();
                }
            }
        });
        return scroll;
    }

    private JPanel cartPanel() {
        cartList.setLayout(new BoxLayout(cartList, BoxLayout.Y_AXIS));
        cartList.setOpaque(false);
        JPanel wrap = Ui.style(new JPanel(new BorderLayout()), "plainCard");
        wrap.add(cartList, BorderLayout.NORTH);
        clear.addActionListener(e -> { cart.clear(); renderCart(); });

        discount.setText("0");
        discount.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { updateTotals(); }
            public void removeUpdate(DocumentEvent e) { updateTotals(); }
            public void changedUpdate(DocumentEvent e) { updateTotals(); }
        });
        JPanel methods = new JPanel(new GridLayout(1, 3, 6, 0));
        methods.setOpaque(false);
        for (String m : List.of("CASH", "QR", "CARD")) {
            JToggleButton b = Ui.style(new JToggleButton("QR".equals(m) ? "QR" : Ui.payment(m), "CASH".equals(m)), "choice");
            b.setToolTipText(Ui.payment(m));
            b.setActionCommand(m);
            payment.add(b);
            methods.add(b);
        }

        total.setHorizontalAlignment(SwingConstants.RIGHT);
        finalAmount.setHorizontalAlignment(SwingConstants.RIGHT);
        checkout.setPreferredSize(new Dimension(0, 46));
        checkout.addActionListener(e -> checkout());

        JPanel pay = Ui.stack(
                Ui.form("Khách hàng", customer, "Giảm giá (₫)", discount, "Hình thức", methods, "Ghi chú", note),
                Ui.form("Tổng tiền hàng", total, "Khách trả", finalAmount),
                checkout);
        JPanel p = new JPanel(new BorderLayout(0, 12));
        p.setOpaque(false);
        p.add(Ui.bar(cartTitle, clear), BorderLayout.NORTH);
        p.add(plainScroll(wrap));
        p.add(pay, BorderLayout.SOUTH);
        return Ui.card(p);
    }

    private static JScrollPane plainScroll(JComponent view) {
        JScrollPane sp = new JScrollPane(view, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    private void searchProducts() {
        String kw = Ui.str(search);
        Category cat = Ui.selected(category);
        Ui.run(this, () -> s.products.search(kw, cat == null ? null : cat.id()), list -> {
            // Máy quét barcode: khớp đúng 1 sản phẩm theo barcode → cho luôn vào giỏ
            if (kw != null && list.size() == 1 && kw.equals(list.get(0).barcode())) {
                addToCart(list.get(0));
                search.setText("");
                return;
            }
            renderTiles(list);
        });
    }

    private void renderTiles(List<Product> products) {
        grid.removeAll();
        if (products.isEmpty()) grid.add(Ui.muted("Không tìm thấy sản phẩm nào."));
        products.forEach(p -> grid.add(tile(p)));
        grid.revalidate();
        grid.repaint();
    }

    private JButton tile(Product p) {
        boolean inStock = p.stockQuantity() > 0;
        JButton tile = Ui.style(new JButton(), "tile");
        tile.getAccessibleContext().setAccessibleName(p.name());
        tile.setLayout(new BorderLayout(12, 0));

        JLabel swatch = new JLabel(Icons.monogram(p.name(), p.categoryId() == null ? 0 : p.categoryId(), 44));
        swatch.setVerticalAlignment(SwingConstants.TOP);
        JLabel name = Ui.label("<html>" + escape(p.name()) + "</html>", "strong");
        name.setVerticalAlignment(SwingConstants.TOP);
        name.setEnabled(inStock);
        JLabel stock = Ui.label(inStock ? "Còn " + p.stockQuantity() + (p.unit() == null ? "" : " " + p.unit()) : "Hết hàng",
                inStock ? "small" : "danger");
        JPanel text = new JPanel(new BorderLayout(0, 4));
        text.setOpaque(false);
        text.add(name);
        JPanel facts = new JPanel(new GridLayout(2, 1));
        facts.setOpaque(false);
        facts.add(Ui.label(Ui.money(p.price()), "price"));
        facts.add(stock);
        text.add(facts, BorderLayout.SOUTH);

        tile.add(swatch, BorderLayout.WEST);
        tile.add(text);
        tile.setPreferredSize(new Dimension(100, 118));
        tile.setEnabled(inStock);
        tile.addActionListener(e -> addToCart(p));
        return tile;
    }

    private void addToCart(Product p) {
        cart.stream().filter(l -> l.product.id().equals(p.id())).findFirst()
                .ifPresentOrElse(l -> l.qty++, () -> cart.add(new Line(p)));
        renderCart();
        search.requestFocusInWindow(); // sẵn sàng quét món tiếp theo
    }

    private void renderCart() {
        cartList.removeAll();
        if (cart.isEmpty()) {
            JLabel empty = Ui.muted("<html>Chưa có món nào.<br>Quét barcode hoặc bấm vào sản phẩm.</html>");
            empty.setBorder(BorderFactory.createEmptyBorder(20, 0, 0, 0));
            cartList.add(empty);
        }
        cart.forEach(l -> cartList.add(cartRow(l)));
        cartList.revalidate();
        cartList.repaint();
        int count = cart.stream().mapToInt(l -> l.qty).sum();
        cartTitle.setText(count == 0 ? "Giỏ hàng" : "Giỏ hàng (" + count + ")");
        clear.setVisible(!cart.isEmpty());
        checkout.setEnabled(!cart.isEmpty() && !paying);
        updateTotals();
    }

    /** Một món: tên + nút bỏ ở trên, tăng/giảm số lượng + thành tiền ở dưới. */
    private JPanel cartRow(Line l) {
        JButton remove = Ui.iconButton(Icons.CLOSE, "Bỏ " + l.product.name());
        remove.addActionListener(e -> { cart.remove(l); renderCart(); });
        JButton minus = Ui.iconButton(Icons.MINUS, "Giảm số lượng");
        minus.setEnabled(l.qty > 1);
        minus.addActionListener(e -> { l.qty--; renderCart(); });
        JButton plus = Ui.iconButton(Icons.PLUS, "Tăng số lượng");
        plus.setEnabled(l.qty < l.product.stockQuantity());
        plus.addActionListener(e -> { l.qty++; renderCart(); });
        JLabel qty = Ui.label(String.valueOf(l.qty), "strong");
        qty.setHorizontalAlignment(SwingConstants.CENTER);
        qty.setPreferredSize(new Dimension(32, 24));

        JLabel name = Ui.label(l.product.name(), "strong");
        name.setToolTipText(l.product.name());
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        top.add(name);
        top.add(remove, BorderLayout.EAST);

        JPanel stepper = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        stepper.setOpaque(false);
        stepper.add(minus);
        stepper.add(qty);
        stepper.add(plus);
        stepper.add(Ui.label("  × " + Ui.money(l.product.price()), "small"));

        JPanel row = Ui.style(new JPanel(new BorderLayout(0, 2)), "cartRow");
        row.add(top, BorderLayout.NORTH);
        row.add(Ui.bar(stepper, Ui.label(Ui.money(l.subtotal()), "strong")));
        return row;
    }

    private BigDecimal discountValue() {
        return discount.getText().isBlank() ? BigDecimal.ZERO : Ui.parseMoney(discount.getText());
    }

    private void updateTotals() {
        BigDecimal sum = cart.stream().map(Line::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal off = BigDecimal.ZERO;
        String outline = null;
        try {
            off = discountValue();
        } catch (BusinessException e) {
            outline = FlatClientProperties.OUTLINE_ERROR; // viền đỏ khi đang gõ dở / sai
        }
        discount.putClientProperty(FlatClientProperties.OUTLINE, outline);
        total.setText(Ui.money(sum));
        finalAmount.setText(Ui.money(sum.subtract(off).max(BigDecimal.ZERO)));
    }

    private void checkout() {
        if (cart.isEmpty()) return;
        BigDecimal off;
        try {
            off = discountValue();
        } catch (BusinessException e) {
            Ui.error(this, e);
            return;
        }
        Customer c = Ui.selected(customer);
        CheckoutRequest req = new CheckoutRequest(
                c == null ? null : c.id(),
                cart.stream().map(l -> new CheckoutRequest.Line(l.product.id(), l.qty)).toList(),
                off, payment.getSelection().getActionCommand(), Ui.str(note));
        paying = true;
        checkout.setEnabled(false);
        Ui.run(this, () -> s.orders.checkout(req, s.user().employeeId()),
                order -> {
                    paying = false;
                    Ui.ok("Đã thanh toán " + order.code() + ", khách trả " + Ui.money(order.finalAmount()));
                    cart.clear();
                    discount.setText("0");
                    note.setText("");
                    customer.setSelectedIndex(0);
                    renderCart();
                    searchProducts();
                    search.requestFocusInWindow();
                },
                err -> {
                    paying = false;
                    checkout.setEnabled(true);
                    Ui.error(this, err);
                });
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
