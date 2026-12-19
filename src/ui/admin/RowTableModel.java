package ui.admin;

import datastructures.ArrayList;

import javax.swing.table.AbstractTableModel;

// A read-only table model over a list of rows. Subclasses say what each
// column shows.
public abstract class RowTableModel<T> extends AbstractTableModel {
    private final String[] columns;
    private ArrayList<T> rows = new ArrayList<>();

    protected RowTableModel(String... columns) {
        this.columns = columns;
    }

    protected abstract Object value(T row, int column);

    public void setRows(ArrayList<T> newRows) {
        rows = newRows.copy();
        fireTableDataChanged();
    }

    public T row(int modelIndex) {
        return modelIndex < 0 || modelIndex >= rows.size() ? null : rows.get(modelIndex);
    }

    public ArrayList<T> rows() {
        return rows.copy();
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return columns.length;
    }

    @Override
    public String getColumnName(int column) {
        return columns[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        for (T row : rows) {
            Object value = value(row, column);
            if (value != null) {
                return value.getClass();
            }
        }
        return Object.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int column) {
        return value(rows.get(rowIndex), column);
    }
}
