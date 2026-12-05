package com.dtaq.retail.ui.page.product;

import com.dtaq.retail.controller.DongSanPhamController;
import com.dtaq.retail.dao.DanhMucSanPhamDao;
import com.dtaq.retail.entity.DanhMucSanPham;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.util.TienUtil;
import com.dtaq.retail.ui.component.Pagination;
import com.dtaq.retail.ui.component.PagedLoader;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.ConfirmDialog;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.ExcelFileChoosers;
import com.dtaq.retail.ui.component.FormField;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.StatefulView;
import com.dtaq.retail.ui.component.Toast;
import com.dtaq.retail.ui.component.table.RowAction;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import java.awt.Component;
import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import javax.swing.ActionMap;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.InputMap;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import net.miginfocom.swing.MigLayout;

/**
 * Màn hình quản lý dòng sản phẩm theo UC009.
 */
public final class ProductLinesPage implements Page {

  private final DongSanPhamController controller;
  private final DanhMucSanPhamDao danhMucSanPhamDao;
  private final JPanel view;
  
  private final FormField tenField = FormField.text("Tên dòng SP", "Nhập tên dòng sản phẩm", "shopping-cart");
  private final JComboBox<DanhMucSanPham> categoryBox = new JComboBox<>();
  private final FormField categoryField = new FormField("Danh mục", categoryBox);
  private final FormField unitField = FormField.text("Đơn vị tính", "Ví dụ: Chiếc / Cái", "package");
  private final FormField priceField = FormField.money("Giá bán trước thuế", "0");
  private final FormField taxField = FormField.text("Thuế suất %", "Ví dụ: 8 hoặc 10", null);
  private final DtaqButton importButton = DtaqButton.secondary("Nhập Excel", "upload");
  private final DtaqButton saveButton = DtaqButton.primary("Lưu", "save");
  private final DtaqButton ngungButton = DtaqButton.secondary("Ngừng kinh doanh", "circle-x");
  private final DtaqButton kinhDoanhLaiButton = DtaqButton.secondary("Kinh doanh lại", "circle-check");
  private DongSanPham dongDangSua;

  private final DefaultTableModel tableModel = DataTable.readOnlyModel(
      new String[] {"Mã dòng", "Tên dòng", "Danh mục", "ĐVT", "Giá", "Thuế", "Kinh doanh", "Thao tác"}, 7);
  private final DataTable table = new DataTable(tableModel, 36);
  private final StatefulView statefulView;
  private final List<DongSanPham> danhSachDong = new ArrayList<>();
  private final FormField searchField =
      FormField.search("Tìm dòng sản phẩm", "Nhập mã, tên dòng hoặc tên danh mục");
  private final DtaqButton searchButton = DtaqButton.secondary("Tìm kiếm", "search");
  private static final int KICH_THUOC_TRANG = 20;
  private final Pagination pagination = new Pagination();
  private final PagedLoader<DongSanPham> trang =
      new PagedLoader<>(pagination, KICH_THUOC_TRANG, "dòng sản phẩm", this::veBang);
  private boolean daTimKiem;
  private int lanTaiDanhMuc;
  private DongSanPham dongDangChon;

  public ProductLinesPage(DongSanPhamController controller, DanhMucSanPhamDao danhMucSanPhamDao) {
    this.controller = Objects.requireNonNull(controller, "controller");
    this.danhMucSanPhamDao = danhMucSanPhamDao;
    this.view = new JPanel(new MigLayout(
        "fill, insets " + DtaqSpacing.PAGE_PADDING + ", gapy 12",
        "[grow]",
        "[][][grow]"));

    PageHeader header = new PageHeader(
        "Quản lý dòng sản phẩm",
        null);
    importButton.setVisible(laQuanLy());
    importButton.addActionListener(e -> importExcel());
    header.setTrailing(importButton, ngungButton, kinhDoanhLaiButton, saveButton);
    view.add(header, "growx, wrap");

    categoryField.setRequired(true);
    categoryBox.setRenderer(new DefaultListCellRenderer() {
      @Override
      public Component getListCellRendererComponent(
          JList<?> list,
          Object value,
          int index,
          boolean isSelected,
          boolean cellHasFocus) {
        super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
        if (value instanceof DanhMucSanPham danhMuc) {
          setText(danhMuc.tenDanhMuc());
        } else {
          setText("");
        }
        return this;
      }
    });

    // Lưới 3 cột bằng nhau; FormField đã chừa dòng thông báo nên khoảng cách hàng chỉ cần nhỏ.
    JPanel form = new JPanel(new MigLayout("fillx, insets 0, gapy 8", "[0:0,grow,fill]16[0:0,grow,fill]16[0:0,grow,fill]", "[]"));
    form.setOpaque(false);
    form.add(tenField);
    form.add(categoryField);
    form.add(unitField, "wrap");
    form.add(priceField);
    form.add(taxField);

    Card formCard = Card.compact();
    formCard.setBody(form);
    view.add(formCard, "growx, wrap");

    saveButton.setShortcutKey("Ctrl+S");
    saveButton.addActionListener(e -> luu());
    ngungButton.setEnabled(false);
    kinhDoanhLaiButton.setEnabled(false);
    ngungButton.addActionListener(e -> xacNhanNgungKinhDoanh());
    kinhDoanhLaiButton.addActionListener(e -> xacNhanKinhDoanhLai());
    table.setOnRowDoubleClick(this::chonDong);
    table.getTable().getSelectionModel().addListSelectionListener(event -> {
      if (!event.getValueIsAdjusting()) {
        capNhatLuaChon();
      }
    });
    table.setActionColumn(7, row -> {
      if (dongDangSua != null && row >= 0 && row < danhSachDong.size()
          && danhSachDong.get(row).maDongSP().equals(dongDangSua.maDongSP())) {
        return List.of(
            RowAction.secondary("Sửa", this::chonSua),
            RowAction.danger("Hủy", this::huyChinhSua));
      }
      return List.of(RowAction.secondary("Sửa", this::chonSua));
    });
    table.setCodeColumn(0);
    table.setMoneyColumn(4);
    table.setColumnWidths(140, 220, 170, 90, 120, 90, 120, 150);
    statefulView = new StatefulView(table, "shopping-cart", "Chưa có dòng sản phẩm", "Thêm dòng sản phẩm mới để bắt đầu.");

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

  /** Tìm theo từ khóa đang nhập; dùng chung cho nút Tìm kiếm và kiểm thử. */
  void timKiem() {
    String tuKhoa = searchField.getText();
    if (tuKhoa.isBlank()) {
      searchField.setError("Vui lòng nhập từ khóa.");
      return;
    }
    searchField.setError(null);
    daTimKiem = true;
    trang.datNguon((boQua, gioiHan) -> controller.timTrang(tuKhoa, boQua, gioiHan));
  }

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bindSearch(inputMap, actionMap, searchField.getTextField());
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.SAVE, "saveProductLine", saveButton);
    Shortcuts.bind(inputMap, actionMap, Shortcuts.REFRESH, "refreshProductLines", () -> {
      taiDanhMuc();
      if (daTimKiem && trang.daCoNguon()) {
        trang.lamMoi();
      }
    });
  }

  /** Làm mới danh mục mỗi lần mở trang và giữ trang kết quả tìm kiếm đang xem. */
  @Override
  public void onShow() {
    taiDanhMuc();
    trang.chayNen(statefulView::showLoading,
        loi -> statefulView.showError("Không thể tải danh sách dòng sản phẩm. Vui lòng thử lại."));
  }

  @Override
  public void onHide() {
    lanTaiDanhMuc++;
  }

  public ProductLinesPage(DongSanPhamController controller) {
    this(controller, null);
  }

  static String formatDanhMucDisplay(DanhMucSanPham danhMuc) {
    if (danhMuc == null) {
      return "";
    }
    String ten = danhMuc.tenDanhMuc() == null ? "" : danhMuc.tenDanhMuc().trim();
    String moTa = danhMuc.moTa() == null ? "" : danhMuc.moTa().trim();
    StringBuilder text = new StringBuilder();
    if (danhMuc.maDanhMuc() != null && !danhMuc.maDanhMuc().isBlank()) {
      text.append(danhMuc.maDanhMuc().trim());
    }
    if (!ten.isEmpty()) {
      if (!text.isEmpty()) {
        text.append(" | ");
      }
      text.append(ten);
    }
    if (!moTa.isEmpty()) {
      if (!text.isEmpty()) {
        text.append(" | ");
      }
      text.append(moTa);
    }
    return text.toString();
  }

  private void taiDanhMuc() {
    if (danhMucSanPhamDao == null) {
      return;
    }
    int lan = ++lanTaiDanhMuc;
    new SwingWorker<List<DanhMucSanPham>, Void>() {
      @Override
      protected List<DanhMucSanPham> doInBackground() {
        return danhMucSanPhamDao.findAll();
      }

      @Override
      protected void done() {
        if (lan != lanTaiDanhMuc) {
          return;
        }
        try {
          capNhatDanhMuc(get());
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
          Toast.error(view, "Không thể tải danh mục. Nhấn F5 để thử lại.");
        }
      }
    }.execute();
  }

  private void capNhatDanhMuc(List<DanhMucSanPham> danhSach) {
    DanhMucSanPham dangChon = (DanhMucSanPham) categoryBox.getSelectedItem();
    if (dangChon == null && dongDangSua != null) {
      // Người dùng có thể mở một dòng để sửa khi danh mục vẫn đang được tải.
      dangChon = dongDangSua.danhMucSanPham();
    }
    DefaultComboBoxModel<DanhMucSanPham> model =
        new DefaultComboBoxModel<>(danhSach.toArray(DanhMucSanPham[]::new));
    if (dangChon != null || categoryBox.getItemCount() > 0) {
      String ma = dangChon == null ? null : dangChon.maDanhMuc();
      model.setSelectedItem(danhSach.stream()
          .filter(danhMuc -> danhMuc.maDanhMuc().equals(ma))
          .findFirst().orElse(null));
    }
    categoryBox.setModel(model);
  }

  private void taiDanhSach() {
    if (!daTimKiem) {
      dongDangChon = null;
      danhSachDong.clear();
      tableModel.setRowCount(0);
      capNhatLuaChon();
      statefulView.showEmpty("search", "Chưa tra cứu", "Nhập từ khóa rồi nhấn Tìm kiếm.");
      return;
    }
    trang.lamMoiDongBo();
  }

  /** Vẽ một trang; chỉ số dòng của bảng trùng với {@link #danhSachDong}. */
  private void veBang(List<DongSanPham> dong) {
    dongDangChon = null;
    danhSachDong.clear();
    danhSachDong.addAll(dong);
    tableModel.setRowCount(0);
    for (DongSanPham dongSanPham : danhSachDong) {
      tableModel.addRow(new Object[] {
          dongSanPham.maDongSP(),
          dongSanPham.tenDongSP(),
          dongSanPham.danhMucSanPham().tenDanhMuc(),
          dongSanPham.donViTinh(),
          dongSanPham.donGiaBanTruocThue(),
          dongSanPham.thue(),
          dongSanPham.trangThaiKinhDoanh() ? "Đang kinh doanh" : "Ngừng kinh doanh",
          ""
      });
    }
    capNhatLuaChon();
    if (tableModel.getRowCount() == 0) {
      statefulView.showEmpty("search", "Không tìm thấy dòng sản phẩm", "Thử từ khóa khác.");
    } else {
      statefulView.showContent();
    }
  }

  /** Chọn dòng theo chỉ số model, dùng chung cho nhấp đúp và kiểm thử. */
  void chonDong(int modelRow) {
    int viewRow = table.getTable().convertRowIndexToView(modelRow);
    if (viewRow >= 0) {
      table.getTable().setRowSelectionInterval(viewRow, viewRow);
    }
    capNhatLuaChon();
  }

  private void capNhatLuaChon() {
    int viewRow = table.getTable().getSelectedRow();
    dongDangChon = null;
    if (viewRow >= 0) {
      int modelRow = table.getTable().convertRowIndexToModel(viewRow);
      if (modelRow >= 0 && modelRow < danhSachDong.size()) {
        dongDangChon = danhSachDong.get(modelRow);
      }
    }
    boolean dangKinhDoanh = dongDangChon != null && dongDangChon.trangThaiKinhDoanh();
    ngungButton.setEnabled(dongDangChon != null && dangKinhDoanh);
    kinhDoanhLaiButton.setEnabled(dongDangChon != null && !dangKinhDoanh);
  }

  private void chonSua(int rowIndex) {
    if (rowIndex < 0 || rowIndex >= danhSachDong.size()) {
      return;
    }
    DongSanPham dong = danhSachDong.get(rowIndex);
    dongDangSua = dong;
    dongDangChon = dong;
    int viewRow = table.getTable().convertRowIndexToView(rowIndex);
    if (viewRow >= 0) {
      table.getTable().setRowSelectionInterval(viewRow, viewRow);
    }
    capNhatLuaChon();
    tenField.setText(dong.tenDongSP());
    chonDanhMuc(dong.danhMucSanPham() == null ? null : dong.danhMucSanPham().maDanhMuc());
    unitField.setText(dong.donViTinh());
    if (dong.donGiaBanTruocThue() != null) {
      priceField.setText(TienUtil.lamTron(dong.donGiaBanTruocThue()).toPlainString());
    } else {
      priceField.setText("0");
    }
    if (dong.thue() != null) {
      taxField.setText(dong.thue().stripTrailingZeros().toPlainString());
    } else {
      taxField.setText("0");
    }
    saveButton.setText("Cập nhật");
    clearErrors();
    datQuyenSuaGiaThue(laQuanLy());
    table.repaint();
  }

  /** C-08: khi sửa dòng đã có, chỉ Quản lý được đổi giá bán và thuế suất. */
  private void datQuyenSuaGiaThue(boolean duocSua) {
    priceField.getInputComponent().setEnabled(duocSua);
    taxField.getInputComponent().setEnabled(duocSua);
    String goiY = duocSua ? null : "Chỉ Quản lý đổi được tại mục Cập nhật giá bán và thuế suất";
    priceField.setHint(goiY);
    taxField.setHint(goiY);
  }

  private static boolean laQuanLy() {
    return CurrentSession.get()
        .map(nhanVien -> nhanVien.loaiQuyen() == LoaiQuyen.NHAN_VIEN_QUAN_LY)
        .orElse(false);
  }

  private void chonDanhMuc(String maDanhMuc) {
    categoryBox.setSelectedIndex(-1);
    if (maDanhMuc == null || maDanhMuc.isBlank()) {
      return;
    }
    for (int i = 0; i < categoryBox.getItemCount(); i++) {
      DanhMucSanPham item = categoryBox.getItemAt(i);
      if (item != null && maDanhMuc.equals(item.maDanhMuc())) {
        categoryBox.setSelectedIndex(i);
        return;
      }
    }
  }

  private void huyChinhSua(int rowIndex) {
    resetForm();
  }

  private void resetForm() {
    dongDangSua = null;
    dongDangChon = null;
    tenField.setText("");
    unitField.setText("");
    priceField.setText("");
    taxField.setText("");
    categoryBox.setSelectedIndex(-1);
    saveButton.setText("Lưu");
    clearErrors();
    datQuyenSuaGiaThue(true);
    capNhatLuaChon();
    table.repaint();
  }

  private void importExcel() {
    JFileChooser chooser = ExcelFileChoosers.taoHopThoaiNhap("Chọn tệp Excel nhập dòng sản phẩm");
    if (chooser.showOpenDialog(view) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    File file = chooser.getSelectedFile();
    if (file == null || !file.exists()) {
      JOptionPane.showMessageDialog(view, "Vui lòng chọn tệp Excel hợp lệ.", "Nhập dòng sản phẩm", JOptionPane.ERROR_MESSAGE);
      return;
    }

    importButton.setBusy(true);
    new SwingWorker<DongSanPhamController.KetQua<DongSanPhamController.NhapKetQua>, Void>() {
      @Override
      protected DongSanPhamController.KetQua<DongSanPhamController.NhapKetQua> doInBackground() {
        return controller.nhapDanhSach(file);
      }

      @Override
      protected void done() {
        importButton.setBusy(false);
        try {
          DongSanPhamController.KetQua<DongSanPhamController.NhapKetQua> ketQua = get();
          if (ketQua.thanhCong()) {
            JOptionPane.showMessageDialog(
                view,
                ketQua.thongBao(),
                "Nhập dòng sản phẩm",
                JOptionPane.INFORMATION_MESSAGE);
            resetForm();
            timKiem();
          } else {
            JOptionPane.showMessageDialog(
                view,
                ketQua.thongBao(),
                "Nhập dòng sản phẩm",
                JOptionPane.ERROR_MESSAGE);
          }
        } catch (Exception ex) {
          JOptionPane.showMessageDialog(
              view,
              "Không thể nhập tệp Excel. Vui lòng kiểm tra cấu trúc dữ liệu.",
              "Nhập dòng sản phẩm",
              JOptionPane.ERROR_MESSAGE);
        }
      }
    }.execute();
  }

  private void xacNhanNgungKinhDoanh() {
    if (dongDangChon == null) {
      return;
    }
    String maDong = dongDangChon.maDongSP();
    ConfirmDialog.confirm(
        view,
        "Xác nhận ngừng kinh doanh",
        "Dòng " + maDong + " sẽ không còn được bán. Tiếp tục?",
        "Ngừng kinh doanh",
        () -> apDungTrangThai(false));
  }

  private void xacNhanKinhDoanhLai() {
    if (dongDangChon == null) {
      return;
    }
    String maDong = dongDangChon.maDongSP();
    ConfirmDialog.confirm(
        view,
        "Xác nhận kinh doanh lại",
        "Dòng " + maDong + " sẽ được bán trở lại. Tiếp tục?",
        "Kinh doanh lại",
        () -> apDungTrangThai(true));
  }

  /**
   * Áp dụng trạng thái kinh doanh cho dòng đang chọn; gọi controller ngoài EDT rồi tải lại danh sách.
   *
   * @param kinhDoanh {@code true} để kinh doanh lại, {@code false} để ngừng kinh doanh
   */
  void apDungTrangThai(boolean kinhDoanh) {
    if (dongDangChon == null) {
      return;
    }
    String maDong = dongDangChon.maDongSP();
    ngungButton.setEnabled(false);
    kinhDoanhLaiButton.setEnabled(false);
    new SwingWorker<DongSanPhamController.KetQua<DongSanPham>, Void>() {
      @Override
      protected DongSanPhamController.KetQua<DongSanPham> doInBackground() {
        return kinhDoanh ? controller.kinhDoanhLai(maDong) : controller.ngungKinhDoanh(maDong);
      }

      @Override
      protected void done() {
        try {
          DongSanPhamController.KetQua<DongSanPham> ketQua = get();
          if (ketQua.thanhCong()) {
            if (dongDangSua != null && dongDangSua.maDongSP().equals(maDong) && ketQua.duLieu() != null) {
              dongDangSua = ketQua.duLieu();
            }
            Toast.success(view, ketQua.thongBao());
            taiDanhSach();
            int modelRow = -1;
            for (int i = 0; i < danhSachDong.size(); i++) {
              if (danhSachDong.get(i).maDongSP().equals(maDong)) {
                modelRow = i;
                break;
              }
            }
            if (modelRow >= 0) {
              table.getTable().setRowSelectionInterval(modelRow, modelRow);
              capNhatLuaChon();
            } else {
              dongDangChon = null;
              capNhatLuaChon();
            }
          } else {
            Toast.error(view, ketQua.thongBao());
            capNhatLuaChon();
          }
        } catch (Exception ex) {
          Toast.error(view, "Không thể cập nhật trạng thái kinh doanh của dòng sản phẩm");
          capNhatLuaChon();
        }
      }
    }.execute();
  }

  DtaqButton nutNgung() {
    return ngungButton;
  }

  DtaqButton nutKinhDoanhLai() {
    return kinhDoanhLaiButton;
  }

  private void luu() {
    clearErrors();

    if (tenField.getText() == null || tenField.getText().isBlank()) {
      tenField.setError("Vui lòng nhập tên dòng sản phẩm");
      return;
    }

    Object selected = categoryBox.getSelectedItem();
    if (selected == null) {
      categoryField.setError("Vui lòng chọn danh mục sản phẩm");
      return;
    }

    String donViTinh = DongSanPhamController.normalizeDonViTinh(unitField.getText());
    if (donViTinh == null || donViTinh.isBlank()) {
      unitField.setError("Đơn vị tính chỉ chấp nhận Chiếc hoặc Cái");
      return;
    }
    unitField.setText(donViTinh);

    if (priceField.getText() == null || priceField.getText().isBlank()) {
      priceField.setError("Vui lòng nhập giá bán trước thuế");
      return;
    }
    if (priceField.getMoney() <= 0) {
      priceField.setError("Giá bán trước thuế phải lớn hơn 0");
      return;
    }

    BigDecimal thue;
    try {
      thue = parseThue(taxField.getText());
    } catch (IllegalArgumentException ex) {
      taxField.setError(ex.getMessage());
      return;
    }

    String maDanhMuc = ((DanhMucSanPham) selected).maDanhMuc();
    DongSanPhamController.KetQua<DongSanPham> ketQua;
    try {
      if (dongDangSua != null) {
        ketQua = controller.capNhat(
            dongDangSua.maDongSP(),
            tenField.getText(),
            maDanhMuc,
            donViTinh,
            BigDecimal.valueOf(priceField.getMoney()),
            thue,
            dongDangSua.trangThaiKinhDoanh());
      } else {
        ketQua = controller.themMoi(
            tenField.getText(),
            maDanhMuc,
            donViTinh,
            BigDecimal.valueOf(priceField.getMoney()),
            thue,
            true);
      }
    } catch (SecurityException ex) {
      tenField.setError(ex.getMessage());
      return;
    } catch (DataAccessException ex) {
      tenField.setError(DataAccessException.thongBao(ex, "Không thể lưu dòng sản phẩm"));
      return;
    }
    if (ketQua.thanhCong()) {
      clearErrors();
      resetForm();
      taiDanhSach();
      return;
    }
    if (ketQua.thongBao().toLowerCase().contains("đơn vị tính")) {
      unitField.setError(ketQua.thongBao());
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
    tenField.setError(ketQua.thongBao());
  }

  static BigDecimal parseThue(String text) {
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("Vui lòng nhập thuế suất");
    }
    String chuan = text.trim().replace(',', '.');
    BigDecimal giaTri;
    try {
      giaTri = new BigDecimal(chuan);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Thuế suất không đúng định dạng số");
    }
    if (giaTri.compareTo(BigDecimal.ZERO) < 0 || giaTri.compareTo(BigDecimal.valueOf(100)) > 0) {
      throw new IllegalArgumentException("Thuế suất phải nằm trong khoảng 0% đến 100%");
    }
    if (giaTri.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException("Thuế suất tối đa 2 chữ số thập phân");
    }
    return giaTri;
  }

  private void clearErrors() {
    tenField.setError(null);
    categoryField.setError(null);
    unitField.setError(null);
    priceField.setError(null);
    taxField.setError(null);
  }

  @Override
  public PageId id() {
    return PageId.PRODUCT_LINES;
  }

  @Override
  public String title() {
    return "Quản lý dòng sản phẩm";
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
