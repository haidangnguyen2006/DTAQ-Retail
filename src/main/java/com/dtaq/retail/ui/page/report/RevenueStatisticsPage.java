package com.dtaq.retail.ui.page.report;

import com.dtaq.retail.controller.ThongKeDoanhThuController;
import com.dtaq.retail.controller.ThongKeDoanhThuController.ChiTietTaiChinh;
import com.dtaq.retail.controller.ThongKeDoanhThuController.MocSoSanh;
import com.dtaq.retail.ui.component.BarChartPanel;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.ConfirmDialog;
import com.dtaq.retail.ui.component.DonutChartPanel;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.ExcelFileChoosers;
import com.dtaq.retail.ui.component.KpiCard;
import com.dtaq.retail.ui.component.KyBaoCaoFilter;
import com.dtaq.retail.ui.component.MultiYearChartPanel;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.Responsive;
import com.dtaq.retail.ui.component.SegmentedControl;
import com.dtaq.retail.ui.component.Tile;
import com.dtaq.retail.ui.format.DateFormats;
import com.dtaq.retail.ui.format.MoneyFormat;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqFonts;
import com.dtaq.retail.ui.theme.DtaqIcons;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import com.dtaq.retail.util.DateRange;
import com.dtaq.retail.util.TienUtil;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.InputMap;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.SwingWorker;
import net.miginfocom.swing.MigLayout;

/**
 * Màn hình Thống kê doanh thu (UC017, RevenueStatisticsPage).
 *
 * <p>Tổng hợp doanh thu trước thuế sau điều chỉnh đổi/trả, tách riêng tiền thuế VAT và tổng tiền
 * thanh toán; hỗ trợ đối chiếu kỳ trước, so sánh cùng thời điểm qua 5 năm, phân tích mùa vụ 12
 * tháng và cơ cấu doanh thu theo danh mục hoặc dòng sản phẩm.
 */
public class RevenueStatisticsPage implements Page {

  private static final Locale VI = Locale.of("vi", "VN");
  private static final String NOT_CONNECTED_TIP = "Tính năng tạm thời chưa khả dụng";
  private static final String CAPTION_PRETAX = "Đã trừ hoàn trả và đổi hàng";
  private static final String CAPTION_TAX = "Thuế VAT sau điều chỉnh";
  private static final String KHONG_PHAT_SINH = "Không có phát sinh trong kỳ";
  private static final String[] GRANULARITY_TITLES = {
      "Doanh thu theo ngày", "Doanh thu theo tuần", "Doanh thu theo tháng", "Doanh thu theo năm"};

  /** Chỉ tiêu tổng hợp của kỳ báo cáo do controller tính; {@code soVoiKyTruoc} có thể {@code null}. */
  public record RevenueSummary(
      long tongDoanhThu,
      long tongTruocThue,
      long tongThue,
      int soHoaDon,
      int soPhieuDoiTra,
      KpiCard.Trend xuHuong,
      String soVoiKyTruoc
  ) {}

  private final JPanel view;
  private final ThongKeDoanhThuController controller;
  private ThongKeDoanhThuController.BaoCao baoCao;
  private DateRange kyBaoCao = new DateRange(LocalDate.now().minusDays(29), LocalDate.now());
  private int nhomThoiGian;
  private int cheDoNhieuNam; // 0 = Cùng kỳ 5 năm, 1 = Mùa vụ T1-T12
  private int cheDoCoCau; // 0 = Danh mục, 1 = Dòng SP
  private boolean dangCapNhatNhom;
  /** Tăng mỗi lần tải; kết quả của lần tải cũ hơn bị bỏ qua để không ghi đè kỳ mới chọn. */
  private int maYeuCau;

  private final DtaqButton exportButton = DtaqButton.secondary("Xuất Excel", "download");
  private final List<DtaqButton> presetButtons = new java.util.ArrayList<>();
  private final KyBaoCaoFilter kyFilter = new KyBaoCaoFilter(kyBaoCao.tuNgay(), kyBaoCao.denNgay());
  private final JPanel alertBanner;
  private final JLabel alertCountLabel = new JLabel();

  private final KpiCard kpiRevenue = new KpiCard("Tổng tiền thanh toán", "—", null)
      .withIcon("trending-up", DtaqColors.CHART_1);
  private final KpiCard kpiPretax = new KpiCard("Doanh thu trước thuế", "—", CAPTION_PRETAX)
      .withIcon("banknote", DtaqColors.CHART_3);
  private final KpiCard kpiTax = new KpiCard("Tổng tiền thuế phát sinh", "—", CAPTION_TAX)
      .withIcon("badge-percent", DtaqColors.CHART_4);
  private final KpiCard kpiOrders = new KpiCard("Hóa đơn bán lẻ thành công", "—", null)
      .withIcon("receipt-text", DtaqColors.CHART_5);

  private final JLabel barTitle = new JLabel(GRANULARITY_TITLES[0]);
  private final JLabel barSubtitle = new JLabel();
  private final SegmentedControl granularitySegment =
      new SegmentedControl(new String[] {"Ngày", "Tuần", "Tháng", "Năm"}, 0);
  private final BarChartPanel barChart = new BarChartPanel();

  private final JLabel multiYearTitle = new JLabel("So sánh cùng kỳ qua 5 năm");
  private final JLabel multiYearSubtitle = new JLabel("Doanh thu trước thuế (triệu đồng)");
  private final JPanel mocBar = new JPanel(new MigLayout("fillx, insets 0", "[]8[210!]12[0:pref,grow]", "[center]"));
  private final JComboBox<MocSoSanh> mocCombo = new JComboBox<>(MocSoSanh.values());
  private final JLabel mocHint = new JLabel("Đặt 5 năm sát cạnh nhau để so sánh trực tiếp");
  private final MultiYearChartPanel multiYearChart = new MultiYearChartPanel();

  private final JLabel donutSubtitle = new JLabel();
  private final DonutChartPanel donutChart = new DonutChartPanel();

  private final JLabel financeSubtitle = new JLabel();
  private final JPanel financeRows = new JPanel(new MigLayout("fillx, insets 0, gapy 8", "[0:pref,grow]12[]", "[]"));

  private Consumer<PageId> onNavigateListener;
  private BiConsumer<LocalDate, LocalDate> onPeriodChangeListener;
  private Consumer<Integer> onGranularityChangeListener;

  public RevenueStatisticsPage() {
    this(null);
  }

  public RevenueStatisticsPage(ThongKeDoanhThuController controller) {
    this.controller = controller;
    view = new JPanel(new MigLayout(
        "fillx, insets " + DtaqSpacing.PAGE_PADDING,
        "[grow]",
        "[]" + DtaqSpacing.SECTION_GAP + "[]" + DtaqSpacing.SECTION_GAP + "[]"
            + DtaqSpacing.SECTION_GAP + "[]" + DtaqSpacing.SECTION_GAP + "[]"
            + DtaqSpacing.SECTION_GAP + "[]" + DtaqSpacing.SECTION_GAP + "[]"));
    view.setBackground(DtaqColors.BG_APP);

    PageHeader header = new PageHeader("Thống kê doanh thu", null);
    exportButton.setShortcutKey("Ctrl+E");
    exportButton.setEnabled(false);
    exportButton.setToolTipText(controller == null ? NOT_CONNECTED_TIP : null);
    exportButton.addActionListener(e -> exportReport());
    header.setTrailing(exportButton);
    view.add(header, "growx, wrap");

    alertBanner = buildAlertBanner();
    alertBanner.setVisible(false);
    view.add(alertBanner, "growx, hidemode 3, wrap");

    view.add(buildFilterCard(), "growx, wrap");

    JPanel kpiRow = new JPanel(new MigLayout(
        "fillx, insets 0",
        "[grow,fill]" + DtaqSpacing.KPI_GAP_COMPACT + "[grow,fill]" + DtaqSpacing.KPI_GAP_COMPACT
            + "[grow,fill]" + DtaqSpacing.KPI_GAP_COMPACT + "[grow,fill]", "[]"));
    kpiRow.setOpaque(false);
    Responsive.grid(kpiRow, 220, 4);
    kpiRow.add(kpiRevenue);
    kpiRow.add(kpiPretax);
    kpiRow.add(kpiTax);
    kpiRow.add(kpiOrders);
    view.add(kpiRow, "growx, wrap");

    view.add(buildBarCard(), "growx, wrap");
    view.add(buildMultiYearCard(), "growx, wrap");

    JPanel bottomRow = new JPanel(new MigLayout(
        "fillx, insets 0, gapx 16", "[grow 55,fill][grow 45,fill]", "[fill]"));
    bottomRow.setOpaque(false);
    Responsive.grid(bottomRow, 440, 2);
    bottomRow.add(buildDonutCard(), "growy");
    bottomRow.add(buildFinanceCard(), "growy");
    view.add(bottomRow, "growx");

    renderFinanceEmpty();
    if (controller != null) {
      setPeriod(kyBaoCao.tuNgay(), kyBaoCao.denNgay());
      setOnPeriodChange((from, to) -> {
        kyBaoCao = new DateRange(from, to);
        taiBaoCao();
      });
      setOnGranularityChange(index -> {
        nhomThoiGian = index;
        taiBaoCao();
      });
    } else {
      kyFilter.setEnabled(false);
    }
  }

  private Card buildFilterCard() {
    Card card = Card.compact();

    JPanel presetRow = new JPanel(new MigLayout("insets 0, gapx 6, gapy 6", "", "[center]"));
    presetRow.setOpaque(false);
    JLabel quickLabel = new JLabel("Chọn nhanh:");
    quickLabel.setFont(DtaqFonts.LABEL);
    quickLabel.setForeground(DtaqColors.TEXT_MUTED);
    presetRow.add(quickLabel, "gapright 4");

    addPreset(presetRow, "Hôm nay", 0, () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay, homNay);
    });
    addPreset(presetRow, "7 ngày", 0, () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay.minusDays(6), homNay);
    });
    addPreset(presetRow, "Tháng này", 0, () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay.withDayOfMonth(1), homNay);
    });
    addPreset(presetRow, "Tháng trước", 0, () -> {
      LocalDate dauThangTruoc = LocalDate.now().minusMonths(1).withDayOfMonth(1);
      return new DateRange(dauThangTruoc, dauThangTruoc.withDayOfMonth(dauThangTruoc.lengthOfMonth()));
    });
    addPreset(presetRow, "Quý này", 1, () -> {
      LocalDate homNay = LocalDate.now();
      int thangDauQuy = ((homNay.getMonthValue() - 1) / 3) * 3 + 1;
      return new DateRange(LocalDate.of(homNay.getYear(), thangDauQuy, 1), homNay);
    });
    addPreset(presetRow, "Năm nay", 2, () -> {
      LocalDate homNay = LocalDate.now();
      return new DateRange(homNay.withDayOfYear(1), homNay);
    });

    card.add(presetRow, "growx, wrap");

    kyFilter.setOnApply(range -> {
      setPeriod(range.tuNgay(), range.denNgay());
      if (onPeriodChangeListener != null) {
        onPeriodChangeListener.accept(range.tuNgay(), range.denNgay());
      }
    });
    card.add(kyFilter, "growx");
    return card;
  }

  private void addPreset(JPanel row, String nhan, int nhomGoiY, Supplier<DateRange> kySupplier) {
    DtaqButton nut = DtaqButton.secondarySmall(nhan);
    nut.setEnabled(controller != null);
    nut.addActionListener(e -> {
      DateRange ky = kySupplier.get();
      chonNhomImLang(nhomGoiY);
      kyFilter.setDateRange(ky.tuNgay(), ky.denNgay());
      kyFilter.apply();
    });
    presetButtons.add(nut);
    row.add(nut);
  }

  private void chonNhomImLang(int index) {
    if (index == nhomThoiGian) {
      return;
    }
    dangCapNhatNhom = true;
    try {
      nhomThoiGian = index;
      barTitle.setText(GRANULARITY_TITLES[index]);
      granularitySegment.select(index);
    } finally {
      dangCapNhatNhom = false;
    }
  }

  private Card buildBarCard() {
    Card card = Card.standard();
    JPanel barHeader = new JPanel(new MigLayout("fillx, insets 0", "[0:pref,grow]12[]", "[]"));
    barHeader.setOpaque(false);

    JPanel titleBlock = new JPanel(new MigLayout("fillx, insets 0, gapy 2", "[0:pref,grow]", "[]"));
    titleBlock.setOpaque(false);
    barTitle.setFont(DtaqFonts.CARD_TITLE);
    barTitle.setForeground(DtaqColors.TEXT);
    titleBlock.add(barTitle, "growx, wmin 0, wrap");
    barSubtitle.setFont(DtaqFonts.BODY_13);
    barSubtitle.setForeground(DtaqColors.TEXT_MUTED);
    titleBlock.add(barSubtitle, "growx, wmin 0");
    barHeader.add(titleBlock, "growx, aligny center");

    granularitySegment.setOnSelectionChange(index -> {
      barTitle.setText(GRANULARITY_TITLES[index]);
      if (!dangCapNhatNhom && onGranularityChangeListener != null) {
        onGranularityChangeListener.accept(index);
      }
    });
    barHeader.add(granularitySegment, "align right, aligny center");
    card.add(barHeader, "growx, wrap");

    card.setBody(barChart);
    return card;
  }

  private Card buildMultiYearCard() {
    Card card = Card.standard();

    JPanel header = new JPanel(new MigLayout("fillx, insets 0", "[0:pref,grow]12[]", "[]"));
    header.setOpaque(false);
    JPanel titleBlock = new JPanel(new MigLayout("fillx, insets 0, gapy 2", "[0:pref,grow]", "[]"));
    titleBlock.setOpaque(false);
    multiYearTitle.setFont(DtaqFonts.CARD_TITLE);
    multiYearTitle.setForeground(DtaqColors.TEXT);
    titleBlock.add(multiYearTitle, "growx, wmin 0, wrap");
    multiYearSubtitle.setFont(DtaqFonts.BODY_13);
    multiYearSubtitle.setForeground(DtaqColors.TEXT_MUTED);
    titleBlock.add(multiYearSubtitle, "growx, wmin 0");
    header.add(titleBlock, "growx, aligny center");

    SegmentedControl modeSegment = new SegmentedControl(new String[] {"Cùng kỳ 5 năm", "Mùa vụ T1–T12"}, 0);
    modeSegment.setOnSelectionChange(index -> {
      cheDoNhieuNam = index;
      mocBar.setVisible(index == 0);
      capNhatBieuDoNhieuNam();
      card.revalidate();
    });
    header.add(modeSegment, "align right, aligny center");
    card.add(header, "growx, wrap");

    mocBar.setOpaque(false);
    JLabel mocLbl = new JLabel("Mốc đối chiếu:");
    mocLbl.setFont(DtaqFonts.LABEL);
    mocLbl.setForeground(DtaqColors.TEXT_MUTED);
    mocBar.add(mocLbl);

    mocCombo.setFont(DtaqFonts.BODY_13);
    mocCombo.setSelectedItem(MocSoSanh.KY_DANG_CHON);
    mocCombo.addActionListener(e -> capNhatBieuDoNhieuNam());
    mocBar.add(mocCombo, "growx");

    mocHint.setFont(DtaqFonts.CAPTION);
    mocHint.setForeground(DtaqColors.TEXT_SUBTLE);
    mocBar.add(mocHint, "growx, wmin 0");
    card.add(mocBar, "growx, hidemode 3, wrap");

    card.setBody(multiYearChart);
    return card;
  }

  private Card buildDonutCard() {
    donutChart.setTieuDeTong("Trước thuế");

    Card card = Card.standard();
    JPanel header = new JPanel(new MigLayout("fillx, insets 0", "[0:pref,grow]12[]", "[]"));
    header.setOpaque(false);

    JPanel titleBlock = new JPanel(new MigLayout("fillx, insets 0, gapy 2", "[0:pref,grow]", "[]"));
    titleBlock.setOpaque(false);
    JLabel title = new JLabel("Cơ cấu doanh thu");
    title.setFont(DtaqFonts.CARD_TITLE);
    title.setForeground(DtaqColors.TEXT);
    titleBlock.add(title, "growx, wmin 0, wrap");
    donutSubtitle.setFont(DtaqFonts.BODY_13);
    donutSubtitle.setForeground(DtaqColors.TEXT_MUTED);
    titleBlock.add(donutSubtitle, "growx, wmin 0");
    header.add(titleBlock, "growx, aligny center");

    SegmentedControl modeSegment = new SegmentedControl(new String[] {"Danh mục", "Dòng SP"}, 0);
    modeSegment.setOnSelectionChange(index -> {
      cheDoCoCau = index;
      capNhatDonut();
    });
    header.add(modeSegment, "align right, aligny center");
    card.add(header, "growx, wrap");

    card.setBody(donutChart);
    return card;
  }

  private Card buildFinanceCard() {
    financeSubtitle.setFont(DtaqFonts.BODY_13);
    financeSubtitle.setForeground(DtaqColors.TEXT_MUTED);
    Card card = Card.section("Đối chiếu tài chính", null, financeSubtitle);
    financeRows.setOpaque(false);
    card.setBody(financeRows);
    return card;
  }

  private JPanel buildAlertBanner() {
    JPanel banner = new JPanel(new MigLayout("fillx, insets 12 16 12 16", "[]12[grow][]", "[center]"));
    banner.setOpaque(true);
    banner.setBackground(DtaqColors.DANGER_SOFT_2);
    banner.putClientProperty(FlatClientProperties.STYLE, "arc: 16");
    banner.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

    banner.add(Tile.icon("alert-circle", 20, DtaqColors.DANGER_STRONG, DtaqColors.DANGER_SOFT, 36,
        DtaqSpacing.RADIUS_CARD_SM));

    JPanel textBlock = new JPanel(new MigLayout("insets 0, gapy 2", "[]", "[]"));
    textBlock.setOpaque(false);
    JLabel title = new JLabel("Yêu cầu đổi/trả chờ phê duyệt");
    title.setFont(DtaqFonts.BUTTON);
    title.setForeground(DtaqColors.DANGER_STRONG);
    textBlock.add(title, "wrap");
    alertCountLabel.setFont(DtaqFonts.CAPTION);
    alertCountLabel.setForeground(DtaqColors.DANGER);
    textBlock.add(alertCountLabel);
    banner.add(textBlock, "growx");

    JLabel link = new JLabel("Bấm vào để xem chi tiết",
        DtaqIcons.icon("chevron-right", 14, DtaqColors.DANGER_STRONG), JLabel.LEFT);
    link.setHorizontalTextPosition(JLabel.LEFT);
    link.setFont(DtaqFonts.ITALIC_HINT);
    link.setForeground(DtaqColors.DANGER_STRONG);
    banner.add(link, "align right");

    banner.addMouseListener(new MouseAdapter() {
      @Override
      public void mouseClicked(MouseEvent e) {
        if (onNavigateListener != null) {
          onNavigateListener.accept(PageId.MANAGER_HOME);
        }
      }
    });
    return banner;
  }

  // ---------------------------------------------------------------- tải dữ liệu

  /** Tải báo cáo cho kỳ và mức gộp thời gian đang chọn; không chặn EDT. */
  private void taiBaoCao() {
    DateRange ky = kyBaoCao;
    int nhom = nhomThoiGian;
    int yeuCau = ++maYeuCau;
    showLoading();
    exportButton.setEnabled(false);
    new SwingWorker<ThongKeDoanhThuController.BaoCao, Void>() {
      @Override
      protected ThongKeDoanhThuController.BaoCao doInBackground() {
        return controller.xem(ky, nhom);
      }

      @Override
      protected void done() {
        if (yeuCau != maYeuCau) {
          return;
        }
        try {
          ThongKeDoanhThuController.BaoCao ketQua = get();
          baoCao = ketQua;
          boolean rong = ketQua.dongExcel().isEmpty(); // 6.a: không có giao dịch phù hợp
          barChart.setEmptyText(rong ? KHONG_PHAT_SINH : "Chưa có dữ liệu thống kê");
          donutChart.setEmptyText(rong ? KHONG_PHAT_SINH : "Chưa có dữ liệu");
          renderSummary(ketQua.kpi());
          apDungChiTietKpi(ketQua.taiChinh());
          renderDailyRevenue(ketQua.doanhThuTheoThoiGian());
          capNhatBieuDoNhieuNam();
          capNhatDonut();
          renderFinance(ketQua.taiChinh());
          exportButton.setEnabled(!rong);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          hienLoiTaiBaoCao("Không thể tải dữ liệu thống kê doanh thu.");
        } catch (ExecutionException e) {
          if (e.getCause() instanceof SecurityException) {
            hienLoiTaiBaoCao("Chỉ Quản lý được xem thống kê doanh thu");
          } else {
            hienLoiTaiBaoCao("Không thể tải dữ liệu thống kê doanh thu.");
          }
        } catch (SecurityException e) {
          hienLoiTaiBaoCao("Chỉ Quản lý được xem thống kê doanh thu");
        }
      }
    }.execute();
  }

  /** Xóa số liệu cũ để không hiển thị nhầm báo cáo của kỳ trước khi tải thất bại. */
  private void hienLoiTaiBaoCao(String thongBao) {
    baoCao = null;
    renderSummary(null);
    renderDailyRevenue(null);
    renderTopProductLines(null);
    multiYearChart.setYearComparison(List.of());
    renderFinanceEmpty();
    exportButton.setEnabled(false);
    showError(thongBao);
  }

  private void capNhatBieuDoNhieuNam() {
    if (baoCao == null || baoCao.soSanhNhieuNam() == null) {
      multiYearChart.setYearComparison(List.of());
      return;
    }
    var nhieuNam = baoCao.soSanhNhieuNam();
    int namCuoi = nhieuNam.namMucTieu();
    int namDau = namCuoi - (ThongKeDoanhThuController.SO_NAM_SO_SANH - 1);
    if (cheDoNhieuNam == 0) {
      MocSoSanh moc = (MocSoSanh) mocCombo.getSelectedItem();
      if (moc == null) {
        moc = MocSoSanh.KY_DANG_CHON;
      }
      multiYearTitle.setText("So sánh " + tenMocNgan(moc, nhieuNam) + " qua 5 năm");
      multiYearSubtitle.setText("Doanh thu trước thuế (triệu đồng) • " + namDau + "–" + namCuoi);
      multiYearChart.setYearComparison(nhieuNam.cotTheoMoc(moc));
    } else {
      multiYearTitle.setText("Xu hướng mùa vụ 12 tháng qua các năm");
      multiYearSubtitle.setText("Chồng các năm trên trục T1–T12 (" + namDau + "–" + namCuoi
          + ") • rê chuột vào từng tháng để so sánh");
      multiYearChart.setSeasonalSeries(nhieuNam.chuoiMuaVu());
    }
  }

  private static String tenMocNgan(MocSoSanh moc, ThongKeDoanhThuController.SoSanhNhieuNam nhieuNam) {
    if (moc == MocSoSanh.KY_DANG_CHON) {
      return nhieuNam.kyVuotMotNam() ? "cả năm" : "cùng kỳ";
    }
    if (moc == MocSoSanh.CA_NAM) {
      return "cả năm";
    }
    return moc.toString().toLowerCase(VI);
  }

  private void capNhatDonut() {
    String kyText = formatPeriodLabel(kyBaoCao.tuNgay(), kyBaoCao.denNgay());
    if (cheDoCoCau == 0) {
      donutSubtitle.setText("Theo danh mục • " + kyText);
      donutChart.setData(baoCao == null ? List.of() : baoCao.coCauTheoDanhMuc());
    } else {
      donutSubtitle.setText("Top 5 dòng sản phẩm • " + kyText);
      donutChart.setData(baoCao == null ? List.of() : baoCao.topDongSanPham());
    }
  }

  private void apDungChiTietKpi(ChiTietTaiChinh tc) {
    if (tc == null) {
      return;
    }
    if (tc.bienDongThanhToanKyTruoc() == null) {
      kpiRevenue.setCaption(tc.tongThanhToan().signum() > 0 ? "Kỳ trước chưa phát sinh" : "Không có phát sinh trong kỳ");
    }
    if (tc.bienDongTruocThueKyTruoc() != null) {
      kpiPretax.setTrend(
          ThongKeDoanhThuController.xuHuongTu(tc.bienDongTruocThueKyTruoc()),
          ThongKeDoanhThuController.moTaBienDong(tc.bienDongTruocThueKyTruoc(), "so với kỳ trước"));
    } else {
      kpiPretax.setCaption(CAPTION_PRETAX);
    }
    if (tc.tyLeThueThucTe() != null) {
      kpiTax.setCaption(ThongKeDoanhThuController.dinhDangPhanTram(tc.tyLeThueThucTe())
          + " trên doanh thu trước thuế");
    } else {
      kpiTax.setCaption(CAPTION_TAX);
    }
    int tongPhieu = tc.soPhieuTra() + tc.soPhieuDoi();
    if (tc.soHoaDon() > 0) {
      kpiOrders.setCaption("TB " + formatCompactMoney(tc.trungBinhHoaDon()) + "/đơn • "
          + tongPhieu + " đổi/trả");
    } else {
      kpiOrders.setCaption(tongPhieu + " phiếu đổi/trả trong kỳ");
    }
  }

  private void renderFinanceEmpty() {
    financeRows.removeAll();
    JLabel empty = new JLabel("Chưa có số liệu đối chiếu");
    empty.setFont(DtaqFonts.BODY_13);
    empty.setForeground(DtaqColors.TEXT_MUTED);
    financeRows.add(empty, "growx, wrap");
    financeRows.revalidate();
    financeRows.repaint();
  }

  private void renderFinance(ChiTietTaiChinh tc) {
    financeRows.removeAll();
    if (tc == null) {
      renderFinanceEmpty();
      return;
    }
    financeSubtitle.setText(formatPeriodLabel(tc.kyHienTai().tuNgay(), tc.kyHienTai().denNgay()));

    addFinanceRow("Doanh thu bán hàng (trước thuế)", TienUtil.dinhDang(tc.doanhThuBanTruocThue()),
        DtaqColors.TEXT, false);

    String nhanTra = "Giảm trừ trả hàng (" + tc.soPhieuTra() + " phiếu)";
    String giaTriTra = tc.giamTruHoanTra().signum() > 0
        ? "-" + TienUtil.dinhDang(tc.giamTruHoanTra())
            + (tc.tyLeHoanTra() != null ? " (" + ThongKeDoanhThuController.dinhDangPhanTram(tc.tyLeHoanTra()) + ")" : "")
        : "0 VND";
    Color mauTra = (tc.tyLeHoanTra() != null && tc.tyLeHoanTra().compareTo(BigDecimal.TEN) >= 0)
        ? DtaqColors.DANGER : DtaqColors.TEXT_MUTED;
    addFinanceRow(nhanTra, giaTriTra, mauTra, false);

    addFinanceRow("Doanh thu thực trước thuế", TienUtil.dinhDang(tc.doanhThuThucTruocThue()),
        DtaqColors.TEXT, true);

    addFinanceRow("Thuế VAT phát sinh", TienUtil.dinhDang(tc.thueVat()), DtaqColors.TEXT_MUTED, false);

    addFinanceRow("Tổng tiền thanh toán", TienUtil.dinhDang(tc.tongThanhToan()),
        DtaqColors.PRIMARY_STRONG, true);

    JSeparator sep = new JSeparator();
    sep.setForeground(DtaqColors.BORDER);
    sep.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
    financeRows.add(sep, "spanx 2, growx, wrap");

    String kyTruocLabel = "So kỳ trước (" + formatPeriodShort(tc.kyTruoc()) + ")";
    addDeltaRow(kyTruocLabel, tc.bienDongTruocThueKyTruoc(), tc.truocThueKyTruoc());

    String namTruocLabel = "So cùng kỳ " + tc.cungKyNamTruoc().denNgay().getYear();
    addDeltaRow(namTruocLabel, tc.bienDongTruocThueNamTruoc(), tc.truocThueNamTruoc());

    addFinanceRow("Trung bình / hóa đơn (" + tc.soHoaDon() + " đơn)",
        TienUtil.dinhDang(tc.trungBinhHoaDon()), DtaqColors.TEXT, false);

    String danDauVal = tc.danhMucDanDau() == null ? "—"
        : tc.danhMucDanDau() + " (" + ThongKeDoanhThuController.dinhDangPhanTram(tc.tyTrongDanhMucDanDau()) + ")";
    addFinanceRow("Danh mục đóng góp lớn nhất", danDauVal, DtaqColors.TEXT, false);

    financeRows.revalidate();
    financeRows.repaint();
  }

  private void addFinanceRow(String label, String value, Color valueColor, boolean highlight) {
    JLabel left = new JLabel(label);
    left.setFont(highlight ? DtaqFonts.BODY_13_MEDIUM : DtaqFonts.BODY_13);
    left.setForeground(highlight ? DtaqColors.TEXT : DtaqColors.TEXT_MUTED);
    financeRows.add(left, "growx, wmin 0");

    JLabel right = new JLabel(value);
    right.setFont(highlight ? DtaqFonts.MONEY_TABLE : DtaqFonts.NUMERIC_13);
    right.setForeground(valueColor);
    financeRows.add(right, "align right, wrap");
  }

  private void addDeltaRow(String label, BigDecimal bienDong, BigDecimal giaTriGoc) {
    String text;
    Color color;
    if (bienDong == null) {
      text = "Chưa có dữ liệu";
      color = DtaqColors.TEXT_SUBTLE;
    } else {
      text = ThongKeDoanhThuController.dinhDangPhanTramCoDau(bienDong)
          + " (" + formatCompactMoney(giaTriGoc) + ")";
      color = bienDong.signum() > 0 ? DtaqColors.SUCCESS
          : bienDong.signum() < 0 ? DtaqColors.DANGER : DtaqColors.TEXT_MUTED;
    }
    JLabel left = new JLabel(label);
    left.setFont(DtaqFonts.BODY_13);
    left.setForeground(DtaqColors.TEXT_MUTED);
    financeRows.add(left, "growx, wmin 0");

    JLabel right = new JLabel(text);
    right.setFont(DtaqFonts.MONEY_TABLE);
    right.setForeground(color);
    if (giaTriGoc != null && giaTriGoc.signum() != 0) {
      right.setToolTipText("Mốc đối chiếu: " + TienUtil.dinhDang(giaTriGoc));
    }
    financeRows.add(right, "align right, wrap");
  }

  private void exportReport() {
    ThongKeDoanhThuController.BaoCao hienThi = baoCao;
    if (controller == null || hienThi == null) {
      return;
    }
    JFileChooser chooser = ExcelFileChoosers.taoHopThoaiXuat(
        "Xuất báo cáo thống kê doanh thu", null);
    if (chooser.showSaveDialog(view) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    File selected = chooser.getSelectedFile();
    File target = selected.getName().toLowerCase().endsWith(".xlsx") ? selected
        : new File(selected.getParentFile(), selected.getName() + ".xlsx");
    exportButton.setEnabled(false);
    new SwingWorker<Void, Void>() {
      @Override
      protected Void doInBackground() {
        controller.xuatExcel(target, hienThi);
        return null;
      }

      @Override
      protected void done() {
        exportButton.setEnabled(baoCao != null);
        try {
          get();
          JOptionPane.showMessageDialog(view, "Xuất báo cáo Excel thành công", "Xuất báo cáo",
              JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception e) {
          JOptionPane.showMessageDialog(view,
              "Không thể ghi tệp Excel. Báo cáo vẫn được giữ trên màn hình.", "Xuất báo cáo",
              JOptionPane.ERROR_MESSAGE);
        }
      }
    }.execute();
  }

  // ---------------------------------------------------------------- public API

  /** Đặt kỳ báo cáo đang hiển thị (ô lọc ngày và phụ đề các thẻ biểu đồ). */
  public void setPeriod(LocalDate from, LocalDate to) {
    kyFilter.setDateRange(from, to);
    if (from == null || to == null) {
      barSubtitle.setText("");
      donutSubtitle.setText("");
      financeSubtitle.setText("");
      return;
    }
    if (!from.isAfter(to)) {
      kyBaoCao = new DateRange(from, to);
    }
    String text = formatPeriodLabel(from, to);
    barSubtitle.setText("Kỳ " + text + " • Doanh thu trước thuế (triệu đồng)");
    donutSubtitle.setText((cheDoCoCau == 0 ? "Theo danh mục • " : "Top 5 dòng sản phẩm • ") + text);
    financeSubtitle.setText(text);
  }

  /** Hiển thị 4 chỉ tiêu tổng hợp; {@code null} đưa về trạng thái rỗng. */
  public void renderSummary(RevenueSummary summary) {
    kpiPretax.setCaption(CAPTION_PRETAX);
    kpiTax.setCaption(CAPTION_TAX);
    if (summary == null) {
      kpiRevenue.setValue(null);
      kpiRevenue.setCaption("");
      kpiPretax.setValue(null);
      kpiTax.setValue(null);
      kpiOrders.setValue(null);
      kpiOrders.setCaption("");
      return;
    }
    kpiRevenue.setValue(MoneyFormat.format(summary.tongDoanhThu()));
    if (summary.soVoiKyTruoc() != null && summary.xuHuong() != null) {
      kpiRevenue.setTrend(summary.xuHuong(), summary.soVoiKyTruoc());
    } else {
      kpiRevenue.setCaption("");
    }
    kpiPretax.setValue(MoneyFormat.format(summary.tongTruocThue()));
    kpiTax.setValue(MoneyFormat.format(summary.tongThue()));
    kpiOrders.setValue(String.valueOf(summary.soHoaDon()));
    kpiOrders.setCaption(summary.soPhieuDoiTra() + " phiếu đổi/trả trong kỳ");
  }

  public void renderDailyRevenue(List<BarChartPanel.BarPoint> points) {
    barChart.setData(points);
  }

  public void renderTopProductLines(List<DonutChartPanel.DonutSlice> slices) {
    donutChart.setData(slices);
  }

  /** Số phiếu đổi/trả đang chờ duyệt; banner chỉ hiện khi lớn hơn 0. */
  public void setPendingReturnCount(int count) {
    alertBanner.setVisible(count > 0);
    alertCountLabel.setText("Hiện có " + count + " yêu cầu đổi/trả đang chờ quản lý xử lý.");
    view.revalidate();
  }

  public void showLoading() {
    kpiRevenue.setLoading();
    kpiPretax.setLoading();
    kpiTax.setLoading();
    kpiOrders.setLoading();
  }

  public void showError(String message) {
    ConfirmDialog.info(view, "Không thể tải thống kê",
        message == null || message.isBlank() ? "Không thể tải dữ liệu thống kê." : message, null);
  }

  public void setOnNavigate(Consumer<PageId> listener) {
    this.onNavigateListener = listener;
  }

  /** Nhận kỳ báo cáo mới (từ ngày, đến ngày) khi người dùng áp dụng bộ lọc. */
  public void setOnPeriodChange(BiConsumer<LocalDate, LocalDate> listener) {
    this.onPeriodChangeListener = listener;
    boolean enabled = listener != null;
    kyFilter.setEnabled(enabled);
    presetButtons.forEach(btn -> btn.setEnabled(enabled));
  }

  /** Nhận chỉ số phân đoạn Ngày/Tuần/Tháng/Năm (0, 1, 2, 3). */
  public void setOnGranularityChange(Consumer<Integer> listener) {
    this.onGranularityChangeListener = listener;
  }

  static String formatPeriodLabel(LocalDate from, LocalDate to) {
    if (from == null || to == null) {
      return "";
    }
    if (from.equals(to)) {
      return DateFormats.formatDate(from);
    }
    if (from.getYear() == to.getYear()) {
      return DateFormats.formatDayMonth(from) + " – " + DateFormats.formatDate(to);
    }
    return DateFormats.formatDate(from) + " – " + DateFormats.formatDate(to);
  }

  private static String formatPeriodShort(DateRange range) {
    if (range.tuNgay().getYear() == range.denNgay().getYear()) {
      return DateFormats.formatDayMonth(range.tuNgay()) + "–" + DateFormats.formatDayMonth(range.denNgay());
    }
    return DateFormats.formatDate(range.tuNgay()) + "–" + DateFormats.formatDate(range.denNgay());
  }

  private static String formatCompactMoney(BigDecimal amount) {
    if (amount == null) {
      return "0 đ";
    }
    long abs = Math.abs(amount.longValue());
    String sign = amount.signum() < 0 ? "-" : "";
    if (abs >= 1_000_000_000L) {
      return sign + trimDecimal(String.format(VI, "%.2f", abs / 1_000_000_000.0)) + " tỷ";
    }
    if (abs >= 1_000_000L) {
      return sign + trimDecimal(String.format(VI, "%.1f", abs / 1_000_000.0)) + " tr";
    }
    return MoneyFormat.format(amount) + " đ";
  }

  private static String trimDecimal(String formatted) {
    int comma = formatted.indexOf(',');
    if (comma < 0) {
      return formatted;
    }
    int end = formatted.length();
    while (end > comma + 1 && formatted.charAt(end - 1) == '0') {
      end--;
    }
    return end == comma + 1 ? formatted.substring(0, comma) : formatted.substring(0, end);
  }

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bind(inputMap, actionMap, Shortcuts.REFRESH, "refreshRevenueStats", () -> {
      if (controller != null) {
        taiBaoCao();
      }
    });
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.EXPORT, "exportRevenueStats", exportButton);
  }

  @Override
  public void onShow() {
    if (controller != null) {
      taiBaoCao();
    }
  }

  @Override
  public void onHide() {
    maYeuCau++;
  }

  @Override
  public PageId id() {
    return PageId.REVENUE_STATS;
  }

  @Override
  public String title() {
    return "Thống kê doanh thu";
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
