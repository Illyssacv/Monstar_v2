package com.monstaring.presentation.swing;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** JTable hiển thị List&lt;T&gt;: khai báo cột bằng hàm lấy giá trị, lấy dòng đang chọn dạng T. */
public class BeanTable<T> extends JTable {

    private record Col<T>(String title, Function<T, ?> getter, boolean right) {}

    private final List<Col<T>> cols = new ArrayList<>();
    private List<T> rows = List.of();
    private Function<T, Color> rowColor;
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
        return add(new Col<>(title, getter, false));
    }

    /** Cột số / tiền: căn phải. */
    public BeanTable<T> num(String title, Function<T, ?> getter) {
        return add(new Col<>(title, getter, true));
    }

    private BeanTable<T> add(Col<T> col) {
        cols.add(col);
        model.fireTableStructureChanged();
        DefaultTableCellRenderer right = new DefaultTableCellRenderer();
        right.setHorizontalAlignment(SwingConstants.RIGHT);
        for (int i = 0; i < cols.size(); i++) {
            if (cols.get(i).right()) getColumnModel().getColumn(i).setCellRenderer(right);
        }
        return this;
    }

    /** Màu chữ theo dòng (vd. tồn kho thấp màu đỏ). null = màu mặc định. */
    public BeanTable<T> rowColor(Function<T, Color> fn) {
        this.rowColor = fn;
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
        if (!isRowSelected(row)) {
            Color color = rowColor == null ? null : rowColor.apply(rows.get(convertRowIndexToModel(row)));
            c.setForeground(color != null ? color : getForeground());
        }
        return c;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (rows.isEmpty() && emptyText != null) {
            g.setColor(Ui.MUTED);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(emptyText, (getWidth() - fm.stringWidth(emptyText)) / 2, 40);
        }
    }
}
