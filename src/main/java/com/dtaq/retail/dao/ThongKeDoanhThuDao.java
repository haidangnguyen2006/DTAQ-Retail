package com.dtaq.retail.dao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Truy vấn chỉ đọc cho báo cáo doanh thu UC017. */
public interface ThongKeDoanhThuDao {
  record DongDoanhThu(LocalDate ngay, String maDongSP, String tenDongSP, String tenDanhMuc,
      String maPhieu, BigDecimal truocThue, BigDecimal thue) {
    public DongDoanhThu(LocalDate ngay, String maDongSP, String tenDongSP,
        String maPhieu, BigDecimal truocThue, BigDecimal thue) {
      this(ngay, maDongSP, tenDongSP, null, maPhieu, truocThue, thue);
    }
  }

  /** Doanh thu ròng (đã trừ phiếu trả hoàn tất) theo từng tháng trong năm. */
  record DoanhThuThang(int nam, int thang, BigDecimal truocThue, BigDecimal thue) {}

  /** Tổng doanh thu ròng trước thuế và tiền thuế của một khoảng ngày. */
  record TongDoanhThu(BigDecimal truocThue, BigDecimal thue) {
    public static final TongDoanhThu KHONG = new TongDoanhThu(BigDecimal.ZERO, BigDecimal.ZERO);

    public BigDecimal tongThanhToan() {
      return truocThue.add(thue);
    }
  }

  List<DongDoanhThu> doanhThu(LocalDate tuNgay, LocalDate denNgay);
  List<DongDoanhThu> dieuChinh(LocalDate tuNgay, LocalDate denNgay);

  /** Tổng hợp doanh thu ròng trong một khoảng ngày; cài đặt mặc định lọc lại theo khoảng để an toàn với DAO giả lập. */
  default TongDoanhThu tongTrongKy(LocalDate tuNgay, LocalDate denNgay) {
    if (tuNgay == null || denNgay == null || denNgay.isBefore(tuNgay)) {
      throw new IllegalArgumentException("Kỳ báo cáo không hợp lệ");
    }
    BigDecimal truocThue = BigDecimal.ZERO;
    BigDecimal thue = BigDecimal.ZERO;
    for (DongDoanhThu r : doanhThu(tuNgay, denNgay)) {
      if (r.ngay() != null && !r.ngay().isBefore(tuNgay) && !r.ngay().isAfter(denNgay)) {
        truocThue = truocThue.add(r.truocThue());
        thue = thue.add(r.thue());
      }
    }
    for (DongDoanhThu r : dieuChinh(tuNgay, denNgay)) {
      if (r.ngay() != null && !r.ngay().isBefore(tuNgay) && !r.ngay().isAfter(denNgay)) {
        truocThue = truocThue.add(r.truocThue());
        thue = thue.add(r.thue());
      }
    }
    return new TongDoanhThu(truocThue, thue);
  }

  /** Tổng hợp doanh thu ròng theo từng tháng từ đầu {@code tuNam} đến hết {@code denNam}. */
  default List<DoanhThuThang> doanhThuTheoThang(int tuNam, int denNam) {
    if (denNam < tuNam) {
      throw new IllegalArgumentException("Khoảng năm không hợp lệ");
    }
    LocalDate tuNgay = LocalDate.of(tuNam, 1, 1);
    LocalDate denNgay = LocalDate.of(denNam, 12, 31);
    Map<YearMonth, BigDecimal[]> gop = new TreeMap<>();
    for (DongDoanhThu r : doanhThu(tuNgay, denNgay)) {
      if (r.ngay() != null && !r.ngay().isBefore(tuNgay) && !r.ngay().isAfter(denNgay)) {
        gop.compute(YearMonth.from(r.ngay()), (k, v) -> cong(v, r.truocThue(), r.thue()));
      }
    }
    for (DongDoanhThu r : dieuChinh(tuNgay, denNgay)) {
      if (r.ngay() != null && !r.ngay().isBefore(tuNgay) && !r.ngay().isAfter(denNgay)) {
        gop.compute(YearMonth.from(r.ngay()), (k, v) -> cong(v, r.truocThue(), r.thue()));
      }
    }
    return gop.entrySet().stream()
        .map(e -> new DoanhThuThang(e.getKey().getYear(), e.getKey().getMonthValue(),
            e.getValue()[0], e.getValue()[1]))
        .toList();
  }

  private static BigDecimal[] cong(BigDecimal[] hienTai, BigDecimal truocThue, BigDecimal thue) {
    if (hienTai == null) {
      return new BigDecimal[] {truocThue, thue};
    }
    return new BigDecimal[] {hienTai[0].add(truocThue), hienTai[1].add(thue)};
  }
}
