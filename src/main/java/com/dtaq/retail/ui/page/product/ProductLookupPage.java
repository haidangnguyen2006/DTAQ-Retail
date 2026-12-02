package com.dtaq.retail.ui.page.product;

import com.dtaq.retail.controller.TraCuuSanPhamController;
import com.dtaq.retail.dao.Trang;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.ui.component.Pagination;
import com.dtaq.retail.ui.component.PagedLoader;
import com.dtaq.retail.ui.format.DateFormats;
import com.dtaq.retail.ui.format.NhanHienThi;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.FormField;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.SegmentedControl;
import com.dtaq.retail.ui.component.StatefulView;
import com.dtaq.retail.ui.component.StatusPill;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import net.miginfocom.swing.MigLayout;

/**
 * Màn hình tra cứu sản phẩm và tồn kho theo UC004.
 */
public final class ProductLookupPage implements Page {

  private final TraCuuSanPhamController controller;
  private final JPanel view;

  private final FormField keywordField = FormField.search("Tìm kiếm", "Nhập serial, mã hoặc tên dòng");
  private final DtaqButton searchButton = DtaqButton.secondary("Tìm kiếm", "search");
  private final SegmentedControl criteria = new SegmentedControl(
      new String[] {"Serial", "Dòng SP", "Danh mục"}, 0);
  private final StatusPill countPill = StatusPill.neutral("0 kết quả");
  private final DefaultTableModel resultModel = DataTable.readOnlyModel(
      new String[] {"Mã dòng", "Tên dòng", "Danh mục", "Tồn kho", "Máy sẵn bán"});
  private final DataTable resultTable = new DataTable(resultModel, 36);
  private final DefaultTableModel detailModel = DataTable.readOnlyModel(
      new String[] {"Mã dòng SP", "Số serial", "Tình trạng", "Giá nhập", "Ngày nhập"});
  private final DataTable detailTable = new DataTable(detailModel, 36);
  private final StatefulView tableState;
  private final Pagination ketQuaTrangPagination = new Pagination();
  private final PagedLoader<TraCuuSanPhamController.KetQuaDong> ketQuaTrang =
      new PagedLoader<>(ketQuaTrangPagination, 20, "dòng sản phẩm", this::veKetQua);
  private final Pagination chiTietTrangPagination = new Pagination();
  private final PagedLoader<Object[]> chiTietTrang =
      new PagedLoader<>(chiTietTrangPagination, 20, "máy", this::veChiTiet);
  private final StatefulView detailState;

  /** Bộ nhớ đệm theo phiên cho các trang duyệt dòng sản phẩm (key = offset); chỉ truy vấn mỗi trang một lần. */
  private final Map<Integer, Trang<TraCuuSanPhamController.KetQuaDong>> boDemTrangDuyet =
      new ConcurrentHashMap<>();
  private boolean daKhoiTao;
  private boolean dangDuyetTatCa;
  private SwingWorker<List<TraCuuSanPhamController.KetQuaDong>, Void> timKiemDangChay;

  public ProductLookupPage(TraCuuSanPhamController controller) {
    this.controller = Objects.requireNonNull(controller, "controller");

    this.view = new JPanel(new MigLayout(
        "fill, insets " + DtaqSpacing.PAGE_PADDING + ", gapy 12",
        "[grow]",
        "[][grow][grow]"));

    PageHeader header = new PageHeader(
        "Tra cứu sản phẩm",
        null);
    view.add(header, "growx, wrap");

    resultTable.setCodeColumn(0);
    resultTable.setNumberColumn(3);
    resultTable.setNumberColumn(4);
    resultTable.setColumnWidths(140, 220, 170, 90, 110);
    resultTable.setOnRowDoubleClick(this::renderDetailForRow);
    resultTable.getTable().getSelectionModel().addListSelectionListener(event -> {
      if (!event.getValueIsAdjusting()) {
        int viewRow = resultTable.getTable().getSelectedRow();
        if (viewRow >= 0) {
          renderDetailForRow(resultTable.getTable().convertRowIndexToModel(viewRow));
        } else {
          renderAllDetailRows();
        }
      }
    });

    detailTable.setCodeColumn(0);
    detailTable.setCodeColumn(1);
    detailTable.setMoneyColumn(3);
    detailTable.setColumnWidths(150, 180, 150, 150, 160);

    tableState = new StatefulView(resultTable, "search", "Chưa có dữ liệu", "Nhập từ khóa để tra cứu sản phẩm.");
    tableState.setOnRetry(this::refreshResults);
    detailState = new StatefulView(detailTable, "package", "Chưa có máy", "Chọn một dòng sản phẩm để xem chi tiết.");
    ketQuaTrang.chayNen(this::hienDangTaiBang, this::hienLoiBang);

    Card card = Card.standard();
    card.add(buildFilterRow(), "growx, wrap");
    card.setBody(tableState);
    card.add(ketQuaTrangPagination, "growx");

    view.add(card, "grow, push, wrap");
    // Danh sách máy cũng nằm trong thẻ để hai khối cùng một nhịp với nhau.
    Card detailCard = Card.standard();
    detailCard.setBody(detailState);
    detailCard.add(chiTietTrangPagination, "growx");
    view.add(detailCard, "grow, push");

    criteria.setOnSelectionChange(index -> {
      updateKeywordPlaceholder();
      if (!keywordText().isEmpty()) {
        refreshResults();
      }
    });
    keywordField.getTextField().addActionListener(e -> refreshResults());
    Shortcuts.bindClearOnEscape(keywordField.getTextField(), this::refreshResults);
    keywordField.setShortcut("F2");
    updateKeywordPlaceholder();
    tableState.showEmpty("search", "Chưa có dữ liệu", "Nhập từ khóa để tra cứu sản phẩm.");
    detailState.showEmpty("package", "Chưa có máy", "Chọn một dòng sản phẩm để xem chi tiết.");
  }

  private void updateKeywordPlaceholder() {
    int selectedIndex = criteria.getSelectedIndex();
    if (selectedIndex == 2) {
      keywordField.getTextField().putClientProperty("JTextField.placeholderText", "Nhập mã hoặc tên danh mục");
      keywordField.getTextField().setToolTipText("Nhập mã hoặc tên danh mục sản phẩm");
    } else if (selectedIndex == 1) {
      keywordField.getTextField().putClientProperty("JTextField.placeholderText", "Nhập mã hoặc tên dòng SP");
      keywordField.getTextField().setToolTipText("Nhập mã hoặc tên dòng sản phẩm");
    } else {
      keywordField.getTextField().putClientProperty("JTextField.placeholderText", "Nhập số serial");
      keywordField.getTextField().setToolTipText("Nhập số serial máy");
    }
  }

  private JPanel buildFilterRow() {
    JPanel row = new JPanel(new MigLayout("fillx, insets 0", "[]12[grow]10[]12[]", "[bottom]"));
    row.setOpaque(false);
    searchButton.addActionListener(e -> refreshResults());
    // Căn nhóm tiêu chí, nút tìm kiếm và pill theo ô nhập (FormField chừa dòng thông báo dưới ô nhập).
    row.add(criteria, "gapbottom " + (DtaqSpacing.FIELD_MESSAGE_H + (DtaqSpacing.CONTROL_H - DtaqSpacing.BUTTON_H_SM) / 2));
    row.add(keywordField, "growx");
    row.add(searchButton, "gapbottom " + DtaqSpacing.FIELD_MESSAGE_H);
    row.add(countPill, "gapbottom " + (DtaqSpacing.FIELD_MESSAGE_H + (DtaqSpacing.CONTROL_H - DtaqSpacing.PILL_H) / 2));
    return row;
  }

  private String keywordText() {
    return keywordField.getText() == null ? "" : keywordField.getText().trim();
  }

  private void hienDangTaiBang() {
    tableState.showLoading();
    detailState.showLoading();
  }

  private void hienLoiBang(Throwable loi) {
    countPill.setText("0 kết quả");
    chiTietTrang.datDanhSach(List.of());
    tableState.showError(DataAccessException.thongBao(loi,
        "Không thể tra cứu sản phẩm. Vui lòng thử lại."));
    detailState.showEmpty("package", "Chưa có máy", "Chọn một dòng sản phẩm để xem chi tiết.");
  }

  /** Nạp từng trang dòng sản phẩm theo mã dòng tăng dần; trang đã nạp giữ lại trong phiên. */
  private void napDanhSachDuyet() {
    huyTimKiem();
    dangDuyetTatCa = true;
    ketQuaTrang.datNguon((boQua, gioiHan) ->
        boDemTrangDuyet.computeIfAbsent(boQua, k -> controller.timTrang(k, gioiHan)));
  }

  private void refreshResults() {
    String keyword = keywordText();
    if (keyword.isEmpty()) {
      if (!dangDuyetTatCa || !ketQuaTrang.daCoNguon()) {
        napDanhSachDuyet();
      }
      return;
    }
    huyTimKiem();
    dangDuyetTatCa = false;
    var chi = switch (criteria.getSelectedIndex()) {
      case 1 -> TraCuuSanPhamController.TieuChi.DONG_SAN_PHAM;
      case 2 -> TraCuuSanPhamController.TieuChi.DANH_MUC;
      default -> TraCuuSanPhamController.TieuChi.SERIAL;
    };

    hienDangTaiBang();
    timKiemDangChay = new SwingWorker<>() {
      @Override
      protected List<TraCuuSanPhamController.KetQuaDong> doInBackground() {
        return controller.timKiem(chi, keyword);
      }

      @Override
      protected void done() {
        if (timKiemDangChay != this) {
          return;
        }
        timKiemDangChay = null;
        try {
          ketQuaTrang.datDanhSach(get());
        } catch (InterruptedException ex) {
          Thread.currentThread().interrupt();
        } catch (ExecutionException ex) {
          ketQuaTrang.datDanhSach(List.of());
          hienLoiBang(ex.getCause());
        }
      }
    };
    timKiemDangChay.execute();
  }

  private void veKetQua(List<TraCuuSanPhamController.KetQuaDong> dong) {
    resultModel.setRowCount(0);
    for (var ketQua : dong) {
      resultModel.addRow(new Object[] {
          ketQua.maDongSP(),
          ketQua.tenDongSP(),
          ketQua.tenDanhMuc(),
          ketQua.soLuongTon(),
          ketQua.danhSachSanPham().stream().filter(sp -> sp.trangThai() == com.dtaq.retail.entity.TrangThaiSanPham.SAN_SANG_BAN).count()
      });
    }
    countPill.setText(ketQuaTrang.tongSo() + " kết quả");
    if (dong.isEmpty()) {
      chiTietTrang.datDanhSach(List.of());
      tableState.showEmpty("search",
          dangDuyetTatCa ? "Chưa có dòng sản phẩm" : "Không tìm thấy kết quả",
          dangDuyetTatCa ? "Chưa có dòng sản phẩm nào trong hệ thống." : "Thử từ khóa hoặc tiêu chí khác.");
      detailState.showEmpty("package", "Chưa có máy", "Chọn một dòng sản phẩm để xem chi tiết.");
      return;
    }
    tableState.showContent();
    renderAllDetailRows();
  }

  private void veChiTiet(List<Object[]> dong) {
    detailModel.setRowCount(0);
    for (Object[] row : dong) {
      detailModel.addRow(row);
    }
  }

  private void renderAllDetailRows() {
    List<Object[]> rows = new ArrayList<>();
    for (var ketQua : ketQuaTrang.dongHienTai()) {
      for (var sp : ketQua.danhSachSanPham()) {
        rows.add(new Object[] {
            ketQua.maDongSP(),
            sp.soSerial(),
            NhanHienThi.trangThaiSanPham(sp.trangThai()),
            sp.giaNhap(),
            DateFormats.formatDate(sp.ngayNhapKhoBanDau())
        });
      }
    }
    rows.sort((a, b) -> {
      int cmp = String.valueOf(a[0]).compareToIgnoreCase(String.valueOf(b[0]));
      if (cmp != 0) {
        return cmp;
      }
      return String.valueOf(a[1]).compareToIgnoreCase(String.valueOf(b[1]));
    });
    chiTietTrang.datDanhSach(rows);
    if (rows.isEmpty()) {
      detailState.showEmpty("package", "Không có máy nào", "Không có sản phẩm vật lý nào trong các dòng đã tìm thấy.");
    } else {
      detailState.showContent();
    }
  }

  private void renderDetailForRow(int rowIndex) {
    var selected = ketQuaTrang.dong(rowIndex);
    if (selected == null) {
      renderAllDetailRows();
      return;
    }
    List<Object[]> rows = new ArrayList<>();
    for (var sp : selected.danhSachSanPham()) {
      rows.add(new Object[] {
          selected.maDongSP(),
          sp.soSerial(),
          NhanHienThi.trangThaiSanPham(sp.trangThai()),
          sp.giaNhap(),
          DateFormats.formatDate(sp.ngayNhapKhoBanDau())
      });
    }
    chiTietTrang.datDanhSach(rows);
    if (selected.danhSachSanPham().isEmpty()) {
      detailState.showEmpty("package", "Không có máy nào", "Dòng sản phẩm này chưa có máy trong kho.");
    } else {
      detailState.showContent();
    }
  }

  private void huyTimKiem() {
    if (timKiemDangChay != null) {
      var timKiem = timKiemDangChay;
      timKiemDangChay = null;
      timKiem.cancel(true);
    }
  }

  /** Lần đầu mở màn hình: nạp sẵn trang 1 theo mã dòng và giữ lại các trang đã tải trong phiên. */
  @Override
  public void onShow() {
    if (!daKhoiTao) {
      daKhoiTao = true;
      napDanhSachDuyet();
    }
  }

  @Override
  public void onHide() {
    huyTimKiem();
  }

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bindSearch(inputMap, actionMap, keywordField.getTextField());
    Shortcuts.bind(inputMap, actionMap, Shortcuts.REFRESH, "refreshProductLookup", () -> {
      boDemTrangDuyet.clear();
      if (dangDuyetTatCa && ketQuaTrang.daCoNguon()) {
        ketQuaTrang.lamMoi();
      } else {
        refreshResults();
      }
    });
  }

  @Override
  public PageId id() {
    return PageId.PRODUCT_LOOKUP;
  }

  @Override
  public String title() {
    return "Tra cứu sản phẩm";
  }

  @Override
  public String section() {
    return "Bán hàng";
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
