package com.dtaq.retail.ui.page.returns;

import com.dtaq.retail.controller.DoiTraController.GoiYMayThayThe;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.FormField;
import com.dtaq.retail.ui.component.ModalDialog;
import com.dtaq.retail.ui.format.MoneyFormat;
import java.awt.Frame;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/** Chọn serial từ danh sách máy thay thế đã được kiểm tra theo giá trị máy trả. */
final class ReplacementPickerDialog extends ModalDialog {

  private String serialDuocChon;

  ReplacementPickerDialog(
      Frame parent, List<GoiYMayThayThe> danhSach, BigDecimal giaTriMayTra) {
    super(parent, "Chọn máy thay thế",
        "Máy sẵn sàng bán có giá sau khuyến mãi và thuế tối đa "
            + MoneyFormat.formatVnd(giaTriMayTra) + ".", 780);

    FormField timKiem = FormField.text("Tìm máy", "Nhập tên, mã dòng sản phẩm hoặc serial", "search");
    getBody().add(timKiem, "growx, wrap");

    DefaultTableModel model = DataTable.readOnlyModel(
        new String[] {"Mã dòng", "Dòng sản phẩm", "Serial", "Giá sau thuế"});
    for (GoiYMayThayThe may : danhSach) {
      model.addRow(new Object[] {
          may.maDongSP(), may.tenDongSP(), may.soSerial(), may.giaTri().longValueExact()});
    }
    DataTable dataTable = new DataTable(model, 38);
    dataTable.setCodeColumn(0);
    dataTable.setCodeColumn(2);
    dataTable.setMoneyColumn(3);
    dataTable.setColumnWidths(120, 280, 130, 135);
    getBody().add(dataTable, "growx, h 250!");

    JTable table = dataTable.getTable();
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
    sorter.setComparator(3, Comparator.<Long>naturalOrder());
    table.setRowSorter(sorter);

    DtaqButton huyButton = DtaqButton.secondary("Hủy");
    huyButton.addActionListener(e -> requestClose());
    DtaqButton chonButton = DtaqButton.primary("Chọn máy");
    chonButton.setEnabled(false);
    table.getSelectionModel().addListSelectionListener(
        e -> chonButton.setEnabled(table.getSelectedRow() >= 0));
    chonButton.addActionListener(e -> {
      int row = table.getSelectedRow();
      if (row >= 0) {
        chon(danhSach.get(table.convertRowIndexToModel(row)));
      }
    });
    dataTable.setOnRowDoubleClick(row -> chon(danhSach.get(row)));
    setActions(huyButton, chonButton);
    setPrimaryAction(chonButton);

    timKiem.getTextField().getDocument().addDocumentListener(new DocumentListener() {
      private void loc() {
        String tuKhoa = timKiem.getText().trim();
        sorter.setRowFilter(tuKhoa.isEmpty()
            ? null : RowFilter.regexFilter("(?iu)" + Pattern.quote(tuKhoa), 0, 1, 2));
        timKiem.setHint(table.getRowCount() == 0 ? "Không có máy khớp từ khóa." : null);
      }

      @Override
      public void insertUpdate(DocumentEvent e) {
        loc();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        loc();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        loc();
      }
    });
  }

  String serialDuocChon() {
    return serialDuocChon;
  }

  private void chon(GoiYMayThayThe may) {
    serialDuocChon = may.soSerial();
    dispose();
  }
}
