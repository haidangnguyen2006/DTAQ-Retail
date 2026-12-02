package com.dtaq.retail.ui.page.report;

import com.dtaq.retail.controller.ThongKeNhanVienController;
import com.dtaq.retail.controller.ThongKeNhanVienController.BaoCao;
import com.dtaq.retail.controller.ThongKeNhanVienController.DoiChieu;
import com.dtaq.retail.controller.ThongKeNhanVienController.MucNhanXet;
import com.dtaq.retail.controller.ThongKeNhanVienController.NhanXet;
import com.dtaq.retail.controller.ThongKeNhanVienController.PhanTich;
import com.dtaq.retail.dao.ThongKeNhanVienDao.DieuChinhDoiChieu;
import com.dtaq.retail.dao.ThongKeNhanVienDao.DongThongKeNhanVien;
import com.dtaq.retail.dao.ThongKeNhanVienDao.HoaDonDoiChieu;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.ui.component.ExcelFileChoosers;
import com.dtaq.retail.ui.component.Pagination;
import com.dtaq.retail.ui.component.PagedLoader;
import com.dtaq.retail.ui.component.BarChartPanel;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.ConfirmDialog;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.FormField;
import com.dtaq.retail.ui.component.InfoCallout;
import com.dtaq.retail.ui.component.KpiCard;
import com.dtaq.retail.ui.component.KyBaoCaoFilter;
import com.dtaq.retail.ui.component.ModalDialog;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.Responsive;
import com.dtaq.retail.ui.component.StatefulView;
import com.dtaq.retail.ui.component.Toast;
import com.dtaq.retail.ui.component.table.RowAction;
import com.dtaq.retail.ui.format.DateFormats;
import com.dtaq.retail.ui.format.PersonNames;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqFonts;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import com.dtaq.retail.util.DateRange;
import com.dtaq.retail.util.TienUtil;
import java.awt.Frame;
import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.ActionMap;
import javax.swing.DefaultComboBoxModel;
import javax.swing.InputMap;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import net.miginfocom.swing.MigLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Màn hình Thống kê doanh số theo nhân viên (UC016): chọn kỳ và phạm vi nhân viên, xem số hóa đơn
 * và doanh số trước thuế đã điều chỉnh đổi/trả, đối chiếu từng nhân viên và xuất Excel. Chỉ đọc.
 */
public final class SalesByEmployeePage implements Page {

  private static final Logger log = LoggerFactory.getLogger(SalesByEmployeePage.class);

  private static final String LOAD_ERROR = "Không thể tải báo cáo. Vui lòng thử lại";
  private static final int SO_COT_BIEU_DO = 8;
  private static final LuaChon TAT_CA = new LuaChon(null, "Tất cả nhân viên");

  /** Một mục của bộ lọc phạm vi nhân viên; {@code maNV = null} là tất cả. */
  private record LuaChon(String maNV, String nhan) {
    @Override
    public String toString() {
      return nhan;
    }
  }

  private final ThongKeNhanVienController controller;
  private final JPanel view;
  private final KyBaoCaoFilter kyFilter = new KyBaoCaoFilter();
  private final FormField nhanVienField = FormField.combo("Phạm vi nhân viên", new LuaChon[] {TAT_CA});
  private final DtaqButton exportBtn = DtaqButton.secondary("Xuất Excel", "download");
  private final KpiCard kpiSauDieuChinh = new KpiCard("Doanh số thực", "—", "Sau điều chỉnh đổi/trả").withIcon("trending-up", com.dtaq.retail.ui.theme.DtaqColors.CHART_1);
  private final KpiCard kpiHoaDon = new KpiCard("Số hóa đơn", "—", "Hóa đơn đã thanh toán trong kỳ").withIcon("receipt-text", com.dtaq.retail.ui.theme.DtaqColors.CHART_5);
  private final KpiCard kpiTrungBinh = new KpiCard("TB mỗi hóa đơn", "—", "Doanh số thực / số hóa đơn").withIcon("chart-column", com.dtaq.retail.ui.theme.DtaqColors.CHART_3);
  private final KpiCard kpiDieuChinh = new KpiCard("Hàng trả trừ doanh số", "—", "Phiếu trả hoàn tất trong kỳ").withIcon("corner-down-left", com.dtaq.retail.ui.theme.DtaqColors.CHART_2);
  private final BarChartPanel chart = new BarChartPanel();
  private final JPanel insightList = new JPanel(new MigLayout("fillx, insets 0, wrap 1", "[grow,fill]", "[]8[]"));
  private final DefaultTableModel tableModel = DataTable.readOnlyModel(new String[] {
      "Mã nhân viên", "Họ và tên", "Số hóa đơn", "Doanh số trước thuế (VND)",
      "Điều chỉnh đổi/trả (VND)", "Sau điều chỉnh (VND)", "TB/hóa đơn (VND)", "Tỉ lệ trả",
      "Tỉ trọng", "Thao tác"}, 9);
  private final Pagination trangPagination = new Pagination();
  private final PagedLoader<DongThongKeNhanVien> trang =
      new PagedLoader<>(trangPagination, 20, "nhân viên", this::veTrang);
  private final DataTable dataTable = new DataTable(tableModel, 52);
  private final StatefulView tableState;
  /** Dòng đang hiển thị, sắp theo doanh số thực giảm dần; chỉ số dòng bảng tham chiếu danh sách này. */
  private final List<DongThongKeNhanVien> dongHienThi = new ArrayList<>();

  private BaoCao baoCao;
  private boolean daTaiNhanVien;
  private int loadRequest;

  /**
   * Khởi tạo trang thống kê doanh số theo nhân viên.
   *
   * @param controller bộ điều khiển thống kê; không được {@code null}
   */
  public SalesByEmployeePage(ThongKeNhanVienController controller) {
    this.controller = Objects.requireNonNull(controller, "controller");

    view = new JPanel(new MigLayout(
        "fillx, insets " + DtaqSpacing.PAGE_PADDING,
        "[grow]",
        "[]" + DtaqSpacing.SECTION_GAP + "[]" + DtaqSpacing.SECTION_GAP + "[]"
            + DtaqSpacing.SECTION_GAP + "[]" + DtaqSpacing.SECTION_GAP + "[]"));
    view.setBackground(DtaqColors.BG_APP);

    PageHeader header = new PageHeader("Thống kê doanh số theo nhân viên", null);
    exportBtn.setShortcutKey("Ctrl+E");
    exportBtn.setEnabled(false);
    exportBtn.addActionListener(e -> exportReport());
    header.setTrailing(exportBtn);
    view.add(header, "growx, wrap");

    Card filterCard = Card.standard();
    // Hai cột cùng cấu trúc nhãn – điều khiển – khoảng đệm dưới nên căn đỉnh là thẳng hàng.
    JPanel phamViRow = new JPanel(new MigLayout("fillx, insets 0", "[240:280:320,fill]16[grow]", "[top]"));
    phamViRow.setOpaque(false);
    nhanVienField.setShortcut("F2");
    phamViRow.add(nhanVienField, "growx");
    phamViRow.add(buildPresetField(), "growx");
    filterCard.add(phamViRow, "growx, wrap");
    filterCard.add(kyFilter, "growx");
    kyFilter.setOnApply(this::loadReport);
    view.add(filterCard, "growx, wrap");

    JPanel kpiRow = new JPanel(new MigLayout("fillx, insets 0, gapx 16", "[grow,fill][grow,fill][grow,fill][grow,fill]", "[]"));
    kpiRow.setOpaque(false);
    Responsive.grid(kpiRow, 220, 4);
    kpiRow.add(kpiSauDieuChinh);
    kpiRow.add(kpiHoaDon);
    kpiRow.add(kpiTrungBinh);
    kpiRow.add(kpiDieuChinh);
    view.add(kpiRow, "growx, wrap");

    chart.setUnit("Triệu ₫", "tr");
    chart.setEmptyText("Chưa có doanh số trong kỳ");
    Card chartCard = Card.section("Doanh số thực theo nhân viên", "Top " + SO_COT_BIEU_DO + ", triệu đồng", null);
    chartCard.add(chart, "grow, h 260!");
    insightList.setOpaque(false);
    Card insightCard = Card.section("Nhận xét nhanh", "Tự rút ra từ số liệu của kỳ", null);
    insightCard.add(insightList, "growx");
    JPanel phanTichRow = new JPanel(new MigLayout("fillx, insets 0, gapx 16", "[grow 60,fill][grow 40,fill]", "[top]"));
    phanTichRow.setOpaque(false);
    Responsive.grid(phanTichRow, 420, 2);
    phanTichRow.add(chartCard, "growy");
    phanTichRow.add(insightCard, "growy");
    view.add(phanTichRow, "growx, wrap");

    dataTable.setCodeColumn(0);
    dataTable.setNumberColumn(2);
    dataTable.setMoneyColumn(3);
    dataTable.setMoneyColumn(4);
    dataTable.setMoneyColumn(5);
    dataTable.setMoneyColumn(6);
    dataTable.setNumberColumn(7);
    dataTable.setNumberColumn(8);
    dataTable.setColumnWidths(150, 170, 80, 150, 140, 150, 130, 80, 80, 110);
    dataTable.setActionColumn(9, RowAction.secondary("Đối chiếu", this::openDoiChieu));
    dataTable.setOnRowDoubleClick(this::openDoiChieu);
    dataTable.setVisibleRows(3, 12);
    tableState = new StatefulView(dataTable, "chart-no-axes-combined", "Chưa có báo cáo",
        "Chọn kỳ và phạm vi nhân viên rồi bấm Áp dụng.");
    tableState.setOnRetry(() -> kyFilter.apply());

    Card tableCard = Card.section("Chi tiết theo nhân viên",
        "Sắp theo doanh số thực giảm dần • nhấp đúp một dòng để đối chiếu hóa đơn", null);
    tableCard.add(tableState, "growx, wrap");
    tableCard.add(trangPagination, "growx");
    view.add(tableCard, "growx");
  }

  /**
   * Nút chọn nhanh kỳ hay dùng, đặt thẳng hàng với ô phạm vi nhân viên bên cạnh và không bị co cắt
   * nút khi màn hình hẹp.
   */
  private JPanel buildPresetField() {
    JPanel block = new JPanel(new MigLayout(
        "fillx, insets 0", "[grow]", "[]" + DtaqSpacing.FIELD_LABEL_GAP + "[]"));
    block.setOpaque(false);
    JLabel label = new JLabel("Chọn nhanh");
    label.setFont(DtaqFonts.LABEL);
    label.setForeground(DtaqColors.TEXT);
    block.add(label, "wrap");

    JPanel row = new JPanel(new MigLayout("insets 0, gapx 6, gapy 6, aligny center", "", "[center]"));
    row.setOpaque(false);
    addPreset(row, "Hôm nay", () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay, homNay);
    });
    addPreset(row, "7 ngày", () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay.minusDays(6), homNay);
    });
    addPreset(row, "Tháng này", () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay.withDayOfMonth(1), homNay);
    });
    addPreset(row, "Tháng trước", () -> {
      LocalDate dauThangTruoc = LocalDate.now().minusMonths(1).withDayOfMonth(1);
      return new DateRange(dauThangTruoc, dauThangTruoc.withDayOfMonth(dauThangTruoc.lengthOfMonth()));
    });
    addPreset(row, "Năm nay", () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay.withDayOfYear(1), homNay);
    });
    block.add(row, "growx, hmin " + DtaqSpacing.CONTROL_H);
    return block;
  }

  private void addPreset(JPanel row, String nhan, Supplier<DateRange> kySupplier) {
    // Dạng chip nhỏ, căn giữa theo chiều cao ô nhập bên cạnh.
    DtaqButton nut = DtaqButton.secondarySmall(nhan);
    nut.addActionListener(e -> {
      DateRange ky = kySupplier.get();
      kyFilter.setDateRange(ky.tuNgay(), ky.denNgay());
      kyFilter.apply();
    });
    row.add(nut);
  }

  // ---------------------------------------------------------------- tải dữ liệu

  private void loadNhanVien() {
    LuaChon dangChon = (LuaChon) combo().getSelectedItem();
    String maDangChon = dangChon == null ? null : dangChon.maNV();
    run(controller::danhSachNhanVien, nhanViens -> {
      List<LuaChon> luaChon = new ArrayList<>();
      luaChon.add(TAT_CA);
      LuaChon chonLai = TAT_CA;
      for (NhanVien nv : nhanViens) {
        LuaChon item = new LuaChon(nv.maNV(), nv.maNV() + " • " + nv.hoTen()
            + (nv.trangThaiHoatDong() ? "" : " (đã khóa)"));
        luaChon.add(item);
        if (maDangChon != null && maDangChon.equals(nv.maNV())) {
          chonLai = item;
        }
      }
      DefaultComboBoxModel<LuaChon> model = new DefaultComboBoxModel<>(luaChon.toArray(new LuaChon[0]));
      model.setSelectedItem(chonLai);
      combo().setModel(model);
      daTaiNhanVien = true;
    }, message -> Toast.error(view, message));
  }

  private void loadReport(DateRange ky) {
    int request = ++loadRequest;
    String maNV = ((LuaChon) combo().getSelectedItem()).maNV();
    tableState.showLoading();
    for (KpiCard kpi : List.of(kpiSauDieuChinh, kpiHoaDon, kpiTrungBinh, kpiDieuChinh)) {
      kpi.setLoading();
    }
    exportBtn.setEnabled(false);
    run(() -> controller.phanTich(ky, maNV), ketQua -> {
      if (request == loadRequest) {
        render(ketQua);
      }
    }, message -> {
      if (request == loadRequest) {
        baoCao = null;
        resetKpi();
        renderInsights(List.of());
        chart.setData(List.of());
        tableState.showError(message);
      }
    });
  }

  private void render(PhanTich phanTich) {
    BaoCao ketQua = phanTich.hienTai();
    BaoCao truoc = phanTich.kyTruoc();
    baoCao = ketQua;
    trang.datDanhSach(List.of());
    dongHienThi.clear();
    renderInsights(phanTich.nhanXet());
    if (ketQua.dong().isEmpty()) {
      resetKpi();
      chart.setData(List.of());
      tableState.showEmpty("chart-no-axes-combined", "Không có phát sinh",
          "Không có hóa đơn đã thanh toán hoặc hàng trả hoàn tất trong kỳ đã chọn.");
      return;
    }
    dongHienThi.addAll(ketQua.dong().stream()
        .sorted(Comparator.comparing(DongThongKeNhanVien::sauDieuChinh).reversed()).toList());
    BigDecimal tong = ketQua.tongSauDieuChinh();
    trang.datDanhSach(dongHienThi);
    chart.setData(dongHienThi.stream().limit(SO_COT_BIEU_DO)
        .map(d -> new BarChartPanel.BarPoint(PersonNames.shortName(d.hoTen()),
            d.sauDieuChinh().doubleValue() / 1_000_000d))
        .toList());

    kpiSauDieuChinh.setValue(TienUtil.dinhDang(tong));
    setTrend(kpiSauDieuChinh, phanTich.bienDong(tong, truoc.tongSauDieuChinh()),
        "Trước điều chỉnh " + TienUtil.dinhDang(ketQua.tongDoanhSo()));
    kpiHoaDon.setValue(String.valueOf(ketQua.tongSoHoaDon()));
    setTrend(kpiHoaDon, phanTich.bienDong(BigDecimal.valueOf(ketQua.tongSoHoaDon()),
        BigDecimal.valueOf(truoc.tongSoHoaDon())), "Kỳ trước " + truoc.tongSoHoaDon() + " hóa đơn");
    BigDecimal tb = ThongKeNhanVienController.trungBinhHoaDon(tong, ketQua.tongSoHoaDon());
    kpiTrungBinh.setValue(TienUtil.dinhDang(tb));
    setTrend(kpiTrungBinh, phanTich.bienDong(tb,
        ThongKeNhanVienController.trungBinhHoaDon(truoc.tongSauDieuChinh(), truoc.tongSoHoaDon())),
        "Doanh số thực / số hóa đơn");
    kpiDieuChinh.setValue(TienUtil.dinhDang(ketQua.tongDieuChinh()));
    kpiDieuChinh.setCaption("= " + ThongKeNhanVienController.dinhDangPhanTram(
        ThongKeNhanVienController.phanTram(ketQua.tongDieuChinh(), ketQua.tongDoanhSo()))
        + " doanh số trước điều chỉnh");
    exportBtn.setEnabled(true);
    tableState.showContent();
  }

  /** Chú thích KPI: mũi tên tăng/giảm so với kỳ trước, hoặc chú thích mặc định khi kỳ trước bằng 0. */
  private static void setTrend(KpiCard kpi, BigDecimal bienDong, String macDinh) {
    if (bienDong == null) {
      kpi.setCaption(macDinh + " • kỳ trước chưa có số liệu");
    } else if (bienDong.signum() == 0) {
      kpi.setTrend(KpiCard.Trend.NEUTRAL, "Không đổi so với kỳ trước");
    } else {
      kpi.setTrend(bienDong.signum() > 0 ? KpiCard.Trend.UP : KpiCard.Trend.DOWN,
          ThongKeNhanVienController.dinhDangPhanTram(bienDong.abs()) + " so với kỳ trước");
    }
  }

  private void renderInsights(List<NhanXet> nhanXet) {
    insightList.removeAll();
    if (nhanXet.isEmpty()) {
      JLabel trong = new JLabel("Chưa đủ số liệu để rút ra nhận xét cho kỳ này.");
      trong.setFont(DtaqFonts.BODY_13);
      trong.setForeground(DtaqColors.TEXT_MUTED);
      insightList.add(trong);
    }
    for (NhanXet nx : nhanXet) {
      insightList.add(new InfoCallout(
          nx.muc() == MucNhanXet.CANH_BAO ? InfoCallout.Kind.WARNING : InfoCallout.Kind.INFO,
          // Cố định bề rộng để nhãn HTML xuống dòng thay vì kéo giãn thẻ.
          "<div style='width:330px'>" + nx.noiDung().replace("&", "&amp;").replace("<", "&lt;") + "</div>"), "wmin 0");
    }
    insightList.revalidate();
    insightList.repaint();
  }

  private void resetKpi() {
    for (KpiCard kpi : List.of(kpiSauDieuChinh, kpiHoaDon, kpiTrungBinh, kpiDieuChinh)) {
      kpi.setValue("—");
      kpi.setCaption("Không có phát sinh trong kỳ");
    }
  }

  // ---------------------------------------------------------------- đối chiếu (10.a)

  /** Vẽ một trang của bảng thống kê (đã sắp theo doanh số thực giảm dần). */
  private void veTrang(List<DongThongKeNhanVien> dong) {
    tableModel.setRowCount(0);
    BigDecimal tong = baoCao == null ? BigDecimal.ZERO : baoCao.tongSauDieuChinh();
    boolean coTongDuong = tong.signum() > 0;
    for (DongThongKeNhanVien d : dong) {
      tableModel.addRow(new Object[] {
          d.maNV(), d.dangHoatDong() ? d.hoTen() : d.hoTen() + " (đã khóa)", d.soHoaDon(),
          d.doanhSo(), d.dieuChinh(), d.sauDieuChinh(),
          ThongKeNhanVienController.trungBinhHoaDon(d.sauDieuChinh(), d.soHoaDon()),
          ThongKeNhanVienController.dinhDangPhanTram(ThongKeNhanVienController.phanTram(d.dieuChinh(), d.doanhSo())),
          coTongDuong ? ThongKeNhanVienController.dinhDangPhanTram(ThongKeNhanVienController.phanTram(d.sauDieuChinh(), tong)) : "—",
          ""
      });
    }
  }

  private void openDoiChieu(int modelRow) {
    // Lấy đúng dòng đang hiển thị: bảng đã sắp lại nên không trùng thứ tự của báo cáo gốc.
    DongThongKeNhanVien dong = trang.dong(modelRow);
    if (baoCao == null || dong == null) {
      return;
    }
    DateRange ky = baoCao.ky();
    run(() -> controller.doiChieu(ky, dong.maNV()),
        doiChieu -> new DoiChieuDialog(ConfirmDialog.frameOf(view), dong, ky, doiChieu).setVisible(true),
        message -> Toast.error(view, message));
  }

  /** Hộp thoại liệt kê hóa đơn và phiếu trả dùng để tính doanh số của một nhân viên. */
  private static final class DoiChieuDialog extends ModalDialog {

    DoiChieuDialog(Frame parent, DongThongKeNhanVien dong, DateRange ky, DoiChieu doiChieu) {
      super(parent, "Đối chiếu doanh số " + dong.maNV(), dong.hoTen() + " • "
          + DateFormats.formatDate(ky.tuNgay()) + " – " + DateFormats.formatDate(ky.denNgay()), 920);

      DefaultTableModel hoaDonModel = DataTable.readOnlyModel(new String[] {
          "Mã hóa đơn", "Ngày lập", "Khách hàng", "Số sản phẩm", "Tiền trước thuế (VND)"});
      for (HoaDonDoiChieu hd : doiChieu.hoaDons()) {
        hoaDonModel.addRow(new Object[] {
            hd.maHD(), DateFormats.formatDate(hd.ngayLap()), hd.tenKhachHang(), hd.soSanPham(), hd.tienTruocThue()});
      }
      DataTable hoaDonTable = new DataTable(hoaDonModel);
      hoaDonTable.setCodeColumn(0);
      hoaDonTable.setNumberColumn(3);
      hoaDonTable.setMoneyColumn(4);
      hoaDonTable.setVisibleRows(2, 6);

      DefaultTableModel dieuChinhModel = DataTable.readOnlyModel(new String[] {
          "Mã phiếu trả", "Hóa đơn gốc", "Ngày hoàn tất", "Số máy trả", "Giá trị trừ (VND)"});
      for (DieuChinhDoiChieu dc : doiChieu.dieuChinhs()) {
        dieuChinhModel.addRow(new Object[] {
            dc.maPhieuTra(), dc.maHD(), DateFormats.formatDate(dc.ngayHoanTat()), dc.soMay(), dc.giaTriTru()});
      }
      DataTable dieuChinhTable = new DataTable(dieuChinhModel);
      dieuChinhTable.setCodeColumn(0);
      dieuChinhTable.setNumberColumn(3);
      dieuChinhTable.setMoneyColumn(4);
      dieuChinhTable.setVisibleRows(2, 4);

      getBody().add(sectionTitle("Hóa đơn đã thanh toán (" + doiChieu.hoaDons().size() + ") • "
          + TienUtil.dinhDang(dong.doanhSo())), "growx, wrap, gapbottom 8");
      getBody().add(new StatefulView(hoaDonTable, "receipt-text", "Không có hóa đơn trong kỳ", null) {
        { if (!doiChieu.hoaDons().isEmpty()) showContent(); }
      }, "growx, wrap, gapbottom 16");
      getBody().add(sectionTitle("Điều chỉnh hàng trả (" + doiChieu.dieuChinhs().size() + ") • −"
          + TienUtil.dinhDang(dong.dieuChinh())), "growx, wrap, gapbottom 8");
      getBody().add(new StatefulView(dieuChinhTable, "receipt-text", "Không có hàng trả trong kỳ", null) {
        { if (!doiChieu.dieuChinhs().isEmpty()) showContent(); }
      }, "growx, wrap, gapbottom 16");
      getBody().add(sectionTitle("Sau điều chỉnh: " + TienUtil.dinhDang(dong.sauDieuChinh())), "growx");

      DtaqButton dong2 = DtaqButton.primary("Đóng");
      dong2.addActionListener(e -> dispose());
      setPrimaryAction(dong2);
      setActions(dong2);
    }

    private static JLabel sectionTitle(String text) {
      JLabel label = new JLabel(text);
      label.setFont(DtaqFonts.CARD_TITLE);
      label.setForeground(DtaqColors.TEXT);
      return label;
    }
  }

  // ---------------------------------------------------------------- xuất Excel

  private void exportReport() {
    BaoCao hienThi = baoCao;
    if (hienThi == null) {
      return;
    }
    JFileChooser chooser = ExcelFileChoosers.taoHopThoaiXuat(
        "Xuất báo cáo doanh số theo nhân viên", "doanh-so-theo-nhan-vien.xlsx");
    if (chooser.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    File selected = chooser.getSelectedFile();
    File target = selected.getName().toLowerCase().endsWith(".xlsx")
        ? selected : new File(selected.getParentFile(), selected.getName() + ".xlsx");
    exportBtn.setEnabled(false);
    run(() -> controller.xuatExcel(target, hienThi), loi -> {
      exportBtn.setEnabled(baoCao != null);
      if (loi == null) {
        Toast.success(view, "Đã xuất " + target.getName());
      } else {
        ConfirmDialog.info(view, "Xuất Excel thất bại", loi, null);
      }
    }, message -> {
      exportBtn.setEnabled(baoCao != null);
      ConfirmDialog.info(view, "Xuất Excel thất bại", message, null);
    });
  }

  // ---------------------------------------------------------------- tiện ích

  @SuppressWarnings("unchecked")
  private JComboBox<LuaChon> combo() {
    return (JComboBox<LuaChon>) nhanVienField.getInputComponent();
  }

  /** Chạy truy vấn ngoài EDT; kết quả và lỗi được trả về trên EDT. */
  private <T> void run(Callable<T> task, Consumer<T> onSuccess, Consumer<String> onError) {
    new SwingWorker<T, Void>() {
      @Override
      protected T doInBackground() throws Exception {
        return task.call();
      }

      @Override
      protected void done() {
        try {
          onSuccess.accept(get());
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          onError.accept(LOAD_ERROR);
        } catch (ExecutionException e) {
          Throwable cause = e.getCause();
          log.warn("Thống kê doanh số theo nhân viên thất bại (exception={})",
              cause == null ? "none" : cause.getClass().getName());
          onError.accept(cause instanceof SecurityException ? cause.getMessage() : LOAD_ERROR);
        }
      }
    }.execute();
  }

  // ---------------------------------------------------------------- Page

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bindFocus(inputMap, actionMap, nhanVienField.getInputComponent());
    Shortcuts.bind(inputMap, actionMap, Shortcuts.REFRESH, "refreshSalesByEmployee", kyFilter::apply);
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.EXPORT, "exportSalesByEmployee", exportBtn);
  }

  @Override
  public void onShow() {
    loadNhanVien();
    kyFilter.apply();
  }

  @Override
  public PageId id() {
    return PageId.SALES_BY_EMPLOYEE;
  }

  @Override
  public String title() {
    return "Thống kê doanh số theo nhân viên";
  }

  @Override
  public String section() {
    return "Quản lý";
  }

  @Override
  public JComponent view() {
    return view;
  }
}
