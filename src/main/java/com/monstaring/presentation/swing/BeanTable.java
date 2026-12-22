package com.monstaring.presentation.swing;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** JTable hiển thị List&lt;T&gt;: khai báo cột bằng hàm lấy giá trị, lấy dòng đang chọn dạng T. */
public class BeanTable<T> extends JTable {

    private record Col<T>(String title, Function<T, ?> getter, boolean right, Function<T, Color> badge, int width) {}

    private final List<Col<T>> cols = new ArrayList<>();
    private List<T> rows = List.of();
    private final String emptyText;

    private final AbstractTableModel model = new AbstractTableModel() {
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return cols.size(); }
        @Override public String getColumnName(int c) { return cols.get(c).title(); }
        @Override public Object getValueAt(int r, int c) {
            Object v = cols.get(c).getter().apply(rows.get(r));
            return v == null ? "" : v;
        }
    };

    public BeanTable(String emptyText) {
        this.emptyText = emptyText;
        setModel(model);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setFillsViewportHeight(true);
        getTableHeader().setReorderingAllowed(false);
    }

    public BeanTable<T> col(String title, Function<T, ?> getter) {
        return add(new Col<>(title, getter, false, null, 100));
    }

    /** Cột số / tiền: căn phải. */
    public BeanTable<T> num(String title, Function<T, ?> getter) {
        return add(new Col<>(title, getter, true, null, 100));
    }

    /** Cột nhãn trạng thái bo tròn. Hàm màu trả về null = chữ thường. */
    public BeanTable<T> badge(String title, Function<T, ?> getter, Function<T, Color> color) {
        return add(new Col<>(title, getter, false, color, 100));
    }

    /** Bề rộng tương đối của cột vừa khai báo (mặc định 100). */
    public BeanTable<T> width(int width) {
        Col<T> c = cols.remove(cols.size() - 1);
        return add(new Col<>(c.title(), c.getter(), c.right(), c.badge(), width));
    }

    private BeanTable<T> add(Col<T> col) {
        cols.add(col);
        model.fireTableStructureChanged();
        for (int i = 0; i < cols.size(); i++) {
            Col<T> c = cols.get(i);
            int align = c.right() ? SwingConstants.RIGHT : SwingConstants.LEFT;
            DefaultTableCellRenderer cell = c.badge() == null ? new DefaultTableCellRenderer() : new BadgeRenderer();
            cell.setHorizontalAlignment(align);
            TableColumn tc = getColumnModel().getColumn(i);
            tc.setPreferredWidth(c.width());
            tc.setCellRenderer(cell);
            // Tiêu đề căn cùng phía với dữ liệu
            tc.setHeaderRenderer((t, v, sel, focus, row, column) -> {
                Component h = t.getTableHeader().getDefaultRenderer().getTableCellRendererComponent(t, v, sel, focus, row, column);
                if (h instanceof JLabel l) l.setHorizontalAlignment(align);
                return h;
            });
        }
        return this;
    }

    private static final class BadgeRenderer extends DefaultTableCellRenderer {
        Color badge;

        @Override
        protected void paintComponent(Graphics g0) {
            if (badge == null || getText().isEmpty()) {
                super.paintComponent(g0);
                return;
            }
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            FontMetrics fm = g.getFontMetrics(getFont());
            int x = getInsets().left, h = fm.getHeight() + 6;
            g.setColor(Ui.mix(getBackground(), badge, 0.15));
            g.fillRoundRect(x, (getHeight() - h) / 2, Math.min(fm.stringWidth(getText()) + 20, getWidth() - x), h, h, h);
            g.translate(10, 0);
            setOpaque(false);
            super.paintComponent(g);
            setOpaque(true);
            g.dispose();
        }
    }

    /** Các nút chỉ bấm được khi có dòng đang chọn. */
    public BeanTable<T> enableWhenSelected(JButton... buttons) {
        Runnable sync = () -> { for (JButton b : buttons) b.setEnabled(selected() != null); };
        getSelectionModel().addListSelectionListener(e -> sync.run());
        sync.run();
        return this;
    }

    public void setRows(List<T> list) {
        this.rows = list == null ? List.of() : list;
        model.fireTableDataChanged();
    }

    public List<T> rows() { return rows; }

    public T selected() {
        int r = getSelectedRow();
        return r < 0 ? null : rows.get(convertRowIndexToModel(r));
    }

    public BeanTable<T> onSelect(Consumer<T> action) {
        getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && selected() != null) action.accept(selected());
        });
        return this;
    }

    public BeanTable<T> onDoubleClick(Consumer<T> action) {
        addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && selected() != null) action.accept(selected());
            }
        });
        return this;
    }

    public JScrollPane scroll() {
        return new JScrollPane(this);
    }

    @Override
    public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
        Component c = super.prepareRenderer(renderer, row, column);
        // Chữ bị cắt "..." thì rê chuột xem đủ
        if (c instanceof JLabel l) {
            boolean cut = c.getPreferredSize().width > getColumnModel().getColumn(column).getWidth();
            l.setToolTipText(cut ? l.getText() : null);
        }
        Function<T, Color> badge = cols.get(column).badge();
        if (badge != null) {
            Color color = badge.apply(rows.get(convertRowIndexToModel(row)));
            ((BadgeRenderer) c).badge = color;
            c.setForeground(color != null ? color : getForeground());
        }
        return c;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (rows.isEmpty() && emptyText != null) {
            g.setColor(Ui.color("App.muted"));
            ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(emptyText, (getWidth() - fm.stringWidth(emptyText)) / 2, 40);
        }
    }
}
