package com.monstaring.presentation.swing;

import com.formdev.flatlaf.FlatClientProperties;
import com.monstaring.application.AppServices;
import com.monstaring.domain.model.Role;
import com.monstaring.presentation.swing.view.*;

import javax.swing.*;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Khung sau đăng nhập: sidebar menu theo quyền, vùng nội dung, thông báo nổi (toast). */
public class Shell extends JPanel {

    private final AppServices s;
    private final JPanel content = new JPanel(new BorderLayout());
    private final Map<String, Supplier<JComponent>> routes = new LinkedHashMap<>();
    private final Map<String, JToggleButton> buttons = new LinkedHashMap<>();
    private final ButtonGroup group = new ButtonGroup();
    private final JPanel menu = new JPanel();
    private PosView pos;
    private final JLabel toast = Ui.label("", "toast");
    private final Timer hideToast = new Timer(4000, e -> hideToast());

    public Shell(AppServices s, Runnable onLogout) {
        super(new BorderLayout());
        this.s = s;

        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        menu.setOpaque(false);
        addGroup("Bán hàng", Role.CASHIER);
        addMenu("pos", "Bán tại quầy", Icons.CART, Role.CASHIER, this::posView);
        addMenu("orders", "Hóa đơn", Icons.RECEIPT, Role.CASHIER, () -> new OrdersView(s));
        addMenu("customers", "Khách hàng", Icons.PERSON, Role.CASHIER, () -> new CustomersView(s));
        addGroup("Hàng hóa", Role.ASSISTANT);
        addMenu("products", "Sản phẩm", Icons.BAG, Role.ASSISTANT, () -> new ProductsView(s));
        addMenu("categories", "Danh mục", Icons.TAG, Role.MANAGER, () -> new CategoriesView(s));
        addMenu("inventory", "Kho hàng", Icons.BOX, Role.ASSISTANT, () -> new InventoryView(s));
        addGroup("Cửa hàng", Role.ASSISTANT);
        addMenu("attendance", "Chấm công & lịch", Icons.CLOCK, Role.ASSISTANT, () -> new AttendanceView(s));
        addMenu("employees", "Nhân viên", Icons.BADGE, Role.MANAGER, () -> new EmployeesView(s));
        addMenu("reports", "Báo cáo", Icons.CHART, Role.MANAGER, () -> new ReportsView(s));

        add(buildSidebar(onLogout), BorderLayout.WEST);
        add(content, BorderLayout.CENTER);

        toast.setOpaque(false);
        hideToast.setRepeats(false);
        Ui.statusSink = this::showToast;

        Role role = s.user().role();
        navigate(role == Role.MANAGER ? "reports" : role == Role.CASHIER ? "pos" : "products");
    }

    /** Dùng lại một PosView trong cả phiên đăng nhập để không mất giỏ hàng khi sang màn khác. */
    private PosView posView() {
        if (pos == null) {
            pos = new PosView(s);
        } else {
            SwingUtilities.updateComponentTreeUI(pos); // theme có thể đã đổi khi POS không hiển thị
            pos.refresh();
        }
        return pos;
    }

    private JPanel buildSidebar(Runnable onLogout) {
        JLabel brand = Ui.label("Mon Staring", "brand");
        brand.setIcon(new Icon() {
            @Override public int getIconWidth() { return 26; }
            @Override public int getIconHeight() { return 26; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Icons.PAW.paint(g, x, y, 26, Ui.color("App.brand"));
            }
        });
        brand.setIconTextGap(10);
        brand.setBorder(BorderFactory.createEmptyBorder(4, 10, 10, 0));

        JButton theme = Ui.style(Ui.iconButton(Icons.THEME, "Đổi giao diện sáng / tối"), "nav");
        theme.addActionListener(e -> Ui.toggleTheme());
        JButton logout = Ui.style(Ui.iconButton(Icons.LOGOUT, "Đăng xuất"), "nav");
        logout.addActionListener(e -> {
            if (Ui.confirm(this, "Đăng xuất khỏi tài khoản " + s.user().username() + "?", "Đăng xuất")) {
                hideToast(); // phải gỡ trước khi thay content pane, nếu không Swing gỡ nhầm component
                onLogout.run();
            }
        });

        JLabel name = Ui.label(s.user().fullName(), "navUser");
        name.setToolTipText(s.user().fullName());
        JPanel who = new JPanel(new GridLayout(2, 1));
        who.setOpaque(false);
        who.add(name);
        who.add(Ui.label(AppServices.roleLabel(s.user().role()), "navRole"));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 4));
        actions.setOpaque(false);
        actions.add(theme);
        actions.add(logout);
        JPanel user = new JPanel(new BorderLayout(4, 0));
        user.setOpaque(false);
        user.setBorder(BorderFactory.createEmptyBorder(10, 10, 0, 0));
        user.add(who);
        user.add(actions, BorderLayout.EAST);

        JPanel menuTop = new JPanel(new BorderLayout());
        menuTop.setOpaque(false);
        menuTop.add(menu, BorderLayout.NORTH);

        JPanel side = Ui.style(new JPanel(new BorderLayout()), "sidebar");
        side.setBorder(BorderFactory.createEmptyBorder(18, 12, 16, 12));
        side.setPreferredSize(new Dimension(236, 0));
        side.add(brand, BorderLayout.NORTH);
        side.add(menuTop);
        side.add(user, BorderLayout.SOUTH);
        return side;
    }

    private void addGroup(String label, Role minRole) {
        if (!s.can(minRole)) return;
        JLabel l = Ui.label(label, "navGroup");
        l.setBorder(BorderFactory.createEmptyBorder(14, 12, 6, 0));
        l.setAlignmentX(LEFT_ALIGNMENT);
        menu.add(l);
    }

    private void addMenu(String key, String label, Icons icon, Role minRole, Supplier<JComponent> factory) {
        if (!s.can(minRole)) return;
        JToggleButton b = Ui.style(new JToggleButton(label, icon), "nav");
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        b.setPreferredSize(new Dimension(200, 40));
        b.setAlignmentX(LEFT_ALIGNMENT);
        b.addActionListener(e -> navigate(key));
        group.add(b);
        menu.add(b);
        menu.add(Box.createVerticalStrut(2));
        routes.put(key, factory);
        buttons.put(key, b);
    }

    private void navigate(String key) {
        buttons.get(key).setSelected(true);
        content.removeAll();
        content.add(routes.get(key).get());
        content.revalidate();
        content.repaint();
    }

    /** Hiện thông báo ở góc dưới trái vùng nội dung (không che nút thanh toán), tự ẩn sau 4 giây. */
    private void showToast(String msg) {
        JRootPane root = getRootPane();
        if (root == null) return;
        JLayeredPane layer = root.getLayeredPane();
        toast.setText(msg);
        if (toast.getParent() != layer) layer.add(toast, JLayeredPane.POPUP_LAYER);
        toast.updateUI(); // lấy lại màu nếu theme vừa đổi
        Dimension d = toast.getPreferredSize();
        Point p = SwingUtilities.convertPoint(content, 26, content.getHeight() - d.height - 24, layer);
        toast.setBounds(p.x, p.y, d.width, d.height);
        toast.repaint();
        hideToast.restart();
    }

    private void hideToast() {
        Container layer = toast.getParent();
        if (layer == null) return;
        layer.remove(toast);
        layer.repaint(toast.getX(), toast.getY(), toast.getWidth(), toast.getHeight());
    }
}
