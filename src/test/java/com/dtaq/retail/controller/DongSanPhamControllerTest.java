package com.dtaq.retail.controller;

import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.entity.DongSanPham;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.config.ConnectDB;
import com.dtaq.retail.dao.DanhMucSanPhamDao;
import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.dao.impl.DanhMucSanPhamDaoImpl;
import com.dtaq.retail.dao.impl.DongSanPhamImpl;
import com.dtaq.retail.entity.DanhMucSanPham;
import com.dtaq.retail.util.ExcelImporter;
import com.dtaq.retail.util.ExcelTemplate;
import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DongSanPhamControllerTest {

  @org.junit.jupiter.api.BeforeEach
  void datPhienKiemThu() {
    com.dtaq.retail.session.CurrentSession.set(new com.dtaq.retail.entity.NhanVien(
        "NV-TEST-PHIEN", "Nguyễn Kiểm Thử", "0900000009", null,
        java.time.LocalDate.of(2026, 1, 1), "kiemthu.phien", "matkhau-test",
        com.dtaq.retail.entity.LoaiQuyen.NHAN_VIEN_BAN_HANG, true));
  }

  @org.junit.jupiter.api.AfterEach
  void xoaPhienKiemThu() {
    com.dtaq.retail.session.CurrentSession.clear();
  }

  @Test
  @DisplayName("Chuẩn hóa đơn vị tính chỉ chấp nhận Chiếc hoặc Cái")
  void normalizeDonViTinh_chuanHoaDungQuyTac() {
    assertEquals("Chiếc", DongSanPhamController.normalizeDonViTinh("chiếc"));
    assertEquals("Chiếc", DongSanPhamController.normalizeDonViTinh("CHIẾC"));
    assertEquals("Cái", DongSanPhamController.normalizeDonViTinh("cái"));
    assertEquals("Cái", DongSanPhamController.normalizeDonViTinh("CAI"));
    assertNull(DongSanPhamController.normalizeDonViTinh("bộ"));
    assertNull(DongSanPhamController.normalizeDonViTinh("hộp"));
  }

  @Test
  void nhapDanhSach_docTepMauVaMacDinhKinhDoanh() throws Exception {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");
    var ds = ConnectDB.getDataSource();
    var dongSanPhamDao = new DongSanPhamImpl(ds);
    var controller = new DongSanPhamController(dongSanPhamDao, new DanhMucSanPhamDaoImpl(ds), ds);
    CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_QUAN_LY));
    File thuMuc = new File("docs/test-data");
    File tepHopLe = new File(thuMuc, "test_nhap_dong_san_pham_hop_le.xlsx");
    var doc = ExcelImporter.doc(tepHopLe, DongSanPhamController.specNhapDongSanPham());
    assertTrue(doc.hopLe(), () -> doc.loi().toString());
    var tenMau = doc.dong().stream().map(d -> (String) d.giaTri().get("Tên dòng sản phẩm")).toList();
    Assumptions.assumeTrue(dongSanPhamDao.findAll().stream().noneMatch(d -> tenMau.contains(d.tenDongSP())),
        "Dữ liệu Excel mẫu đã được nhập vào cơ sở dữ liệu");
    try {
      var loi = controller.nhapDanhSach(new File(thuMuc, "test_nhap_dong_san_pham_loi.xlsx"));
      assertFalse(loi.thanhCong());
      assertTrue(loi.thongBao().contains("Dòng 4 (Cột Tên dòng sản phẩm)"), loi.thongBao());

      var ketQua = controller.nhapDanhSach(tepHopLe);
      assertTrue(ketQua.thanhCong(), ketQua.thongBao());
      assertEquals(10, ketQua.duLieu().soDong());
      var daNhap = dongSanPhamDao.findAll().stream()
          .filter(dong -> tenMau.contains(dong.tenDongSP())).toList();
      assertEquals(10, daNhap.size());
      assertTrue(daNhap.stream().anyMatch(d -> d.tenDongSP().equals("Mẫu Excel DSP 3")
          && d.trangThaiKinhDoanh()));
      assertTrue(daNhap.stream().anyMatch(d -> d.tenDongSP().equals("Mẫu Excel DSP 2")
          && !d.trangThaiKinhDoanh()));
    } finally {
      try (var conn = ds.getConnection();
          var stmt = conn.prepareStatement("DELETE FROM \"DongSanPham\" WHERE \"maDongSP\" = ?")) {
        for (var dong : dongSanPhamDao.findAll()) {
          if (tenMau.contains(dong.tenDongSP())) {
            stmt.setString(1, dong.maDongSP());
            stmt.addBatch();
          }
        }
        stmt.executeBatch();
      }
      assertTrue(dongSanPhamDao.findAll().stream().noneMatch(d -> tenMau.contains(d.tenDongSP())));
    }
  }

  @Test
  void nhapDanhSach_chanNhanVienBanHang() {
    var controller = new DongSanPhamController(new DongSanPhamImpl(ConnectDB.getDataSource()),
        new DanhMucSanPhamDaoImpl(ConnectDB.getDataSource()), null);
    var ketQua = controller.nhapDanhSach(new File("docs/test-data/test_nhap_dong_san_pham_hop_le.xlsx"));
    assertFalse(ketQua.thanhCong());
    assertTrue(ketQua.thongBao().contains("Chỉ Quản lý"));
  }

  @Test
  void nhapDanhSach_rollbackKhiDongSauSaiDuLieu(
      @org.junit.jupiter.api.io.TempDir java.nio.file.Path thuMuc) throws Exception {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");
    var ds = ConnectDB.getDataSource();
    var danhMucDao = new DanhMucSanPhamDaoImpl(ds);
    var dongSanPhamDao = new DongSanPhamImpl(ds);
    var controller = new DongSanPhamController(dongSanPhamDao, danhMucDao, ds);
    CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_QUAN_LY));
    String maDanhMuc = danhMucDao.findAll().getFirst().maDanhMuc();
    String ten = "Mẫu rollback " + System.nanoTime();
    Object[] hopLe = {ten, maDanhMuc, "Chiếc", 4500000, 10, true};
    var sai = List.of(
        new Object[]{"Sai danh mục", "DM-KHONG-TON-TAI", "Chiếc", 4500000, 10, true},
        new Object[]{"Sai giá", maDanhMuc, "Chiếc", 0, 10, true},
        new Object[]{"Sai thuế", maDanhMuc, "Chiếc", 4500000, new BigDecimal("8.125"), true},
        new Object[]{"Sai đơn vị", maDanhMuc, "Chiec", 4500000, 10, true});
    var cot = List.of("Mã danh mục", "Giá bán trước thuế", "Thuế suất (%)", "Đơn vị tính");
    for (int i = 0; i < sai.size(); i++) {
      File tep = thuMuc.resolve("sai-" + i + ".xlsx").toFile();
      ExcelTemplate.xuat(tep, DongSanPhamController.specNhapDongSanPham(), List.of(hopLe, sai.get(i)));
      var ketQua = controller.nhapDanhSach(tep);
      assertFalse(ketQua.thanhCong());
      assertTrue(ketQua.thongBao().contains("Dòng 3 (Cột " + cot.get(i) + ")"), ketQua.thongBao());
      assertFalse(dongSanPhamDao.findAll().stream().anyMatch(dong -> dong.tenDongSP().equals(ten)));
    }
  }

  @Test
  @DisplayName("Chỉ Quản lý đổi được giá bán và thuế suất của dòng sản phẩm (C-08)")
  void capNhat_chiQuanLyDoiDuocGiaThue() throws Exception {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    DanhMucSanPhamDao danhMucDao = new DanhMucSanPhamDaoImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamController controller =
        new DongSanPhamController(dongSanPhamDao, danhMucDao, ConnectDB.getDataSource());
    String maDanhMuc = danhMucDao.findAll().stream().findFirst().orElseThrow().maDanhMuc();
    BigDecimal gia = new BigDecimal("4500000");
    BigDecimal thue = new BigDecimal("10");

    DongSanPhamController.KetQua<DongSanPham> taoMoi = controller.themMoi(
        "Dòng kiểm thử C08 " + System.nanoTime(), maDanhMuc, "Chiếc", gia, thue, false);
    assertTrue(taoMoi.thanhCong(), taoMoi.thongBao());
    String ma = taoMoi.duLieu().maDongSP();
    try {
      CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_BAN_HANG));
      assertFalse(controller.capNhat(
          ma, "Dòng kiểm thử C08", maDanhMuc, "Chiếc", new BigDecimal("1000"), thue, false)
          .thanhCong(), "Nhân viên bán hàng không được đổi giá");
      assertFalse(controller.capNhat(
          ma, "Dòng kiểm thử C08", maDanhMuc, "Chiếc", gia, new BigDecimal("0"), false)
          .thanhCong(), "Nhân viên bán hàng không được đổi thuế");
      assertTrue(controller.capNhat(
          ma, "Dòng kiểm thử C08 đổi tên", maDanhMuc, "Chiếc", gia, thue, false).thanhCong());
      assertEquals(0, gia.compareTo(
          dongSanPhamDao.findById(ma).orElseThrow().donGiaBanTruocThue()));

      CurrentSession.set(nhanVien(LoaiQuyen.NHAN_VIEN_QUAN_LY));
      assertFalse(controller.capNhat(
          ma, "Dòng kiểm thử C08", maDanhMuc, "Chiếc", new BigDecimal("5000000.5"), thue, false)
          .thanhCong(), "Giá lẻ phải bị từ chối (C-11)");
      assertTrue(controller.capNhat(
          ma, "Dòng kiểm thử C08", maDanhMuc, "Chiếc", new BigDecimal("5000000"), thue, false)
          .thanhCong());
    } finally {
      CurrentSession.clear();
      try (java.sql.Connection ketNoi = ConnectDB.getDataSource().getConnection();
          java.sql.PreparedStatement xoa = ketNoi.prepareStatement(
              "DELETE FROM \"DongSanPham\" WHERE \"maDongSP\" = ?")) {
        xoa.setString(1, ma);
        xoa.executeUpdate();
      }
    }
  }

  private static NhanVien nhanVien(LoaiQuyen loaiQuyen) {
    return new NhanVien(
        "NV-TEST-C08", "Nguyễn Kiểm Thử", "0900000001", null, LocalDate.of(2026, 1, 1),
        "kiemthu.c08", "matkhau-test", loaiQuyen, true);
  }
}
