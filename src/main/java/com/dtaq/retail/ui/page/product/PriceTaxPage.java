package com.dtaq.retail.ui.page.product;

import com.dtaq.retail.controller.GiaThueController;
import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.ui.format.NhanHienThi;
import com.dtaq.retail.ui.component.Pagination;
import com.dtaq.retail.ui.component.PagedLoader;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.ConfirmDialog;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.FormField;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.StatefulView;
import com.dtaq.retail.ui.component.Toast;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import java.util.List;
import java.math.BigDecimal;
import java.util.Objects;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.table.DefaultTableModel;
import net.miginfocom.swing.MigLayout;

/**
 * Màn hình cập nhật giá bán và thuế suất cho dòng sản phẩm theo UC019.
 */
public final class PriceTaxPage implements Page {

  private final GiaThueController controller;
  private final DongSanPhamDao dongSanPhamDao;
  private final JPanel view;

  private final DefaultTableModel tableModel = DataTable.readOnlyModel(
      new String[] {"Mã dòng", "Tên dòng", "Giá hiện tại", "Thuế hiện tại", "Trạng thái"});
  private final DataTable table = new DataTable(tableModel, 36);
  private final StatefulView statefulView;
  private final JComboBox<DongSanPham> productBox = new JComboBox<>();
  private final FormField productField = new FormField("Dòng sản phẩm", productBox);
  private final FormField priceField = FormField.money("Giá bán mới", "0");
  private final FormField taxField = FormField.text("Thuế suất mới %", "Ví dụ: 8 hoặc 10", null);
  private final DtaqButton saveButton = DtaqButton.primary("Lưu cập nhật", "save");
  private final FormField searchField =
      FormField.search("Tìm dòng sản phẩm", "Nhập mã hoặc tên dòng sản phẩm");
  private final DtaqButton searchButton = DtaqButton.secondary("Tìm kiếm", "search");
  private static final int KICH_THUOC_TRANG = 20;
  private final Pagination pagination = new Pagination();
  private final PagedLoader<DongSanPham> trang =
      new PagedLoader<>(pagination, KICH_THUOC_TRANG, "dòng sản phẩm", this::veBang);
  private boolean daTimKiem;

  public PriceTaxPage(GiaThueController controller, DongSanPhamDao dongSanPhamDao) {
    this.controller = Objects.requireNonNull(controller, "controller");
    this.dongSanPhamDao = Objects.requireNonNull(dongSanPhamDao, "dongSanPhamDao");
    this.view = new JPanel(new MigLayout(
        "fill, insets " + DtaqSpacing.PAGE_PADDING + ", gapy 12",
        "[grow]",
        "[][][grow]"));

    PageHeader header = new PageHeader(
        "Cập nhật giá bán và thuế suất",
        null);
    header.setTrailing(saveButton);
    view.add(header, "growx, wrap");

    // MigLayout mặc định grow = 100; dùng 200:100:100 để cột Dòng sản phẩm rộng gấp đôi (tránh grow 2 bị co về 1%).
    JPanel form = new JPanel(new MigLayout("fillx, insets 0", "[0:0,grow 200,fill]16[0:0,grow 100,fill]16[0:0,grow 100,fill]", "[]"));
    form.setOpaque(false);
    productField.setRequired(true);
    form.add(productField);
    form.add(priceField);
    form.add(taxField);

    Card formCard = Card.compact();
    formCard.setBody(form);
    view.add(formCard, "growx, wrap");

    saveButton.setShortcutKey("Ctrl+S");
    saveButton.addActionListener(e -> luu());
    table.setCodeColumn(0);
    table.setMoneyColumn(2);
    table.setColumnWidths(160, 200, 140, 120, 140);
    table.getTable().getSelectionModel().addListSelectionListener(e -> {
      if (!e.getValueIsAdjusting()) {
        int viewRow = table.getTable().getSelectedRow();
        if (viewRow >= 0) {
          chonDongTuBang(table.getTable().convertRowIndexToModel(viewRow));
        }
      }
    });
    statefulView = new StatefulView(table, "receipt-text", "Chưa có dữ liệu", "Chọn dòng sản phẩm để cập nhật giá và thuế.");

    JPanel filterRow = new JPanel(new MigLayout("fillx, insets 0", "[grow]12[]", "[bottom]"));
    filterRow.setOpaque(false);
    searchField.setShortcut("F2");
    searchField.getTextField().addActionListener(e -> timKiem());
    Shortcuts.bindClearOnEscape(searchField.getTextField(), this::timKiem);
    searchButton.addActionListener(e -> timKiem());
    filterRow.add(searchField, "growx");
    // Căn nút với ô nhập: FormField chừa 20px (khoảng cách + dòng thông báo) dưới ô nhập.
    filterRow.add(searchButton, "gapbottom " + DtaqSpacing.FIELD_MESSAGE_H);

    Card listCard = Card.standard();
    listCard.add(filterRow, "growx, wrap");
    listCard.setBody(statefulView);
    listCard.add(pagination, "growx");
    view.add(listCard, "grow, push");

    taiDanhSach();
  }

  /** Tìm theo từ khóa đang nhập (rỗng thì duyệt toàn bộ) và nạp trang đầu. */
  private void timKiem() {
    daTimKiem = true;
    String tuKhoa = searchField.getText();
    trang.datNguon((boQua, gioiHan) -> dongSanPhamDao.timTrang(tuKhoa, boQua, gioiHan));
  }

  /** Nạp lựa chọn dòng sản phẩm cho form và nạp lại trang đang xem của bảng. */
  private void taiDanhSach() {
    NhanHienThi.datNhan(productBox, DongSanPham::tenDongSP, "Chọn dòng sản phẩm");
    productBox.removeAllItems();
    for (DongSanPham dong : dongSanPhamDao.findAll()) {
      productBox.addItem(dong);
    }
    productBox.setSelectedIndex(-1);
    if (daTimKiem) {
      trang.lamMoiDongBo();
    } else {
      tableModel.setRowCount(0);
      statefulView.showEmpty("search", "Chưa tra cứu", "Nhập từ khóa rồi nhấn Tìm kiếm.");
    }
  }

  private void veBang(List<DongSanPham> dong) {
    tableModel.setRowCount(0);
    for (DongSanPham dongSanPham : dong) {
      tableModel.addRow(new Object[] {
          dongSanPham.maDongSP(),
          dongSanPham.tenDongSP(),
          dongSanPham.donGiaBanTruocThue(),
          dongSanPham.thue(),
          dongSanPham.trangThaiKinhDoanh() ? "Đang kinh doanh" : "Ngừng kinh doanh"
      });
    }
    if (dong.isEmpty()) {
      statefulView.showEmpty("search", "Không tìm thấy dòng sản phẩm", "Thử từ khóa khác.");
    } else {
      statefulView.showContent();
    }
  }

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bindSearch(inputMap, actionMap, searchField.getTextField());
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.SAVE, "savePriceTax", saveButton);
    Shortcuts.bind(inputMap, actionMap, Shortcuts.REFRESH, "refreshPriceTax", () -> {
      if (daTimKiem && trang.daCoNguon()) {
        trang.lamMoi();
      } else {
        timKiem();
      }
    });
  }

  /** Lần đầu mở trang: nạp sẵn trang đầu ở luồng nền; các lần sau giữ nguyên dữ liệu đã nạp. */
  @Override
  public void onShow() {
    trang.chayNen(statefulView::showLoading,
        loi -> statefulView.showError("Không thể tải danh sách dòng sản phẩm. Vui lòng thử lại."));
    if (!daTimKiem) {
      timKiem();
    }
  }

  private void chonDongTuBang(int modelRow) {
    DongSanPham dong = trang.dong(modelRow);
    if (dong == null) {
      return;
    }
    for (int i = 0; i < productBox.getItemCount(); i++) {
      DongSanPham item = productBox.getItemAt(i);
      if (item != null && dong.maDongSP().equals(item.maDongSP())) {
        productBox.setSelectedIndex(i);
        break;
      }
    }
    if (dong.donGiaBanTruocThue() != null) {
      priceField.setText(dong.donGiaBanTruocThue().stripTrailingZeros().toPlainString());
    }
    if (dong.thue() != null) {
      taxField.setText(dong.thue().stripTrailingZeros().toPlainString());
    }
    clearErrors();
  }

  private void luu() {
    clearErrors();

    DongSanPham dongChon = (DongSanPham) productBox.getSelectedItem();
    String maDongSP = dongChon == null ? null : dongChon.maDongSP();
    if (maDongSP == null || maDongSP.isBlank()) {
      productField.setError("Vui lòng chọn dòng sản phẩm");
      return;
    }

    if (priceField.getText() == null || priceField.getText().isBlank()) {
      priceField.setError("Vui lòng nhập giá bán mới");
      return;
    }
    if (priceField.getMoney() <= 0) {
      priceField.setError("Giá bán mới phải lớn hơn 0");
      return;
    }

    BigDecimal thueMoi;
    try {
      thueMoi = ProductLinesPage.parseThue(taxField.getText());
    } catch (IllegalArgumentException ex) {
      taxField.setError(ex.getMessage());
      return;
    }

    BigDecimal giaMoi = BigDecimal.valueOf(priceField.getMoney());
    ConfirmDialog.confirm(
        view,
        "Xác nhận cập nhật giá và thuế",
        "Cập nhật dòng " + maDongSP + " thành giá " + priceField.getText()
            + " và thuế " + thueMoi.stripTrailingZeros().toPlainString() + "%?",
        "Cập nhật",
        () -> thucHienCapNhat(maDongSP, giaMoi, thueMoi));
  }

  private void thucHienCapNhat(String maDongSP, BigDecimal giaMoi, BigDecimal thueMoi) {
    try {
      var ketQua = controller.capNhat(maDongSP, giaMoi, thueMoi);
      if (ketQua.thanhCong()) {
        Toast.success(view, ketQua.thongBao()); // bước 12; bảng tải lại hiển thị giá/thuế mới
        clearErrors();
        productBox.setSelectedIndex(-1);
        priceField.setText("");
        taxField.setText("");
        taiDanhSach();
        return;
      }
      if (ketQua.thongBao().toLowerCase().contains("giá bán")) {
        priceField.setError(ketQua.thongBao());
        return;
      }
      if (ketQua.thongBao().toLowerCase().contains("thuế")) {
        taxField.setError(ketQua.thongBao());
        return;
      }
      productField.setError(ketQua.thongBao());
    } catch (SecurityException e) {
      productField.setError(e.getMessage());
    } catch (DataAccessException e) {
      productField.setError(DataAccessException.thongBao(e, "Không thể cập nhật giá bán và thuế suất"));
    }
  }

  private void clearErrors() {
    productField.setError(null);
    priceField.setError(null);
    taxField.setError(null);
  }

  @Override
  public PageId id() {
    return PageId.PRICE_TAX;
  }

  @Override
  public String title() {
    return "Cập nhật giá bán và thuế suất";
  }

  @Override
  public String section() {
    return "Quản lý";
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public boolean scrollable() {
    return false;
  }
}
