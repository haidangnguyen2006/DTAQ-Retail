package com.dtaq.retail.controller;

import com.dtaq.retail.dao.HoaDonDao;
import com.dtaq.retail.dao.ThongKeDoanhThuDao;
import com.dtaq.retail.dao.ThongKeDoanhThuDao.DoanhThuThang;
import com.dtaq.retail.dao.ThongKeDoanhThuDao.DongDoanhThu;
import com.dtaq.retail.dao.ThongKeDoanhThuDao.TongDoanhThu;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.ui.component.BarChartPanel;
import com.dtaq.retail.ui.component.DonutChartPanel;
import com.dtaq.retail.ui.component.KpiCard;
import com.dtaq.retail.ui.component.MultiYearChartPanel;
import com.dtaq.retail.ui.format.DateFormats;
import com.dtaq.retail.ui.page.report.RevenueStatisticsPage.RevenueSummary;
import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.util.DateRange;
import com.dtaq.retail.util.ExcelExporter;
import java.awt.Color;
import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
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
  private static final List<String> COT_EXCEL = List.of(
      "Ngày", "Loại giao dịch", "Danh mục", "Dòng sản phẩm",
      "Tiền hàng trước thuế (VND)", "Thuế (VND)", "Tổng thanh toán (VND)");
  private static final DateTimeFormatter THANG_NAM = DateTimeFormatter.ofPattern("MM/yyyy");
  private static final String DANH_MUC_MAC_DINH = "Chưa phân loại";
  private static final Color[] MAU_CHINH = {
      DtaqColors.CHART_1, DtaqColors.CHART_2, DtaqColors.CHART_3,
      DtaqColors.CHART_4, DtaqColors.CHART_5};
  public static final int SO_NAM_SO_SANH = 5;

  private final ThongKeDoanhThuDao doanhThuDao;
  private final HoaDonDao hoaDonDao;

  public ThongKeDoanhThuController(ThongKeDoanhThuDao doanhThuDao, HoaDonDao hoaDonDao) {
    this.doanhThuDao = Objects.requireNonNull(doanhThuDao, "doanhThuDao");
    this.hoaDonDao = Objects.requireNonNull(hoaDonDao, "hoaDonDao");
  }

  public BaoCao xem(DateRange ky, int nhomThoiGian) {
    yeuCauQuanLy();
    Objects.requireNonNull(ky, "ky");
    if (nhomThoiGian < 0 || nhomThoiGian > 3) {
      throw new IllegalArgumentException("Nhóm thời gian không hợp lệ");
    }

    List<DongDoanhThu> ban = doanhThuDao.doanhThu(ky.tuNgay(), ky.denNgay());
    List<DongDoanhThu> tra = doanhThuDao.dieuChinh(ky.tuNgay(), ky.denNgay());
    List<DongDoanhThu> tatCa = new ArrayList<>(ban.size() + tra.size());
    tatCa.addAll(ban);
    tatCa.addAll(tra);

    BigDecimal banTruocThue = tong(ban, false);
    BigDecimal giamTruHoanTra = tra.stream()
        .map(DongDoanhThu::truocThue)
        .filter(v -> v.signum() < 0)
        .map(BigDecimal::abs)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal truocThue = tong(tatCa, false);
    BigDecimal thue = tong(tatCa, true);
    BigDecimal tongThanhToan = truocThue.add(thue);

    Set<String> maPhieu = tra.stream()
        .map(DongDoanhThu::maPhieu)
        .filter(Objects::nonNull)
        .collect(Collectors.toSet());
    int soPhieuDoi = (int) maPhieu.stream().filter(m -> m.startsWith("PD-")).count();
    int soPhieuTra = maPhieu.size() - soPhieuDoi;

    List<BarChartPanel.BarPoint> cot = taoBieuDo(ky, nhomThoiGian, tatCa);
    List<DonutChartPanel.DonutSlice> theoDanhMuc = taoDonutDanhMuc(tatCa);
    List<DonutChartPanel.DonutSlice> topSanPham = taoDonutDongSanPham(tatCa);

    long soHoaDonLong = hoaDonDao.findDaThanhToanTrongKy(ky.tuNgay(), ky.denNgay()).size();
    int soHoaDon = Math.toIntExact(soHoaDonLong);

    // Đối chiếu kỳ liền trước và cùng kỳ năm trước
    DateRange kyTruoc = kyTruocCua(ky);
    TongDoanhThu tongKyTruoc = doanhThuDao.tongTrongKy(kyTruoc.tuNgay(), kyTruoc.denNgay());
    DateRange cungKyNamTruoc = cungKyNamTruoc(ky);
    TongDoanhThu tongNamTruoc = cungKyNamTruoc.equals(kyTruoc)
        ? tongKyTruoc
        : doanhThuDao.tongTrongKy(cungKyNamTruoc.tuNgay(), cungKyNamTruoc.denNgay());

    BigDecimal bienDongThanhToan = phanTramBienDong(tongThanhToan, tongKyTruoc.tongThanhToan());
    BigDecimal bienDongTruocThue = phanTramBienDong(truocThue, tongKyTruoc.truocThue());
    BigDecimal bienDongNamTruoc = phanTramBienDong(truocThue, tongNamTruoc.truocThue());

    KpiCard.Trend xuHuongThanhToan = xuHuongTu(bienDongThanhToan);
    String moTaKyTruoc = moTaBienDong(bienDongThanhToan, "so với kỳ trước");

    RevenueSummary kpi = new RevenueSummary(
        tongThanhToan.longValueExact(),
        truocThue.longValueExact(),
        thue.longValueExact(),
        soHoaDon,
        maPhieu.size(),
        xuHuongThanhToan,
        moTaKyTruoc);

    // Tìm danh mục dẫn đầu
    String danhMucDanDau = null;
    BigDecimal tyTrongDanDau = null;
    Map<String, BigDecimal> mapDanhMuc = gopTheoDanhMuc(tatCa);
    BigDecimal tongDuongDanhMuc = mapDanhMuc.values().stream()
        .filter(v -> v.signum() > 0)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    Map.Entry<String, BigDecimal> danDau = mapDanhMuc.entrySet().stream()
        .filter(e -> e.getValue().signum() > 0)
        .max(Map.Entry.comparingByValue())
        .orElse(null);
    if (danDau != null && tongDuongDanhMuc.signum() > 0) {
      danhMucDanDau = danDau.getKey();
      tyTrongDanDau = phanTram(danDau.getValue(), tongDuongDanhMuc);
    }

    ChiTietTaiChinh taiChinh = new ChiTietTaiChinh(
        ky,
        banTruocThue,
        giamTruHoanTra,
        phanTram(giamTruHoanTra, banTruocThue),
        truocThue,
        thue,
        truocThue.signum() > 0 ? phanTram(thue, truocThue) : null,
        tongThanhToan,
        trungBinhHoaDon(truocThue, soHoaDon),
        soHoaDon,
        soPhieuTra,
        soPhieuDoi,
        kyTruoc,
        tongKyTruoc.truocThue(),
        tongKyTruoc.tongThanhToan(),
        bienDongTruocThue,
        bienDongThanhToan,
        cungKyNamTruoc,
        tongNamTruoc.truocThue(),
        bienDongNamTruoc,
        danhMucDanDau,
        tyTrongDanDau);

    SoSanhNhieuNam soSanhNhieuNam = taoSoSanhNhieuNam(ky, truocThue, tongNamTruoc.truocThue());

    List<DongDoanhThu> dongExcel = tatCa.stream()
        .filter(r -> r.maPhieu() == null || !r.maPhieu().startsWith("PD-")
            || r.truocThue().signum() != 0 || r.thue().signum() != 0)
        .toList();

    return new BaoCao(kpi, cot, topSanPham, theoDanhMuc, taiChinh, soSanhNhieuNam, dongExcel);
  }

  private SoSanhNhieuNam taoSoSanhNhieuNam(
      DateRange ky, BigDecimal truocThueHienTai, BigDecimal truocThueNamTruoc) {
    int namCuoi = ky.denNgay().getYear();
    int namDau = namCuoi - (SO_NAM_SO_SANH - 1);
    List<DoanhThuThang> duLieuThang = doanhThuDao.doanhThuTheoThang(namDau, namCuoi);

    Map<Integer, BigDecimal[]> bangThang = new LinkedHashMap<>();
    for (int nam = namDau; nam <= namCuoi; nam++) {
      BigDecimal[] thang = new BigDecimal[12];
      Arrays.fill(thang, BigDecimal.ZERO);
      bangThang.put(nam, thang);
    }
    for (DoanhThuThang d : duLieuThang) {
      BigDecimal[] thang = bangThang.get(d.nam());
      if (thang != null && d.thang() >= 1 && d.thang() <= 12) {
        thang[d.thang() - 1] = thang[d.thang() - 1].add(d.truocThue());
      }
    }

    Map<Integer, BigDecimal> cungKhoangKy = new LinkedHashMap<>();
    boolean kyVuotMotNam = ChronoUnit.DAYS.between(ky.tuNgay(), ky.denNgay()) >= 366;
    if (kyVuotMotNam) {
      // Nếu kỳ đang chọn dài hơn 1 năm, so sánh tổng cả năm qua 5 năm để tránh chồng lấn khoảng ngày.
      for (int nam = namDau; nam <= namCuoi; nam++) {
        cungKhoangKy.put(nam, tongMang(bangThang.get(nam)));
      }
    } else if (laTronThang(ky)) {
      int thangIdx = ky.tuNgay().getMonthValue() - 1;
      for (int nam = namDau; nam <= namCuoi; nam++) {
        cungKhoangKy.put(nam, bangThang.get(nam)[thangIdx]);
      }
    } else {
      for (int nam = namDau; nam <= namCuoi; nam++) {
        int lech = namCuoi - nam;
        if (lech == 0) {
          cungKhoangKy.put(nam, truocThueHienTai);
        } else if (lech == 1) {
          cungKhoangKy.put(nam, truocThueNamTruoc);
        } else {
          DateRange kyLui = luiNam(ky, lech);
          cungKhoangKy.put(nam, doanhThuDao.tongTrongKy(kyLui.tuNgay(), kyLui.denNgay()).truocThue());
        }
      }
    }

    return new SoSanhNhieuNam(namCuoi, ky, kyVuotMotNam, cungKhoangKy, bangThang);
  }

  private static Map<String, BigDecimal> gopTheoDanhMuc(List<DongDoanhThu> tatCa) {
    Map<String, BigDecimal> theoDanhMuc = new LinkedHashMap<>();
    for (DongDoanhThu r : tatCa) {
      String ten = (r.tenDanhMuc() == null || r.tenDanhMuc().isBlank()) ? DANH_MUC_MAC_DINH : r.tenDanhMuc();
      theoDanhMuc.merge(ten, r.truocThue(), BigDecimal::add);
    }
    return theoDanhMuc;
  }

  private static List<DonutChartPanel.DonutSlice> taoDonutDanhMuc(List<DongDoanhThu> tatCa) {
    return taoDonutCoNhomKhac(gopTheoDanhMuc(tatCa), "Danh mục khác");
  }

  private static List<DonutChartPanel.DonutSlice> taoDonutDongSanPham(List<DongDoanhThu> tatCa) {
    Map<String, BigDecimal> theoDong = tatCa.stream().collect(Collectors.groupingBy(
        DongDoanhThu::maDongSP, LinkedHashMap::new,
        Collectors.mapping(DongDoanhThu::truocThue,
            Collectors.reducing(BigDecimal.ZERO, BigDecimal::add))));
    Map<String, String> tenDong = new LinkedHashMap<>();
    tatCa.forEach(r -> tenDong.putIfAbsent(r.maDongSP(), r.tenDongSP()));
    Map<String, BigDecimal> theoTen = new LinkedHashMap<>();
    theoDong.forEach((ma, tien) -> theoTen.merge(tenDong.getOrDefault(ma, ma), tien, BigDecimal::add));
    return taoDonutCoNhomKhac(theoTen, "Dòng SP khác");
  }

  /** Giữ tối đa 5 nhóm lớn nhất và gộp phần còn lại vào nhóm "Khác" để tổng bằng 100% doanh thu dương. */
  private static List<DonutChartPanel.DonutSlice> taoDonutCoNhomKhac(
      Map<String, BigDecimal> nguon, String nhanKhac) {
    List<Map.Entry<String, BigDecimal>> duong = nguon.entrySet().stream()
        .filter(e -> e.getValue().signum() > 0)
        .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
        .toList();
    List<DonutChartPanel.DonutSlice> ketQua = new ArrayList<>();
    int limit = Math.min(MAU_CHINH.length, duong.size());
    for (int i = 0; i < limit; i++) {
      Map.Entry<String, BigDecimal> e = duong.get(i);
      ketQua.add(new DonutChartPanel.DonutSlice(e.getKey(), e.getValue().longValueExact(), MAU_CHINH[i]));
    }
    if (duong.size() > MAU_CHINH.length) {
      BigDecimal phanConLai = BigDecimal.ZERO;
      for (int i = MAU_CHINH.length; i < duong.size(); i++) {
        phanConLai = phanConLai.add(duong.get(i).getValue());
      }
      if (phanConLai.signum() > 0) {
        ketQua.add(new DonutChartPanel.DonutSlice(
            nhanKhac + " (" + (duong.size() - MAU_CHINH.length) + ")",
            phanConLai.longValueExact(),
            DtaqColors.CHART_6));
      }
    }
    return ketQua;
  }

  /**
   * Tính kỳ liền trước tự nhiên để đối chiếu tài chính:
   * trọn tháng → trọn tháng trước; đầu tháng đến ngày d → đầu tháng trước đến ngày d;
   * trọn quý → quý trước; trọn năm hoặc đầu năm đến ngày d → cùng đoạn năm trước;
   * khoảng bất kỳ N ngày → N ngày liền kề trước đó.
   */
  public static DateRange kyTruocCua(DateRange ky) {
    LocalDate tu = ky.tuNgay();
    LocalDate den = ky.denNgay();
    if (laTronThang(ky)) {
      YearMonth truoc = YearMonth.from(tu).minusMonths(1);
      return new DateRange(truoc.atDay(1), truoc.atEndOfMonth());
    }
    if (tu.getDayOfMonth() == 1 && YearMonth.from(tu).equals(YearMonth.from(den))) {
      YearMonth truoc = YearMonth.from(tu).minusMonths(1);
      int ngayCuoi = Math.min(den.getDayOfMonth(), truoc.lengthOfMonth());
      return new DateRange(truoc.atDay(1), truoc.atDay(ngayCuoi));
    }
    if (laTronQuy(ky)) {
      LocalDate dauTruoc = tu.minusMonths(3);
      LocalDate cuoiTruoc = tu.minusDays(1);
      return new DateRange(dauTruoc, cuoiTruoc);
    }
    if (tu.getMonthValue() == 1 && tu.getDayOfMonth() == 1 && tu.getYear() == den.getYear()) {
      return luiNam(ky, 1);
    }
    long soNgay = ChronoUnit.DAYS.between(tu, den) + 1;
    return new DateRange(tu.minusDays(soNgay), tu.minusDays(1));
  }

  /** Cùng khoảng ngày của năm liền trước (xử lý trọn tháng nhuận an toàn). */
  public static DateRange cungKyNamTruoc(DateRange ky) {
    return luiNam(ky, 1);
  }

  private static DateRange luiNam(DateRange ky, int soNam) {
    LocalDate tu = ky.tuNgay().minusYears(soNam);
    LocalDate den;
    if (ky.denNgay().getDayOfMonth() == ky.denNgay().lengthOfMonth()
        && ky.tuNgay().getDayOfMonth() == 1) {
      YearMonth ymDen = YearMonth.from(ky.denNgay()).minusYears(soNam);
      den = ymDen.atEndOfMonth();
    } else {
      den = ky.denNgay().minusYears(soNam);
    }
    return new DateRange(tu, den);
  }

  private static boolean laTronThang(DateRange ky) {
    return ky.tuNgay().getDayOfMonth() == 1
        && YearMonth.from(ky.tuNgay()).equals(YearMonth.from(ky.denNgay()))
        && ky.denNgay().getDayOfMonth() == ky.denNgay().lengthOfMonth();
  }

  private static boolean laTronQuy(DateRange ky) {
    int m1 = ky.tuNgay().getMonthValue();
    return ky.tuNgay().getDayOfMonth() == 1
        && (m1 == 1 || m1 == 4 || m1 == 7 || m1 == 10)
        && ky.tuNgay().getYear() == ky.denNgay().getYear()
        && ky.denNgay().getMonthValue() == m1 + 2
        && ky.denNgay().getDayOfMonth() == ky.denNgay().lengthOfMonth();
  }

  private static BigDecimal tong(List<DongDoanhThu> rows, boolean laThue) {
    return rows.stream().map(r -> laThue ? r.thue() : r.truocThue()).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static BigDecimal tongMang(BigDecimal[] mang) {
    BigDecimal tong = BigDecimal.ZERO;
    if (mang != null) {
      for (BigDecimal v : mang) {
        if (v != null) {
          tong = tong.add(v);
        }
      }
    }
    return tong;
  }

  public static BigDecimal trungBinhHoaDon(BigDecimal doanhThu, int soHoaDon) {
    return soHoaDon <= 0 ? BigDecimal.ZERO
        : doanhThu.divide(BigDecimal.valueOf(soHoaDon), 0, RoundingMode.HALF_UP);
  }

  public static BigDecimal phanTram(BigDecimal tu, BigDecimal mau) {
    return mau == null || mau.signum() == 0 ? null
        : tu.multiply(BigDecimal.valueOf(100)).divide(mau, 1, RoundingMode.HALF_UP);
  }

  public static BigDecimal phanTramBienDong(BigDecimal hienTai, BigDecimal kyTruoc) {
    if (kyTruoc == null || kyTruoc.signum() == 0) {
      return null;
    }
    return hienTai.subtract(kyTruoc)
        .multiply(BigDecimal.valueOf(100))
        .divide(kyTruoc.abs(), 1, RoundingMode.HALF_UP);
  }

  public static String dinhDangPhanTram(BigDecimal pct) {
    if (pct == null) {
      return "—";
    }
    return pct.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
  }

  public static String dinhDangPhanTramCoDau(BigDecimal pct) {
    if (pct == null) {
      return "—";
    }
    String raw = pct.abs().stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    if (pct.signum() > 0) {
      return "+" + raw;
    }
    if (pct.signum() < 0) {
      return "-" + raw;
    }
    return "0%";
  }

  public static KpiCard.Trend xuHuongTu(BigDecimal bienDong) {
    if (bienDong == null || bienDong.signum() == 0) {
      return KpiCard.Trend.NEUTRAL;
    }
    return bienDong.signum() > 0 ? KpiCard.Trend.UP : KpiCard.Trend.DOWN;
  }

  public static String moTaBienDong(BigDecimal bienDong, String hauTo) {
    if (bienDong == null) {
      return null;
    }
    return dinhDangPhanTramCoDau(bienDong) + " " + hauTo;
  }

  private static List<BarChartPanel.BarPoint> taoBieuDo(DateRange ky, int nhom, List<DongDoanhThu> rows) {
    UnaryOperator<LocalDate> mocNhom = switch (nhom) {
      case 1 -> ngay -> ngay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      case 2 -> ngay -> ngay.withDayOfMonth(1);
      case 3 -> ngay -> ngay.withDayOfYear(1);
      default -> UnaryOperator.identity();
    };
    ChronoUnit buoc = switch (nhom) {
      case 1 -> ChronoUnit.WEEKS;
      case 2 -> ChronoUnit.MONTHS;
      case 3 -> ChronoUnit.YEARS;
      default -> ChronoUnit.DAYS;
    };
    Map<LocalDate, BigDecimal> gop = new TreeMap<>();
    // Kỳ dài chỉ hiển thị các mốc có dữ liệu để tránh dựng hàng triệu cột trống.
    if (!rows.isEmpty() && (nhom == 3 || ChronoUnit.DAYS.between(ky.tuNgay(), ky.denNgay()) <= 3660)) {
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
        case 1 -> BarChartPanel.BarPoint.fromVnd(moc.format(DateFormats.DAY_MONTH),
            "Tuần từ " + moc.format(DateFormats.DATE), e.getValue());
        case 2 -> BarChartPanel.BarPoint.fromVnd(moc.format(THANG_NAM),
            "Tháng " + moc.format(THANG_NAM), e.getValue());
        case 3 -> BarChartPanel.BarPoint.fromVnd(String.valueOf(moc.getYear()),
            "Năm " + moc.getYear(), e.getValue());
        default -> BarChartPanel.BarPoint.fromVnd(moc.format(DateFormats.DAY_MONTH),
            moc.format(DateFormats.DATE), e.getValue());
      };
    }).toList();
  }

  public void xuatExcel(File tep, BaoCao baoCao) {
    yeuCauQuanLy();
    if (tep == null || baoCao == null) {
      throw new IllegalArgumentException("Dữ liệu xuất Excel không hợp lệ");
    }
    List<Object[]> rows = baoCao.dongExcel().stream()
        .map(r -> new Object[] {
            r.ngay(),
            r.maPhieu() == null ? "Bán hàng" : "Trả hàng (" + r.maPhieu() + ")",
            (r.tenDanhMuc() == null || r.tenDanhMuc().isBlank()) ? DANH_MUC_MAC_DINH : r.tenDanhMuc(),
            r.tenDongSP(),
            r.truocThue(),
            r.thue(),
            r.truocThue().add(r.thue())
        })
        .toList();
    ExcelExporter.export(tep, "Thống kê doanh thu", COT_EXCEL, rows);
  }

  private static void yeuCauQuanLy() {
    boolean laQuanLy = CurrentSession.get()
        .filter(n -> n.trangThaiHoatDong())
        .map(n -> n.loaiQuyen() == LoaiQuyen.NHAN_VIEN_QUAN_LY)
        .orElse(false);
    if (!laQuanLy) {
      throw new SecurityException("Chỉ Quản lý được xem thống kê doanh thu");
    }
  }

  /** Mốc thời điểm dùng để so sánh cùng kỳ qua 5 năm gần nhất. */
  public enum MocSoSanh {
    KY_DANG_CHON("Cùng kỳ đang chọn", 0, 0),
    THANG_1("Tháng 1", 1, 0),
    THANG_2("Tháng 2", 2, 0),
    THANG_3("Tháng 3", 3, 0),
    THANG_4("Tháng 4", 4, 0),
    THANG_5("Tháng 5", 5, 0),
    THANG_6("Tháng 6", 6, 0),
    THANG_7("Tháng 7", 7, 0),
    THANG_8("Tháng 8", 8, 0),
    THANG_9("Tháng 9", 9, 0),
    THANG_10("Tháng 10", 10, 0),
    THANG_11("Tháng 11", 11, 0),
    THANG_12("Tháng 12", 12, 0),
    QUY_1("Quý 1 (T1–T3)", 0, 1),
    QUY_2("Quý 2 (T4–T6)", 0, 2),
    QUY_3("Quý 3 (T7–T9)", 0, 3),
    QUY_4("Quý 4 (T10–T12)", 0, 4),
    CA_NAM("Cả năm (T1–T12)", 0, 0);

    private final String nhan;
    private final int thang;
    private final int quy;

    MocSoSanh(String nhan, int thang, int quy) {
      this.nhan = nhan;
      this.thang = thang;
      this.quy = quy;
    }

    public int thang() {
      return thang;
    }

    public int quy() {
      return quy;
    }

    public static MocSoSanh theoThang(int thang) {
      return values()[Math.max(1, Math.min(12, thang))];
    }

    @Override
    public String toString() {
      return nhan;
    }
  }

  /** Chi tiết đối chiếu tài chính trong kỳ và so sánh kỳ trước / năm trước. */
  public record ChiTietTaiChinh(
      DateRange kyHienTai,
      BigDecimal doanhThuBanTruocThue,
      BigDecimal giamTruHoanTra,
      BigDecimal tyLeHoanTra,
      BigDecimal doanhThuThucTruocThue,
      BigDecimal thueVat,
      BigDecimal tyLeThueThucTe,
      BigDecimal tongThanhToan,
      BigDecimal trungBinhHoaDon,
      int soHoaDon,
      int soPhieuTra,
      int soPhieuDoi,
      DateRange kyTruoc,
      BigDecimal truocThueKyTruoc,
      BigDecimal tongThanhToanKyTruoc,
      BigDecimal bienDongTruocThueKyTruoc,
      BigDecimal bienDongThanhToanKyTruoc,
      DateRange cungKyNamTruoc,
      BigDecimal truocThueNamTruoc,
      BigDecimal bienDongTruocThueNamTruoc,
      String danhMucDanDau,
      BigDecimal tyTrongDanhMucDanDau) {}

  /** Dữ liệu nhiều năm (5 năm tính đến năm kết thúc kỳ) phục vụ so sánh cùng kỳ và mùa vụ T1–T12. */
  public record SoSanhNhieuNam(
      int namMucTieu,
      DateRange kyHienTai,
      boolean kyVuotMotNam,
      Map<Integer, BigDecimal> doanhThuCungKhoangKy,
      Map<Integer, BigDecimal[]> doanhThuTheoThang) {

    public SoSanhNhieuNam {
      doanhThuCungKhoangKy = Map.copyOf(doanhThuCungKhoangKy);
      Map<Integer, BigDecimal[]> copy = new LinkedHashMap<>();
      doanhThuTheoThang.forEach((nam, arr) -> copy.put(nam, arr.clone()));
      doanhThuTheoThang = copy;
    }

    /** Dựng 5 cột đặt sát nhau cho mốc được chọn (VD: 5 cột Tháng 12 từ 2022 đến 2026). */
    public List<MultiYearChartPanel.YearBarPoint> cotTheoMoc(MocSoSanh moc) {
      MocSoSanh chon = moc == null ? MocSoSanh.KY_DANG_CHON : moc;
      int namDau = namMucTieu - (SO_NAM_SO_SANH - 1);
      List<MultiYearChartPanel.YearBarPoint> ketQua = new ArrayList<>(SO_NAM_SO_SANH);
      BigDecimal giaTriNamTruoc = null;
      for (int nam = namDau; nam <= namMucTieu; nam++) {
        BigDecimal giaTri = giaTriTheoMoc(nam, chon);
        BigDecimal pct = giaTriNamTruoc == null ? null : phanTramBienDong(giaTri, giaTriNamTruoc);
        String nhanCot = nhanCot(nam, chon);
        String nhanTooltip = nhanTooltip(nam, chon);
        ketQua.add(new MultiYearChartPanel.YearBarPoint(
            nam, nhanCot, nhanTooltip, giaTri, pct, nam == namMucTieu));
        giaTriNamTruoc = giaTri;
      }
      return ketQua;
    }

    /** Dựng các đường mùa vụ T1–T12 cho những năm có phát sinh (và luôn giữ năm mục tiêu). */
    public List<MultiYearChartPanel.YearSeries> chuoiMuaVu() {
      int namDau = namMucTieu - (SO_NAM_SO_SANH - 1);
      List<Integer> namHienThi = new ArrayList<>();
      for (int nam = namDau; nam <= namMucTieu; nam++) {
        BigDecimal[] mang = doanhThuTheoThang.get(nam);
        boolean coDuLieu = mang != null && Arrays.stream(mang).anyMatch(v -> v != null && v.signum() > 0);
        if (coDuLieu || nam == namMucTieu) {
          namHienThi.add(nam);
        }
      }
      Color[] mauPhu = {
          DtaqColors.CHART_2, DtaqColors.CHART_3, DtaqColors.CHART_4, DtaqColors.CHART_5};
      List<MultiYearChartPanel.YearSeries> ketQua = new ArrayList<>(namHienThi.size());
      int mauIdx = 0;
      for (int nam : namHienThi) {
        boolean laMucTieu = nam == namMucTieu;
        Color mau = laMucTieu ? DtaqColors.CHART_1 : mauPhu[mauIdx++ % mauPhu.length];
        BigDecimal[] mang = doanhThuTheoThang.get(nam);
        ketQua.add(new MultiYearChartPanel.YearSeries(
            nam, mau, mang == null ? new BigDecimal[12] : mang.clone(), laMucTieu));
      }
      return ketQua;
    }

    private BigDecimal giaTriTheoMoc(int nam, MocSoSanh moc) {
      if (moc == MocSoSanh.KY_DANG_CHON) {
        return doanhThuCungKhoangKy.getOrDefault(nam, BigDecimal.ZERO);
      }
      BigDecimal[] mang = doanhThuTheoThang.get(nam);
      if (mang == null) {
        return BigDecimal.ZERO;
      }
      if (moc.thang() > 0) {
        return mang[moc.thang() - 1];
      }
      if (moc.quy() > 0) {
        int batDau = (moc.quy() - 1) * 3;
        return mang[batDau].add(mang[batDau + 1]).add(mang[batDau + 2]);
      }
      return tongMang(mang);
    }

    private String nhanCot(int nam, MocSoSanh moc) {
      if (moc.thang() > 0) {
        return String.format("T%02d/%d", moc.thang(), nam);
      }
      if (moc.quy() > 0) {
        return "Q" + moc.quy() + "/" + nam;
      }
      if (moc == MocSoSanh.CA_NAM || kyVuotMotNam) {
        return String.valueOf(nam);
      }
      if (laTronThang(kyHienTai)) {
        return String.format("T%02d/%d", kyHienTai.tuNgay().getMonthValue(), nam);
      }
      return String.valueOf(nam);
    }

    private String nhanTooltip(int nam, MocSoSanh moc) {
      if (moc.thang() > 0) {
        return "Tháng " + String.format("%02d/%d", moc.thang(), nam);
      }
      if (moc.quy() > 0) {
        return "Quý " + moc.quy() + "/" + nam;
      }
      if (moc == MocSoSanh.CA_NAM || kyVuotMotNam) {
        return "Cả năm " + nam;
      }
      DateRange kyLui = luiNam(kyHienTai, namMucTieu - nam);
      return DateFormats.formatDate(kyLui.tuNgay()) + " – " + DateFormats.formatDate(kyLui.denNgay());
    }
  }

  public record BaoCao(
      RevenueSummary kpi,
      List<BarChartPanel.BarPoint> doanhThuTheoThoiGian,
      List<DonutChartPanel.DonutSlice> topDongSanPham,
      List<DonutChartPanel.DonutSlice> coCauTheoDanhMuc,
      ChiTietTaiChinh taiChinh,
      SoSanhNhieuNam soSanhNhieuNam,
      List<DongDoanhThu> dongExcel) {

    public BaoCao {
      doanhThuTheoThoiGian = List.copyOf(doanhThuTheoThoiGian);
      topDongSanPham = List.copyOf(topDongSanPham);
      coCauTheoDanhMuc = List.copyOf(coCauTheoDanhMuc);
      dongExcel = List.copyOf(dongExcel);
    }
  }
}
