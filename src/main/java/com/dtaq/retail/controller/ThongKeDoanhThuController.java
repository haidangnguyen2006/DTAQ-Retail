package com.dtaq.retail.controller;

import com.dtaq.retail.dao.HoaDonDao;
import com.dtaq.retail.dao.ThongKeDoanhThuDao;
import com.dtaq.retail.dao.ThongKeDoanhThuDao.DongDoanhThu;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.ui.component.BarChartPanel;
import com.dtaq.retail.ui.component.DonutChartPanel;
import com.dtaq.retail.ui.format.DateFormats;
import com.dtaq.retail.ui.page.report.RevenueStatisticsPage.RevenueSummary;
import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.util.DateRange;
import com.dtaq.retail.util.ExcelExporter;
import java.io.File;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** Điều phối thống kê doanh thu UC017 từ snapshot hóa đơn và phiếu trả. */
public final class ThongKeDoanhThuController {
  private static final List<String> COT_EXCEL = List.of("Ngày", "Dòng sản phẩm", "Tiền hàng trước thuế (VND)", "Thuế (VND)", "Tổng thanh toán (VND)");
  private static final DateTimeFormatter THANG_NAM = DateTimeFormatter.ofPattern("MM/yyyy");
  private final ThongKeDoanhThuDao doanhThuDao;
  private final HoaDonDao hoaDonDao;

  public ThongKeDoanhThuController(ThongKeDoanhThuDao doanhThuDao, HoaDonDao hoaDonDao) {
    this.doanhThuDao = Objects.requireNonNull(doanhThuDao, "doanhThuDao");
    this.hoaDonDao = Objects.requireNonNull(hoaDonDao, "hoaDonDao");
  }

  public BaoCao xem(DateRange ky, int nhomThoiGian) {
    yeuCauQuanLy();
    Objects.requireNonNull(ky, "ky");
    if (nhomThoiGian < 0 || nhomThoiGian > 2) throw new IllegalArgumentException("Nhóm thời gian không hợp lệ");
    List<DongDoanhThu> ban = doanhThuDao.doanhThu(ky.tuNgay(), ky.denNgay());
    List<DongDoanhThu> tra = doanhThuDao.dieuChinh(ky.tuNgay(), ky.denNgay());
    List<DongDoanhThu> tatCa = new ArrayList<>(ban);
    tatCa.addAll(tra);
    BigDecimal truocThue = tong(tatCa, false);
    BigDecimal thue = tong(tatCa, true);
    Set<String> maPhieu = tra.stream().map(DongDoanhThu::maPhieu).collect(Collectors.toSet());
    List<BarChartPanel.BarPoint> cot = taoBieuDo(ky, nhomThoiGian, tatCa);
    Map<String, BigDecimal> theoDong = tatCa.stream().collect(Collectors.groupingBy(
        DongDoanhThu::maDongSP, LinkedHashMap::new,
        Collectors.mapping(DongDoanhThu::truocThue,
            Collectors.reducing(BigDecimal.ZERO, BigDecimal::add))));
    Map<String, String> tenDong = new LinkedHashMap<>();
    tatCa.forEach(r -> tenDong.putIfAbsent(r.maDongSP(), r.tenDongSP()));
    java.awt.Color[] mau = {DtaqColors.CHART_1, DtaqColors.CHART_2, DtaqColors.CHART_3,
        DtaqColors.CHART_4, DtaqColors.CHART_5};
    List<Map.Entry<String, BigDecimal>> top = theoDong.entrySet().stream()
        .filter(e -> e.getValue().signum() > 0)
        .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
        .limit(mau.length)
        .toList();
    List<DonutChartPanel.DonutSlice> donut = new ArrayList<>();
    for (int i = 0; i < top.size(); i++) {
      donut.add(new DonutChartPanel.DonutSlice(
          tenDong.get(top.get(i).getKey()), top.get(i).getValue().longValueExact(), mau[i]));
    }
    long soHoaDon = hoaDonDao.findDaThanhToanTrongKy(ky.tuNgay(), ky.denNgay()).size();
    RevenueSummary kpi = new RevenueSummary(truocThue.add(thue).longValueExact(),
        truocThue.longValueExact(), thue.longValueExact(),
        Math.toIntExact(soHoaDon), maPhieu.size(), null, null);
    List<DongDoanhThu> dongExcel = tatCa.stream()
        .filter(r -> r.maPhieu() == null || !r.maPhieu().startsWith("PD-")
            || r.truocThue().signum() != 0 || r.thue().signum() != 0)
        .toList();
    return new BaoCao(kpi, cot, donut, dongExcel);
  }

  private static BigDecimal tong(List<DongDoanhThu> rows, boolean laThue) {
    return rows.stream().map(r -> laThue ? r.thue() : r.truocThue()).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static List<BarChartPanel.BarPoint> taoBieuDo(DateRange ky, int nhom, List<DongDoanhThu> rows) {
    UnaryOperator<LocalDate> mocNhom = switch (nhom) {
      case 1 -> ngay -> ngay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      case 2 -> ngay -> ngay.withDayOfMonth(1);
      default -> UnaryOperator.identity();
    };
    ChronoUnit buoc = switch (nhom) {
      case 1 -> ChronoUnit.WEEKS;
      case 2 -> ChronoUnit.MONTHS;
      default -> ChronoUnit.DAYS;
    };
    Map<LocalDate, BigDecimal> gop = new TreeMap<>();
    // Kỳ dài chỉ hiển thị các mốc có dữ liệu để tránh dựng hàng triệu cột trống.
    if (!rows.isEmpty() && ChronoUnit.DAYS.between(ky.tuNgay(), ky.denNgay()) <= 3660) {
      LocalDate cuoi = mocNhom.apply(ky.denNgay());
      for (LocalDate moc = mocNhom.apply(ky.tuNgay()); ; moc = moc.plus(1, buoc)) {
        gop.put(moc, BigDecimal.ZERO);
        if (moc.equals(cuoi)) {
          break;
        }
      }
    }
    for (DongDoanhThu r : rows) {
      gop.merge(mocNhom.apply(r.ngay()), r.truocThue(), BigDecimal::add);
    }
    return gop.entrySet().stream().map(e -> {
      LocalDate moc = e.getKey();
      return switch (nhom) {
        case 1 -> BarChartPanel.BarPoint.fromVnd(moc.toString(), "Tuần từ " + moc.format(DateFormats.DATE), e.getValue());
        case 2 -> BarChartPanel.BarPoint.fromVnd(moc.format(THANG_NAM), "Tháng " + moc.format(THANG_NAM), e.getValue());
        default -> BarChartPanel.BarPoint.fromVnd(moc.format(DateFormats.DAY_MONTH), moc.format(DateFormats.DATE), e.getValue());
      };
    }).toList();
  }

  public void xuatExcel(File tep, BaoCao baoCao) {
    yeuCauQuanLy();
    if (tep == null || baoCao == null) throw new IllegalArgumentException("Dữ liệu xuất Excel không hợp lệ");
    List<Object[]> rows = baoCao.dongExcel().stream().map(r -> new Object[] {r.ngay(), r.tenDongSP(), r.truocThue(), r.thue(), r.truocThue().add(r.thue())}).toList();
    ExcelExporter.export(tep, "Thống kê doanh thu", COT_EXCEL, rows);
  }

  private static void yeuCauQuanLy() {
    boolean laQuanLy = CurrentSession.get()
        .filter(n -> n.trangThaiHoatDong())
        .map(n -> n.loaiQuyen() == LoaiQuyen.NHAN_VIEN_QUAN_LY)
        .orElse(false);
    if (!laQuanLy) throw new SecurityException("Chỉ Quản lý được xem thống kê doanh thu");
  }

  public record BaoCao(RevenueSummary kpi, List<BarChartPanel.BarPoint> doanhThuTheoThoiGian,
      List<DonutChartPanel.DonutSlice> topDongSanPham, List<DongDoanhThu> dongExcel) {
    public BaoCao { doanhThuTheoThoiGian = List.copyOf(doanhThuTheoThoiGian); topDongSanPham = List.copyOf(topDongSanPham); dongExcel = List.copyOf(dongExcel); }
  }
}
