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

/** Khung sau đăng nhập: sidebar menu theo quyền, vùng nội dung, thanh trạng thái. */
public class Shell extends JPanel {

    private final AppServices s;
    private final JPanel content = new JPanel(new BorderLayout());
    private final JLabel statusBar = new JLabel(" ");
    private final Map<String, Supplier<JComponent>> routes = new LinkedHashMap<>();
    private final Map<String, JToggleButton> buttons = new LinkedHashMap<>();
    private final ButtonGroup group = new ButtonGroup();
    private final JPanel menu = new JPanel();
    private String current;
    private final Timer clearStatus = new Timer(6000, e -> setStatus(" "));

    public Shell(AppServices s, Runnable onLogout) {
        super(new BorderLayout());
        this.s = s;

        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        menu.setOpaque(false);
        addMenu("products", "Sản phẩm", Role.ASSISTANT, () -> new ProductsView(s));
        addMenu("categories", "Danh mục", Role.MANAGER, () -> new CategoriesView(s));
        addMenu("inventory", "Kho hàng", Role.ASSISTANT, () -> new InventoryView(s));
        addMenu("pos", "Bán hàng (POS)", Role.CASHIER, () -> new PosView(s));
        addMenu("orders", "Hóa đơn", Role.CASHIER, () -> new OrdersView(s));
        addMenu("customers", "Khách hàng", Role.CASHIER, () -> new CustomersView(s));
        addMenu("attendance", "Chấm công & Lịch", Role.ASSISTANT, () -> new AttendanceView(s));
        addMenu("employees", "Nhân viên", Role.MANAGER, () -> new EmployeesView(s));
        addMenu("reports", "Báo cáo", Role.MANAGER, () -> new ReportsView(s));

        add(buildSidebar(onLogout), BorderLayout.WEST);
        add(content, BorderLayout.CENTER);

        statusBar.setBorder(BorderFactory.createEmptyBorder(6, 24, 6, 24));
        statusBar.setForeground(Ui.SUCCESS);
        add(statusBar, BorderLayout.SOUTH);
        Ui.statusSink = this::setStatus;
        clearStatus.setRepeats(false);

        Role role = s.user().role();
        navigate(role == Role.MANAGER ? "reports" : role == Role.CASHIER ? "pos" : "products");
    }

    private JPanel buildSidebar(Runnable onLogout) {
        JLabel brand = new JLabel("Mon Staring");
        brand.putClientProperty(FlatClientProperties.STYLE_CLASS, "h3");
        brand.setForeground(Color.decode(Ui.ACCENT_HEX));
        brand.setBorder(BorderFactory.createEmptyBorder(4, 12, 16, 12));

        JLabel name = new JLabel(s.user().fullName());
        name.putClientProperty(FlatClientProperties.STYLE_CLASS, "semibold");
        JLabel role = Ui.muted(AppServices.roleLabel(s.user().role()));

        JButton theme = new JButton("Giao diện sáng / tối");
        theme.addActionListener(e -> {
            Ui.toggleTheme();
            navigate(current); // dựng lại màn hình để lấy màu của theme mới
        });
        JButton logout = new JButton("Đăng xuất");
        logout.addActionListener(e -> {
            if (Ui.confirm(this, "Đăng xuất khỏi " + s.user().username() + "?")) onLogout.run();
        });
        for (JButton b : new JButton[]{theme, logout}) {
            b.setAlignmentX(LEFT_ALIGNMENT);
            b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        }

        JPanel user = new JPanel();
        user.setOpaque(false);
        user.setLayout(new BoxLayout(user, BoxLayout.Y_AXIS));
        user.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        for (JComponent c : new JComponent[]{name, role}) {
            c.setAlignmentX(LEFT_ALIGNMENT);
            user.add(c);
        }
        user.add(Box.createVerticalStrut(10));
        user.add(theme);
        user.add(Box.createVerticalStrut(6));
        user.add(logout);
        user.setAlignmentX(LEFT_ALIGNMENT);

        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, UIManager.getColor("Component.borderColor")),
                BorderFactory.createEmptyBorder(18, 10, 18, 10)));
        side.setPreferredSize(new Dimension(220, 0));
        brand.setAlignmentX(LEFT_ALIGNMENT);
        menu.setAlignmentX(LEFT_ALIGNMENT);
        side.add(brand);
        side.add(menu);
        side.add(Box.createVerticalGlue());
        side.add(user);
        return side;
    }

    private void addMenu(String key, String label, Role minRole, Supplier<JComponent> factory) {
        if (!s.can(minRole)) return;
        JToggleButton b = new JToggleButton(label);
        b.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        b.putClientProperty(FlatClientProperties.STYLE,
                "margin:8,12,8,12;arc:10;toolbar.selectedBackground:" + Ui.ACCENT_HEX);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? Color.WHITE : null)); // null = màu theo theme
        b.setFocusable(false);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        b.setAlignmentX(LEFT_ALIGNMENT);
        b.addActionListener(e -> navigate(key));
        group.add(b);
        menu.add(b);
        menu.add(Box.createVerticalStrut(4));
        routes.put(key, factory);
        buttons.put(key, b);
    }

    private void navigate(String key) {
        if (!routes.containsKey(key)) key = routes.keySet().iterator().next();
        current = key;
        buttons.get(key).setSelected(true);
        content.removeAll();
        content.add(routes.get(key).get());
        content.revalidate();
        content.repaint();
    }

    private void setStatus(String msg) {
        statusBar.setText(msg);
        clearStatus.restart();
    }
}
