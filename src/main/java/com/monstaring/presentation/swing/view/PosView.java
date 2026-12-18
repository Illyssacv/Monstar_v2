package com.monstaring.presentation.swing.view;

import com.formdev.flatlaf.FlatClientProperties;
import com.monstaring.application.AppServices;
import com.monstaring.application.dto.CheckoutRequest;
import com.monstaring.domain.model.Customer;
import com.monstaring.domain.model.Product;
import com.monstaring.presentation.swing.BeanTable;
import com.monstaring.presentation.swing.Ui;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** UC-05: bán hàng tại quầy – quét barcode / chọn sản phẩm, giỏ hàng, thanh toán. */
public class PosView extends JPanel {

    private static final class Line {
        final Product product;
        int qty;
        Line(Product product) { this.product = product; this.qty = 1; }
        BigDecimal subtotal() { return product.price().multiply(BigDecimal.valueOf(qty)); }
    }

    private final AppServices s;
    private final JTextField search = Ui.field("Quét barcode hoặc gõ tên sản phẩm rồi Enter...");
    private final JPanel grid = new JPanel(new GridLayout(0, 4, 10, 10));
    private final List<Line> cart = new ArrayList<>();
    private final BeanTable<Line> cartTable = new BeanTable<Line>("Giỏ hàng trống")
            .col("Sản phẩm", l -> l.product.name())
            .num("SL", l -> l.qty)
            .num("Thành tiền", l -> Ui.money(l.subtotal()));
    private final JComboBox<Customer> customer = Ui.combo(c -> c.fullName() + " – " + c.phone(), "Khách lẻ");
    private final JTextField discount = Ui.field("0");
    private final JComboBox<String> payment = Ui.combo(p -> switch (p) {
        case "CASH" -> "Tiền mặt";
        case "QR" -> "Chuyển khoản QR";
        default -> "Thẻ";
    }, "");
    private final JTextField note = Ui.field("");
    private final JLabel total = new JLabel(Ui.money(BigDecimal.ZERO));
    private final JLabel finalAmount = new JLabel(Ui.money(BigDecimal.ZERO));
    private final JButton checkout = Ui.primary("Thanh toán");

    public PosView(AppServices s) {
        super(new BorderLayout());
        this.s = s;
        Ui.setItems(payment, List.of("CASH", "QR", "CARD"), false);
        finalAmount.putClientProperty(FlatClientProperties.STYLE_CLASS, "h2");
        finalAmount.setForeground(Color.decode(Ui.ACCENT_HEX));

        // ----- Trái: tìm + lưới sản phẩm -----
        JButton find = new JButton("Tìm");
        find.addActionListener(e -> searchProducts());
        search.addActionListener(e -> searchProducts());
        grid.setOpaque(false);
        JPanel gridWrap = new JPanel(new BorderLayout());
        gridWrap.setOpaque(false);
        gridWrap.add(grid, BorderLayout.NORTH);
        JScrollPane gridScroll = new JScrollPane(gridWrap, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        gridScroll.setBorder(BorderFactory.createEmptyBorder());
        gridScroll.getVerticalScrollBar().setUnitIncrement(16);
        // Số cột lưới theo bề rộng (mỗi ô ~160px)
        gridScroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                int cols = Math.max(1, gridScroll.getViewport().getWidth() / 160);
                if (((GridLayout) grid.getLayout()).getColumns() != cols) {
                    grid.setLayout(new GridLayout(0, cols, 10, 10));
                    grid.revalidate();
                }
            }
        });
        search.setColumns(30);
        JPanel left = new JPanel(new BorderLayout(0, 12));
        left.setOpaque(false);
        left.add(Ui.stack(Ui.title("Bán hàng (POS)"), Ui.row(search, find)), BorderLayout.NORTH);
        left.add(gridScroll);

        // ----- Phải: giỏ hàng -----
        JButton plus = new JButton("+");
        JButton minus = new JButton("−");
        JButton remove = new JButton("Bỏ");
        JButton clear = new JButton("Xóa giỏ");
        plus.addActionListener(e -> changeQty(1));
        minus.addActionListener(e -> changeQty(-1));
        remove.addActionListener(e -> { Line l = cartTable.selected(); if (l != null) { cart.remove(l); renderCart(); } });
        clear.addActionListener(e -> { cart.clear(); renderCart(); });
        JScrollPane cartScroll = cartTable.scroll();
        cartScroll.setPreferredSize(new Dimension(360, 220));

        discount.setText("0");
        discount.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { updateTotals(); }
            public void removeUpdate(DocumentEvent e) { updateTotals(); }
            public void changedUpdate(DocumentEvent e) { updateTotals(); }
        });
        checkout.setEnabled(false);
        checkout.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        checkout.addActionListener(e -> checkout());

        JPanel totals = Ui.form("Tổng", total, "Khách trả", finalAmount);
        JPanel cartPanel = Ui.stack(
                Ui.section("Giỏ hàng"), cartScroll, Ui.row(plus, minus, remove, clear),
                Ui.form("Khách hàng", customer, "Giảm giá (₫)", discount, "Thanh toán", payment, "Ghi chú", note),
                totals, checkout);
        JPanel right = Ui.card(cartPanel);
        right.setPreferredSize(new Dimension(420, 0));

        JPanel body = new JPanel(new BorderLayout(18, 0));
        body.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        body.add(left);
        body.add(right, BorderLayout.EAST);
        add(body);

        renderCart();
        Ui.run(this, () -> s.customers.search(null), list -> Ui.setItems(customer, list, true));
        searchProducts();
        SwingUtilities.invokeLater(search::requestFocusInWindow);
    }

    private void searchProducts() {
        String kw = Ui.str(search);
        Ui.run(this, () -> s.products.search(kw, null), list -> {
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
        if (products.isEmpty()) grid.add(Ui.muted("Không tìm thấy sản phẩm"));
        for (Product p : products) {
            JButton tile = new JButton("<html><b>" + escape(p.name()) + "</b><br><font color='" + Ui.ACCENT_HEX + "'><b>"
                    + Ui.money(p.price()) + "</b></font><br><font color='#8A8F98'>Còn " + p.stockQuantity() + " "
                    + (p.unit() == null ? "" : escape(p.unit())) + "</font></html>");
            tile.setHorizontalAlignment(SwingConstants.LEFT);
            tile.setVerticalAlignment(SwingConstants.TOP);
            tile.setPreferredSize(new Dimension(140, 86));
            tile.putClientProperty(FlatClientProperties.STYLE, "arc:14;margin:8,10,8,10");
            tile.setEnabled(p.stockQuantity() > 0);
            tile.addActionListener(e -> addToCart(p));
            grid.add(tile);
        }
        grid.revalidate();
        grid.repaint();
    }

    private void addToCart(Product p) {
        cart.stream().filter(l -> l.product.id().equals(p.id())).findFirst()
                .ifPresentOrElse(l -> l.qty++, () -> cart.add(new Line(p)));
        renderCart();
    }

    private void changeQty(int delta) {
        Line l = cartTable.selected();
        if (l == null) return;
        int row = cartTable.getSelectedRow();
        l.qty = Math.max(1, l.qty + delta);
        renderCart();
        cartTable.setRowSelectionInterval(row, row);
    }

    private void renderCart() {
        cartTable.setRows(new ArrayList<>(cart));
        checkout.setEnabled(!cart.isEmpty());
        updateTotals();
    }

    private BigDecimal discountValue() {
        try {
            BigDecimal d = new BigDecimal(discount.getText().trim());
            return d.signum() < 0 ? BigDecimal.ZERO : d;
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private void updateTotals() {
        BigDecimal sum = cart.stream().map(Line::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        total.setText(Ui.money(sum));
        finalAmount.setText(Ui.money(sum.subtract(discountValue()).max(BigDecimal.ZERO)));
    }

    private void checkout() {
        if (cart.isEmpty()) return;
        Customer c = Ui.selected(customer);
        CheckoutRequest req = new CheckoutRequest(
                c == null ? null : c.id(),
                cart.stream().map(l -> new CheckoutRequest.Line(l.product.id(), l.qty)).toList(),
                discountValue(), Ui.selected(payment), Ui.str(note));
        checkout.setEnabled(false);
        Ui.run(this, () -> s.orders.checkout(req, s.user().employeeId()),
                order -> {
                    JOptionPane.showMessageDialog(this,
                            "Đã thanh toán hóa đơn " + order.code() + "\nKhách trả: " + Ui.money(order.finalAmount()),
                            "Thanh toán thành công", JOptionPane.INFORMATION_MESSAGE);
                    Ui.ok("Đã thanh toán " + order.code() + " – " + Ui.money(order.finalAmount()));
                    cart.clear();
                    discount.setText("0");
                    note.setText("");
                    customer.setSelectedIndex(0);
                    renderCart();
                    searchProducts();
                },
                err -> {
                    checkout.setEnabled(true);
                    Ui.error(this, err);
                });
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
