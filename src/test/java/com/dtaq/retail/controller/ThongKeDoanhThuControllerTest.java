package com.dtaq.retail.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.controller.ThongKeDoanhThuController.BaoCao;
import com.dtaq.retail.controller.ThongKeDoanhThuController.MocSoSanh;
import com.dtaq.retail.dao.HoaDonDao;
import com.dtaq.retail.dao.ThongKeDoanhThuDao;
import com.dtaq.retail.dao.ThongKeDoanhThuDao.DongDoanhThu;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.ui.component.DonutChartPanel;
import com.dtaq.retail.ui.component.KpiCard;
import com.dtaq.retail.util.DateRange;
import java.io.File;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Thống kê doanh thu (UC017)")
class ThongKeDoanhThuControllerTest {

  private static final LocalDate NGAY = LocalDate.of(2026, 3, 10);
  private static final DateRange KY = new DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

  private List<DongDoanhThu> ban = List.of();
  private List<DongDoanhThu> tra = List.of();
  private int soHoaDon;
  private ThongKeDoanhThuController controller;

  @BeforeEach
  void setUp() {
    CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_QUAN_LY));
    ThongKeDoanhThuDao dao = new ThongKeDoanhThuDao() {
      @Override
      public List<DongDoanhThu> doanhThu(LocalDate tu, LocalDate den) {
        return ban.stream()
            .filter(r -> !r.ngay().isBefore(tu) && !r.ngay().isAfter(den))
            .toList();
      }

      @Override
      public List<DongDoanhThu> dieuChinh(LocalDate tu, LocalDate den) {
        return tra.stream()
            .filter(r -> !r.ngay().isBefore(tu) && !r.ngay().isAfter(den))
            .toList();
      }
    };
    // Controller chỉ dùng findDaThanhToanTrongKy để đếm số hóa đơn.
    HoaDonDao hoaDonDao = (HoaDonDao) Proxy.newProxyInstance(HoaDonDao.class.getClassLoader(),
        new Class<?>[] {HoaDonDao.class}, (proxy, method, args) -> {
          if (method.getName().equals("findDaThanhToanTrongKy")) {
            return Collections.nCopies(soHoaDon, null);
          }
          throw new UnsupportedOperationException(method.getName());
        });
    controller = new ThongKeDoanhThuController(dao, hoaDonDao);
  }

  @AfterEach
  void tearDown() {
    CurrentSession.clear();
  }

  @Test
  @DisplayName("1 hóa đơn 2 máy + 1 phiếu trả hoàn tất: 3 chỉ tiêu tách riêng, đã trừ hàng trả")
  void haiMayMotPhieuTra() {
    ban = List.of(
        dong("DSP-1", "Tủ lạnh", null, "20000000", "2000000"),
        dong("DSP-2", "Máy giặt", null, "10000000", "800000"));
    tra = List.of(dong("DSP-2", "Máy giặt", "PT-1", "-10000000", "-800000"));
    soHoaDon = 1;

    BaoCao baoCao = controller.xem(KY, 0);

    assertEquals(20_000_000L, baoCao.kpi().tongTruocThue());
    assertEquals(2_000_000L, baoCao.kpi().tongThue());
    assertEquals(22_000_000L, baoCao.kpi().tongDoanhThu());
    assertEquals(1, baoCao.kpi().soHoaDon());
    assertEquals(1, baoCao.kpi().soPhieuDoiTra());
    assertEquals(3, baoCao.dongExcel().size(), "Excel lấy đúng các dòng đang hiển thị");
    double tongCot = baoCao.doanhThuTheoThoiGian().stream().mapToDouble(p -> p.valueMillions()).sum();
    assertEquals(20.0, tongCot, 1e-9, "biểu đồ cột tính doanh thu trước thuế");
    assertEquals(20_000_000L, baoCao.topDongSanPham().getFirst().amount());
  }

  @Test
  void bieuDoCungCapKyDayDuVaSoTienChoTooltip() {
    BigDecimal soTien = new BigDecimal("38912345");
    ban = List.of(dong("DSP-1", "Tủ lạnh", null, soTien.toPlainString(), "0"));

    var ngay = controller.xem(KY, 0).doanhThuTheoThoiGian().get(9);
    var tuan = controller.xem(KY, 1).doanhThuTheoThoiGian().get(2);
    var thang = controller.xem(KY, 2).doanhThuTheoThoiGian().getFirst();

    assertEquals("10/03/2026", ngay.tooltipLabel());
    assertEquals("Tuần từ 09/03/2026", tuan.tooltipLabel());
    assertEquals("Tháng 03/2026", thang.tooltipLabel());
    assertEquals(soTien, ngay.amountVnd());
    assertEquals(soTien, tuan.amountVnd());
    assertEquals(soTien, thang.amountVnd());
  }

  @Test
  @DisplayName("Biểu đồ tròn: tên dòng sản phẩm, bỏ dòng không còn doanh thu, mỗi phần một màu")
  void bieuDoTron() {
    ban = List.of(
        dong("DSP-1", "Tủ lạnh", null, "20000000", "0"),
        dong("DSP-2", "Máy giặt", null, "10000000", "0"),
        dong("DSP-3", "Máy lọc", null, "5000000", "0"));
    tra = List.of(dong("DSP-2", "Máy giặt", "PT-1", "-10000000", "0"));

    var slices = controller.xem(KY, 0).topDongSanPham();

    assertEquals(List.of("Tủ lạnh", "Máy lọc"), slices.stream().map(s -> s.name()).toList());
    assertTrue(!slices.get(0).color().equals(slices.get(1).color()));
  }

  @Test
  void phieuDoiKhongPhatSinhTienChiTinhVaoSoPhieu() {
    tra = List.of(dong("DSP-1", "Tủ lạnh", "PD-1", "0", "0"));

    BaoCao baoCao = controller.xem(KY, 1);

    assertEquals(1, baoCao.kpi().soPhieuDoiTra());
    assertTrue(baoCao.dongExcel().isEmpty());
  }

  @Test
  @DisplayName("Kỳ không có phát sinh: chỉ tiêu bằng 0 và không có dòng Excel")
  void kyRong() {
    BaoCao baoCao = controller.xem(KY, 2);
    assertEquals(0L, baoCao.kpi().tongDoanhThu());
    assertTrue(baoCao.dongExcel().isEmpty());
    assertTrue(baoCao.topDongSanPham().isEmpty());
  }

  @Test
  @DisplayName("Chỉ Quản lý được xem")
  void chiQuanLy() {
    CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_BAN_HANG));
    assertThrows(SecurityException.class, () -> controller.xem(KY, 0));
  }

  @Test
  @DisplayName("Nhóm theo năm (nhom=3) và từ chối nhóm ngoài 0..3")
  void nhomTheoNam() {
    ban = List.of(dongNgay(LocalDate.of(2026, 3, 10), "DSP-1", "Tủ lạnh", "Tủ lạnh", null, "15000000", "1500000"));

    var nam = controller.xem(KY, 3).doanhThuTheoThoiGian();
    assertEquals(1, nam.size());
    assertEquals("2026", nam.getFirst().label());
    assertEquals("Năm 2026", nam.getFirst().tooltipLabel());
    assertEquals(new BigDecimal("15000000"), nam.getFirst().amountVnd());

    assertThrows(IllegalArgumentException.class, () -> controller.xem(KY, 4));
  }

  @Test
  @DisplayName("Kỳ liền trước tự nhiên: trọn tháng, đầu tháng (MTD), quý, năm và khoảng tùy chọn")
  void kyTruocTuNhien() {
    assertEquals(
        new DateRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
        ThongKeDoanhThuController.kyTruocCua(new DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))));
    assertEquals(
        new DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2)),
        ThongKeDoanhThuController.kyTruocCua(new DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 2))));
    assertEquals(
        new DateRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30)),
        ThongKeDoanhThuController.kyTruocCua(new DateRange(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31))));
    assertEquals(
        new DateRange(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 2)),
        ThongKeDoanhThuController.kyTruocCua(new DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 2))));
    assertEquals(
        new DateRange(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 10)),
        ThongKeDoanhThuController.kyTruocCua(new DateRange(LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 17))));
  }

  @Test
  @DisplayName("Đối chiếu kỳ trước, cùng kỳ năm trước, tỷ lệ trả hàng và so sánh 5 tháng 12")
  void doiChieuTaiChinhVaSoSanhNamThang12() {
    DateRange thang12 = new DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
    ban = List.of(
        dongNgay(LocalDate.of(2026, 12, 10), "DSP-1", "Điều hòa A", "Điều hòa", null, "120000000", "12000000"),
        dongNgay(LocalDate.of(2026, 11, 15), "DSP-1", "Điều hòa A", "Điều hòa", null, "80000000", "8000000"),
        dongNgay(LocalDate.of(2025, 12, 20), "DSP-1", "Điều hòa A", "Điều hòa", null, "100000000", "10000000"),
        dongNgay(LocalDate.of(2024, 12, 18), "DSP-1", "Điều hòa A", "Điều hòa", null, "90000000", "9000000"));
    tra = List.of(
        dongNgay(LocalDate.of(2026, 12, 12), "DSP-1", "Điều hòa A", "Điều hòa", "PT-1", "-20000000", "-2000000"));
    soHoaDon = 4;

    BaoCao baoCao = controller.xem(thang12, 2);

    // Kỳ hiện tại (12/2026): bán 120tr, trả 20tr => ròng 100tr; kỳ trước (11/2026): 80tr => +25%
    assertEquals(100_000_000L, baoCao.kpi().tongTruocThue());
    assertEquals(KpiCard.Trend.UP, baoCao.kpi().xuHuong());
    assertEquals("+25% so với kỳ trước", baoCao.kpi().soVoiKyTruoc());
    assertEquals(new BigDecimal("16.7"), baoCao.taiChinh().tyLeHoanTra());
    assertEquals(new BigDecimal("25000000"), baoCao.taiChinh().trungBinhHoaDon());
    assertEquals(0, BigDecimal.ZERO.compareTo(baoCao.taiChinh().bienDongTruocThueNamTruoc()));
    assertEquals("Điều hòa", baoCao.taiChinh().danhMucDanDau());

    // 5 cột tháng 12 từ 2022 đến 2026 đặt sát nhau
    var cotThang12 = baoCao.soSanhNhieuNam().cotTheoMoc(MocSoSanh.THANG_12);
    assertEquals(5, cotThang12.size());
    assertEquals(List.of("T12/2022", "T12/2023", "T12/2024", "T12/2025", "T12/2026"),
        cotThang12.stream().map(c -> c.label()).toList());
    assertEquals(new BigDecimal("90000000"), cotThang12.get(2).amountVnd());
    assertEquals(new BigDecimal("100000000"), cotThang12.get(3).amountVnd());
    assertEquals(new BigDecimal("100000000"), cotThang12.get(4).amountVnd());
    assertTrue(cotThang12.get(4).noiBat());

    // Mùa vụ T1-T12 chỉ vẽ các năm có dữ liệu (2024, 2025, 2026)
    var muaVu = baoCao.soSanhNhieuNam().chuoiMuaVu();
    assertEquals(List.of(2024, 2025, 2026), muaVu.stream().map(s -> s.nam()).toList());
  }

  @Test
  @DisplayName("Cơ cấu danh mục và dòng SP gộp phần vượt top 5 vào nhóm Khác để tổng bằng 100%")
  void coCauGopNhomKhac() {
    ban = List.of(
        dongNgay(NGAY, "D1", "SP 1", "DM 1", null, "60000000", "0"),
        dongNgay(NGAY, "D2", "SP 2", "DM 2", null, "50000000", "0"),
        dongNgay(NGAY, "D3", "SP 3", "DM 3", null, "40000000", "0"),
        dongNgay(NGAY, "D4", "SP 4", "DM 4", null, "30000000", "0"),
        dongNgay(NGAY, "D5", "SP 5", "DM 5", null, "20000000", "0"),
        dongNgay(NGAY, "D6", "SP 6", "DM 6", null, "10000000", "0"),
        dongNgay(NGAY, "D7", "SP 7", "DM 7", null, "5000000", "0"));

    BaoCao baoCao = controller.xem(KY, 0);
    List<DonutChartPanel.DonutSlice> danhMuc = baoCao.coCauTheoDanhMuc();

    assertEquals(6, danhMuc.size());
    assertEquals("Danh mục khác (2)", danhMuc.get(5).name());
    assertEquals(15_000_000L, danhMuc.get(5).amount());
    long tongLat = danhMuc.stream().mapToLong(DonutChartPanel.DonutSlice::amount).sum();
    assertEquals(215_000_000L, tongLat);
  }

  @Test
  @DisplayName("Xuất Excel thành công với đủ cột và chặn nhân viên bán hàng")
  void xuatExcel(@TempDir Path tempDir) {
    ban = List.of(dongNgay(NGAY, "DSP-1", "Tủ lạnh", "Tủ lạnh", null, "20000000", "2000000"));
    BaoCao baoCao = controller.xem(KY, 0);
    File out = tempDir.resolve("doanh-thu.xlsx").toFile();

    controller.xuatExcel(out, baoCao);
    assertTrue(out.isFile() && out.length() > 0);
    assertNotNull(baoCao.taiChinh());
    assertNull(baoCao.kpi().soVoiKyTruoc());

    CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_BAN_HANG));
    assertThrows(SecurityException.class, () -> controller.xuatExcel(out, baoCao));
  }

  private static DongDoanhThu dong(String ma, String ten, String phieu, String truocThue, String thue) {
    return new DongDoanhThu(NGAY, ma, ten, phieu, new BigDecimal(truocThue), new BigDecimal(thue));
  }

  private static DongDoanhThu dongNgay(
      LocalDate ngay, String ma, String ten, String danhMuc, String phieu, String truocThue, String thue) {
    return new DongDoanhThu(ngay, ma, ten, danhMuc, phieu, new BigDecimal(truocThue), new BigDecimal(thue));
  }

  private static NhanVien nhanVien(LoaiQuyen quyen) {
    return new NhanVien("NV", "Nhân viên", "0900000000", null, LocalDate.of(2026, 1, 1), "nv", "hash",
        quyen, true);
  }
}
