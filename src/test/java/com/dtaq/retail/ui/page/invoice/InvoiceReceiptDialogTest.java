package com.dtaq.retail.ui.page.invoice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class InvoiceReceiptDialogTest {

  @Test
  void tenSanPhamDaiXuongDongVaChieuCaoThayDoiTheoDoRongBang() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      String tenDai = "Tivi Samsung Crystal UHD 55 inch & bộ điều khiển thông minh";
      var holder = InvoiceReceiptDialog.buildItemTable(List.of(
          new InvoiceReceiptDialog.ReceiptItem(1, "TV-01", tenDai, "Chiếc", 1, 1000, "10%", 1100),
          new InvoiceReceiptDialog.ReceiptItem(2, "TV-02", "Tivi", "Chiếc", 1, 1000, "10%", 1100)));
      JTable table = (JTable) holder.getComponent(1);
      table.setSize(510, 100);
      table.doLayout();
      int chieuCaoKhiHep = table.getRowHeight(0);
      JTextArea cell = (JTextArea) table.prepareRenderer(table.getCellRenderer(0, 2), 0, 2);

      assertEquals(tenDai, cell.getText());
      assertTrue(cell.getLineWrap());
      assertTrue(chieuCaoKhiHep > table.getRowHeight(1));

      table.setSize(1050, 100);
      table.doLayout();
      assertTrue(table.getRowHeight(0) < chieuCaoKhiHep);
    });
  }
}
