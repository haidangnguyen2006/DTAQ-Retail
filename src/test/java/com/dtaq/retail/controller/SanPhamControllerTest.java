package com.dtaq.retail.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.config.ConnectDB;
import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.dao.NhaCungCapDao;
import com.dtaq.retail.dao.SanPhamDao;
import com.dtaq.retail.dao.impl.DongSanPhamImpl;
import com.dtaq.retail.dao.impl.NhaCungCapImpl;
import com.dtaq.retail.dao.impl.SanPhamImpl;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.entity.NhaCungCap;
import com.dtaq.retail.entity.SanPham;
import com.dtaq.retail.entity.TrangThaiSanPham;
import com.dtaq.retail.util.ExcelImporter;
import com.dtaq.retail.util.ExcelTemplate;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Kiểm thử UC008: thêm máy mới và đồng bộ tồn kho. */
class SanPhamControllerTest {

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

  private final List<String> serialsCanXoa = new ArrayList<>();
  private final List<String> dongCanReset = new ArrayList<>();
  private final List<Integer> tonCu = new ArrayList<>();

  @AfterEach
  void tearDown() {
    if (!ConnectDB.isAvailable()) {
      return;
    }

    for (int i = 0; i < serialsCanXoa.size(); i++) {
      String serial = serialsCanXoa.get(i);
      String maDong = dongCanReset.get(i);
      int soLuongTon = tonCu.get(i);
      try (Connection connection = ConnectDB.getDataSource().getConnection();
          PreparedStatement deleteSanPham = connection.prepareStatement(
              "DELETE FROM \"SanPham\" WHERE \"soSerial\" = ?")) {
        deleteSanPham.setString(1, serial);
        deleteSanPham.executeUpdate();

        try (PreparedStatement updateTon = connection.prepareStatement(
            "UPDATE \"DongSanPham\" SET \"soLuongTon\" = ? WHERE \"maDongSP\" = ?")) {
          updateTon.setInt(1, soLuongTon);
          updateTon.setString(2, maDong);
          updateTon.executeUpdate();
        }
      } catch (Exception ignored) {
        // Dọn dẹp dữ liệu test theo cách an toàn.
      }
    }

    serialsCanXoa.clear();
    dongCanReset.clear();
    tonCu.clear();
  }


  @Test
  @DisplayName("Giá nhập có phần thập phân bị từ chối (C-11)")
  void themMay_giaNhapLeBiTuChoi() {
    SanPhamController controller = new SanPhamController(
        new SanPhamImpl(ConnectDB.getDataSource()), new DongSanPhamImpl(ConnectDB.getDataSource()),
        new NhaCungCapImpl(ConnectDB.getDataSource()), ConnectDB.getDataSource());

    SanPhamController.KetQua<SanPham> ketQua = controller.themMay(
        "UC008-GIALE", "NCC", "DSP", new BigDecimal("1000.5"), LocalDate.now(),
        TrangThaiSanPham.SAN_SANG_BAN);

    assertTrue(!ketQua.thanhCong() && ketQua.thongBao().contains("số nguyên"), ketQua.thongBao());
  }

  @Test
  @DisplayName("Thêm máy mới thành công và tăng tồn kho của dòng sản phẩm")
  void themMay_thanhCong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    NhaCungCapDao nhaCungCapDao = new NhaCungCapImpl(ConnectDB.getDataSource());
    SanPhamController controller = new SanPhamController(
        sanPhamDao, dongSanPhamDao, nhaCungCapDao, ConnectDB.getDataSource());

    DongSanPham dong = dongSanPhamDao.findAll().stream()
        .filter(DongSanPham::trangThaiKinhDoanh)
        .findFirst()
        .orElseThrow();
    NhaCungCap nhaCungCap = nhaCungCapDao.findAll().stream().findFirst().orElseThrow();

    String serial = "UC008-" + System.nanoTime();
    int tonBanDau = dongSanPhamDao.findById(dong.maDongSP()).orElseThrow().soLuongTon();

    SanPhamController.KetQua<SanPham> ketQua = controller.themMay(
        serial,
        nhaCungCap.maNCC(),
        dong.maDongSP(),
        new BigDecimal("12500000"),
        LocalDate.now(),
        TrangThaiSanPham.SAN_SANG_BAN);

    assertTrue(ketQua.thanhCong(), ketQua.thongBao());
    assertNotNull(ketQua.duLieu());
    assertEquals(serial, ketQua.duLieu().soSerial());

    DongSanPham sauKhiThem = dongSanPhamDao.findById(dong.maDongSP()).orElseThrow();
    assertEquals(tonBanDau + 1, sauKhiThem.soLuongTon());

    serialsCanXoa.add(serial);
    dongCanReset.add(dong.maDongSP());
    tonCu.add(tonBanDau);
  }

  @Test
  @DisplayName("Serial trùng phải bị từ chối và không tăng tồn kho")
  void themMay_loiSerialDaTonTai() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    NhaCungCapDao nhaCungCapDao = new NhaCungCapImpl(ConnectDB.getDataSource());
    SanPhamController controller = new SanPhamController(
        sanPhamDao, dongSanPhamDao, nhaCungCapDao, ConnectDB.getDataSource());

    DongSanPham dong = dongSanPhamDao.findAll().stream()
        .filter(DongSanPham::trangThaiKinhDoanh)
        .findFirst()
        .orElseThrow();
    NhaCungCap nhaCungCap = nhaCungCapDao.findAll().stream().findFirst().orElseThrow();
    String serial = "UC008-DUPLICATE-" + System.nanoTime();

    SanPhamController.KetQua<SanPham> ketQua1 = controller.themMay(
        serial,
        nhaCungCap.maNCC(),
        dong.maDongSP(),
        new BigDecimal("15000000"),
        LocalDate.now(),
        TrangThaiSanPham.SAN_SANG_BAN);
    assertTrue(ketQua1.thanhCong(), ketQua1.thongBao());

    SanPhamController.KetQua<SanPham> ketQua2 = controller.themMay(
        serial,
        nhaCungCap.maNCC(),
        dong.maDongSP(),
        new BigDecimal("16000000"),
        LocalDate.now(),
        TrangThaiSanPham.SAN_SANG_BAN);

    assertFalse(ketQua2.thanhCong());
    assertTrue(ketQua2.thongBao().toLowerCase().contains("tồn tại")
        || ketQua2.thongBao().toLowerCase().contains("serial"));

    serialsCanXoa.add(serial);
    dongCanReset.add(dong.maDongSP());
    tonCu.add(dongSanPhamDao.findById(dong.maDongSP()).orElseThrow().soLuongTon() - 1);
  }

  @Test
  @DisplayName("Cập nhật máy hiện có phải giữ serial cố định và thay đổi thông tin hợp lệ")
  void capNhatMay_thanhCong() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    NhaCungCapDao nhaCungCapDao = new NhaCungCapImpl(ConnectDB.getDataSource());
    SanPhamController controller = new SanPhamController(
        sanPhamDao, dongSanPhamDao, nhaCungCapDao, ConnectDB.getDataSource());

    // Tự tạo máy riêng cho test: không sửa máy có sẵn trong seed vì máy đầu tiên theo serial
    // (ELE-DR-0033) đã bán — ChiTietHoaDon tham chiếu (soSerial, maDongSP) nên đổi dòng sẽ vi phạm
    // khóa ngoại fk_chitiethoadon_sanpham — và để không ghi đè dữ liệu thật.
    List<DongSanPham> dongDangKinhDoanh = dongSanPhamDao.findAll().stream()
        .filter(DongSanPham::trangThaiKinhDoanh)
        .toList();
    Assumptions.assumeTrue(dongDangKinhDoanh.size() >= 2, "Cần ít nhất 2 dòng sản phẩm đang kinh doanh");
    DongSanPham dongGoc = dongDangKinhDoanh.get(0);
    DongSanPham dongMoi = dongDangKinhDoanh.get(1);
    NhaCungCap nhaCungCap = nhaCungCapDao.findAll().stream().findFirst().orElseThrow();
    int tonGocBanDau = dongSanPhamDao.findById(dongGoc.maDongSP()).orElseThrow().soLuongTon();
    int tonMoiBanDau = dongSanPhamDao.findById(dongMoi.maDongSP()).orElseThrow().soLuongTon();

    String serial = "UC008-SUA-" + System.nanoTime();
    SanPhamController.KetQua<SanPham> taoMoi = controller.themMay(
        serial,
        nhaCungCap.maNCC(),
        dongGoc.maDongSP(),
        new BigDecimal("15000000"),
        LocalDate.now(),
        TrangThaiSanPham.SAN_SANG_BAN);
    assertTrue(taoMoi.thanhCong(), taoMoi.thongBao());
    // Dọn sau test: xóa máy và trả tồn của cả hai dòng về như ban đầu.
    serialsCanXoa.add(serial);
    dongCanReset.add(dongMoi.maDongSP());
    tonCu.add(tonMoiBanDau);
    serialsCanXoa.add(serial);
    dongCanReset.add(dongGoc.maDongSP());
    tonCu.add(tonGocBanDau);
    SanPham sanPham = taoMoi.duLieu();

    BigDecimal giaMoi = new BigDecimal("18000000");
    LocalDate ngayMoi = LocalDate.now().minusDays(2);
    SanPhamController.KetQua<SanPham> ketQua = controller.capNhat(
        sanPham.soSerial(),
        nhaCungCap.maNCC(),
        dongMoi.maDongSP(),
        giaMoi,
        ngayMoi,
        sanPham.trangThai());

    assertTrue(ketQua.thanhCong(), ketQua.thongBao());
    assertEquals(sanPham.soSerial(), ketQua.duLieu().soSerial());
    assertEquals(dongMoi.maDongSP(), ketQua.duLieu().dongSanPham().maDongSP());
    assertEquals(giaMoi, ketQua.duLieu().giaNhap());
    assertEquals(ngayMoi, ketQua.duLieu().ngayNhapKhoBanDau());
    // Chuyển dòng thì tồn kho dịch theo: dòng cũ trở về như trước, dòng mới tăng 1.
    assertEquals(tonGocBanDau, dongSanPhamDao.findById(dongGoc.maDongSP()).orElseThrow().soLuongTon());
    assertEquals(tonMoiBanDau + 1, dongSanPhamDao.findById(dongMoi.maDongSP()).orElseThrow().soLuongTon());
  }

  @Test
  @DisplayName("Ngày nhập ở tương lai và mã dòng không tồn tại phải bị chặn")
  void themMay_loiValidateNhapLieu() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    NhaCungCapDao nhaCungCapDao = new NhaCungCapImpl(ConnectDB.getDataSource());
    SanPhamController controller = new SanPhamController(
        sanPhamDao, dongSanPhamDao, nhaCungCapDao, ConnectDB.getDataSource());

    NhaCungCap nhaCungCap = nhaCungCapDao.findAll().stream().findFirst().orElseThrow();

    SanPhamController.KetQua<SanPham> dateSai = controller.themMay(
        "UC008-FUTURE-" + System.nanoTime(),
        nhaCungCap.maNCC(),
        "DSP-KHONG-TON-TAI",
        new BigDecimal("20000000"),
        LocalDate.now().plusDays(2),
        TrangThaiSanPham.SAN_SANG_BAN);
    assertFalse(dateSai.thanhCong());

    SanPhamController.KetQua<SanPham> dongSai = controller.themMay(
        "UC008-NO-DONG-" + System.nanoTime(),
        nhaCungCap.maNCC(),
        "DSP-KHONG-TON-TAI",
        new BigDecimal("20000000"),
        LocalDate.now(),
        TrangThaiSanPham.SAN_SANG_BAN);
    assertFalse(dongSai.thanhCong());
  }

  @Test
  @DisplayName("Thêm máy HANG_LOI không làm tăng số lượng tồn")
  void themMayHangLoiKhongTangTon() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    NhaCungCapDao nhaCungCapDao = new NhaCungCapImpl(ConnectDB.getDataSource());
    SanPhamController controller = new SanPhamController(
        sanPhamDao, dongSanPhamDao, nhaCungCapDao, ConnectDB.getDataSource());

    DongSanPham dong = dongSanPhamDao.findAll().stream()
        .filter(DongSanPham::trangThaiKinhDoanh)
        .findFirst()
        .orElseThrow();
    NhaCungCap nhaCungCap = nhaCungCapDao.findAll().stream().findFirst().orElseThrow();

    String serial = "UC008-HANGLOI-" + System.nanoTime();
    int tonBanDau = dongSanPhamDao.findById(dong.maDongSP()).orElseThrow().soLuongTon();

    try {
      SanPhamController.KetQua<SanPham> ketQua = controller.themMay(
          serial,
          nhaCungCap.maNCC(),
          dong.maDongSP(),
          new BigDecimal("1000000"),
          LocalDate.now(),
          TrangThaiSanPham.HANG_LOI);

      assertTrue(ketQua.thanhCong(), ketQua.thongBao());
      assertNotNull(ketQua.duLieu());
      assertEquals(serial, ketQua.duLieu().soSerial());

      DongSanPham sauKhiThem = dongSanPhamDao.findById(dong.maDongSP()).orElseThrow();
      assertEquals(tonBanDau, sauKhiThem.soLuongTon(),
          "Máy HANG_LOI không được tính vào số lượng tồn (RB37)");
    } finally {
      serialsCanXoa.add(serial);
      dongCanReset.add(dong.maDongSP());
      tonCu.add(tonBanDau);
    }
  }

  @Test
  @DisplayName("Nhập tệp mẫu sản phẩm tăng đúng tồn theo dòng và dọn bằng trigger")
  void nhapDanhSach_thanhCong() throws Exception {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");
    var ds = ConnectDB.getDataSource();
    var sanPhamDao = new SanPhamImpl(ds);
    var dongDao = new DongSanPhamImpl(ds);
    var controller = new SanPhamController(sanPhamDao, dongDao, new NhaCungCapImpl(ds), ds);
    File tep = new File("docs/test-data/test_nhap_san_pham_hop_le.xlsx");
    var doc = ExcelImporter.doc(tep, SanPhamController.specNhapSanPham());
    assertTrue(doc.hopLe(), () -> doc.loi().toString());
    assertEquals(8, doc.dong().size());

    var serials = new ArrayList<String>();
    var tonTruoc = new HashMap<String, Integer>();
    var soMayTheoDong = new HashMap<String, Integer>();
    for (var dong : doc.dong()) {
      String serial = (String) dong.giaTri().get("Số serial");
      String maDong = (String) dong.giaTri().get("Mã dòng sản phẩm");
      Assumptions.assumeFalse(sanPhamDao.existsSerial(serial), "Serial mẫu đã được nhập: " + serial);
      serials.add(serial);
      tonTruoc.put(maDong, dongDao.findById(maDong).orElseThrow().soLuongTon());
      soMayTheoDong.merge(maDong, 1, Integer::sum);
    }

    try {
      var ketQua = controller.nhapDanhSach(tep);
      assertTrue(ketQua.thanhCong(), ketQua.thongBao());
      assertEquals(8, ketQua.duLieu().soDong());
      assertEquals("Nhập 8 sản phẩm thành công", ketQua.thongBao());
      for (String serial : serials) {
        var may = sanPhamDao.findBySerial(serial).orElseThrow();
        assertEquals(TrangThaiSanPham.SAN_SANG_BAN, may.trangThai());
      }
      for (String maDong : tonTruoc.keySet()) {
        assertEquals(tonTruoc.get(maDong) + soMayTheoDong.get(maDong),
            dongDao.findById(maDong).orElseThrow().soLuongTon(), maDong);
      }
    } finally {
      xoaSanPhamExcel(serials);
      for (String maDong : tonTruoc.keySet()) {
        assertEquals(tonTruoc.get(maDong), dongDao.findById(maDong).orElseThrow().soLuongTon(), maDong);
      }
      for (String serial : serials) {
        assertFalse(sanPhamDao.existsSerial(serial), serial);
      }
    }
  }

  @Test
  void nhapDanhSach_tepMauLoiBaoViTriVaKhongGhiDuLieu() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");
    var ds = ConnectDB.getDataSource();
    var sanPhamDao = new SanPhamImpl(ds);
    var controller = new SanPhamController(sanPhamDao, new DongSanPhamImpl(ds), new NhaCungCapImpl(ds), ds);
    String serial = "SP-EXCEL-LOI-001";
    boolean daCo = sanPhamDao.existsSerial(serial);

    var ketQua = controller.nhapDanhSach(new File("docs/test-data/test_nhap_san_pham_loi.xlsx"));

    assertFalse(ketQua.thanhCong());
    assertTrue(ketQua.thongBao().contains("Dòng 12 (Trạng thái)"), ketQua.thongBao());
    assertEquals(daCo, sanPhamDao.existsSerial(serial));
  }

  @Test
  void nhapDanhSach_loiNghiepVuKhongLuuMayHoacTangTon(@TempDir Path thuMuc) throws Exception {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");
    var ds = ConnectDB.getDataSource();
    var sanPhamDao = new SanPhamImpl(ds);
    var dongDao = new DongSanPhamImpl(ds);
    var controller = new SanPhamController(sanPhamDao, dongDao, new NhaCungCapImpl(ds), ds);
    String maDong = "DSP-2026-000001";
    String maNcc = "NCC-2026-000001";
    String serial = "SP-EXCEL-ROLLBACK-" + java.util.UUID.randomUUID();
    String serialLoi = serial + "-LOI";
    int tonTruoc = dongDao.findById(maDong).orElseThrow().soLuongTon();
    LocalDate homNay = LocalDate.now();
    Object[] hopLe = {serial, maNcc, maDong, 12000000, homNay, null};
    var cacDongLoi = List.of(
        new Object[]{"SAM-TV-0001", maNcc, maDong, 12000000, homNay, null},
        new Object[]{serialLoi, maNcc, "DSP-2026-000039", 12000000, homNay, null},
        new Object[]{serialLoi, maNcc, maDong, 12000000, homNay.plusDays(1), null});
    var thongBao = List.of("Số serial đã tồn tại", "ngừng kinh doanh", "tương lai");

    try {
      for (int i = 0; i < cacDongLoi.size(); i++) {
        File tep = thuMuc.resolve("loi-nghiep-vu-" + i + ".xlsx").toFile();
        ExcelTemplate.xuat(tep, SanPhamController.specNhapSanPham(), List.of(hopLe, cacDongLoi.get(i)));
        var ketQua = controller.nhapDanhSach(tep);
        assertFalse(ketQua.thanhCong());
        assertTrue(ketQua.thongBao().contains(thongBao.get(i)), ketQua.thongBao());
        assertFalse(sanPhamDao.existsSerial(serial));
        assertFalse(sanPhamDao.existsSerial(serialLoi));
        assertEquals(tonTruoc, dongDao.findById(maDong).orElseThrow().soLuongTon());
      }
    } finally {
      xoaSanPhamExcel(List.of(serial, serialLoi));
    }
  }

  private static void xoaSanPhamExcel(List<String> serials) throws Exception {
    try (var conn = ConnectDB.getDataSource().getConnection();
        var stmt = conn.prepareStatement("DELETE FROM \"SanPham\" WHERE \"soSerial\" = ?")) {
      for (String serial : serials) {
        stmt.setString(1, serial);
        stmt.addBatch();
      }
      stmt.executeBatch();
    }
  }

  @Test
  @DisplayName("Không đổi được trạng thái máy bằng màn cập nhật (XBR-04)")
  void capNhatMay_khongDoiDuocTrangThai() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "Cơ sở dữ liệu không khả dụng");

    SanPhamDao sanPhamDao = new SanPhamImpl(ConnectDB.getDataSource());
    DongSanPhamDao dongSanPhamDao = new DongSanPhamImpl(ConnectDB.getDataSource());
    NhaCungCapDao nhaCungCapDao = new NhaCungCapImpl(ConnectDB.getDataSource());
    SanPhamController controller = new SanPhamController(
        sanPhamDao, dongSanPhamDao, nhaCungCapDao, ConnectDB.getDataSource());
    DongSanPham dong = dongSanPhamDao.findAll().stream()
        .filter(DongSanPham::trangThaiKinhDoanh)
        .findFirst()
        .orElseThrow();
    NhaCungCap nhaCungCap = nhaCungCapDao.findAll().stream().findFirst().orElseThrow();
    int tonBanDau = dongSanPhamDao.findById(dong.maDongSP()).orElseThrow().soLuongTon();

    String serial = "UC008-KHOATT-" + System.nanoTime();
    SanPhamController.KetQua<SanPham> taoMoi = controller.themMay(
        serial, nhaCungCap.maNCC(), dong.maDongSP(), new BigDecimal("1000000"),
        LocalDate.now(), TrangThaiSanPham.SAN_SANG_BAN);
    assertTrue(taoMoi.thanhCong(), taoMoi.thongBao());
    serialsCanXoa.add(serial);
    dongCanReset.add(dong.maDongSP());
    tonCu.add(tonBanDau);

    SanPhamController.KetQua<SanPham> ketQua = controller.capNhat(
        serial, nhaCungCap.maNCC(), dong.maDongSP(), new BigDecimal("1000000"),
        LocalDate.now(), TrangThaiSanPham.DA_BAN);

    assertTrue(!ketQua.thanhCong(), "Đổi trạng thái qua cập nhật phải bị từ chối");
    assertEquals(
        TrangThaiSanPham.SAN_SANG_BAN, sanPhamDao.findById(serial).orElseThrow().trangThai());
  }
}
