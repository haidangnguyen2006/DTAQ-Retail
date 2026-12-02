package com.dtaq.retail.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.config.ConnectDB;
import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.dao.SanPhamDao;
import com.dtaq.retail.dao.impl.DongSanPhamImpl;
import com.dtaq.retail.dao.impl.SanPhamImpl;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.entity.SanPham;
import com.dtaq.retail.session.CurrentSession;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Kiểm thử UC004: tra cứu sản phẩm và tồn kho theo các tiêu chí. */
class TraCuuSanPhamControllerTest {

  @BeforeEach
  void datPhienKiemThu() {
    CurrentSession.set(new NhanVien(
        "NV-TEST-PHIEN", "Nguyễn Kiểm Thử", "0900000009", null,
        LocalDate.of(2026, 1, 1), "kiemthu.phien", "matkhau-test",
        LoaiQuyen.NHAN_VIEN_BAN_HANG, true));
  }

  @AfterEach
  void xoaPhienKiemThu() {
    CurrentSession.clear();
  }

  @Test
  @DisplayName("Tra cứu theo serial trả về đúng dòng và máy tương ứng")
  void timKiemTheoSerial_thanhCong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    TraCuuSanPhamController controller = new TraCuuSanPhamController(sanPhamDao, dongSanPhamDao);

    SanPham sanPham = sanPhamDao.findAll().stream().findFirst().orElseThrow();
    List<TraCuuSanPhamController.KetQuaDong> ketQua =
        controller.timKiem(TraCuuSanPhamController.TieuChi.SERIAL, sanPham.soSerial());

    assertFalse(ketQua.isEmpty());
    assertEqualsOrContains(sanPham.dongSanPham().maDongSP(), ketQua.getFirst().maDongSP());
  }

  @Test
  @DisplayName("Tra cứu theo tên dòng hoặc từ khóa hợp lệ phải trả về danh sách không rỗng")
  void timKiemTheoDong_thanhCong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    TraCuuSanPhamController controller = new TraCuuSanPhamController(sanPhamDao, dongSanPhamDao);

    DongSanPham dong = dongSanPhamDao.findAll().stream().findFirst().orElseThrow();
    List<TraCuuSanPhamController.KetQuaDong> ketQua =
        controller.timKiem(TraCuuSanPhamController.TieuChi.DONG_SAN_PHAM, dong.maDongSP());

    assertFalse(ketQua.isEmpty());
    assertNotNull(ketQua.getFirst().danhSachSanPham());
  }

  @Test
  @DisplayName("Tra cứu theo mã danh mục phải trả về danh sách kết quả có liên quan")
  void timKiemTheoDanhMuc_thanhCong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    TraCuuSanPhamController controller = new TraCuuSanPhamController(sanPhamDao, dongSanPhamDao);

    DongSanPham dong = dongSanPhamDao.findAll().stream().findFirst().orElseThrow();
    String danhMuc = dong.danhMucSanPham().maDanhMuc();
    List<TraCuuSanPhamController.KetQuaDong> ketQua =
        controller.timKiem(TraCuuSanPhamController.TieuChi.DANH_MUC, danhMuc);

    assertFalse(ketQua.isEmpty());
    assertTrue(ketQua.stream().anyMatch(item -> item.maDongSP().equals(dong.maDongSP())));
  }

  @Test
  @DisplayName("Tra cứu theo mã danh mục phải hoạt động khi nhập mã danh mục")
  void timKiemTheoMaDanhMuc_thanhCong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    TraCuuSanPhamController controller = new TraCuuSanPhamController(sanPhamDao, dongSanPhamDao);

    DongSanPham dong = dongSanPhamDao.findAll().stream().findFirst().orElseThrow();
    String maDanhMuc = dong.danhMucSanPham().maDanhMuc();
    List<TraCuuSanPhamController.KetQuaDong> ketQua =
        controller.timKiem(TraCuuSanPhamController.TieuChi.DANH_MUC, maDanhMuc);

    assertFalse(ketQua.isEmpty());
    assertTrue(ketQua.stream().anyMatch(item -> item.maDongSP().equals(dong.maDongSP())));
  }

  @Test
  @DisplayName("timTrang chỉ nạp đúng một trang dòng sản phẩm theo thứ tự mã dòng tăng dần")
  void timTrangNapDungMotTrangTheoMaDong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    TraCuuSanPhamController controller = new TraCuuSanPhamController(sanPhamDao, dongSanPhamDao);

    var trang1 = controller.timTrang(0, 5);
    assertFalse(trang1.dong().isEmpty());
    assertTrue(trang1.dong().size() <= 5);
    assertTrue(trang1.tongSo() >= trang1.dong().size());
    for (int i = 1; i < trang1.dong().size(); i++) {
      assertTrue(trang1.dong().get(i - 1).maDongSP().compareTo(trang1.dong().get(i).maDongSP()) < 0);
    }
    if (trang1.tongSo() > 5) {
      var trang2 = controller.timTrang(5, 5);
      assertFalse(trang2.dong().isEmpty());
      assertTrue(trang1.dong().getLast().maDongSP().compareTo(trang2.dong().getFirst().maDongSP()) < 0);
    }
  }

  @Test
  @DisplayName("Từ khóa không tồn tại phải trả về danh sách rỗng")
  void timKiemKhongTonTai_traVeRong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    TraCuuSanPhamController controller = new TraCuuSanPhamController(sanPhamDao, dongSanPhamDao);

    List<TraCuuSanPhamController.KetQuaDong> ketQua =
        controller.timKiem(TraCuuSanPhamController.TieuChi.SERIAL, "SERIAL-KHONG-TON-TAI-XYZ-123");

    assertTrue(ketQua.isEmpty());
  }

  private static void assertEqualsOrContains(String expected, String actual) {
    assertTrue(actual.contains(expected) || expected.contains(actual),
        "Mã mong đợi: " + expected + " nhưng nhận được: " + actual);
  }
}
