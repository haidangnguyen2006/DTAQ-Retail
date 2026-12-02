package com.dtaq.retail.dao.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.config.ConnectDB;
import com.dtaq.retail.dao.PhieuDuyet;
import com.dtaq.retail.entity.TrangThaiDuyet;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Kiểm thử tích hợp {@link PhieuDoiDaoImpl} trên cơ sở dữ liệu PostgreSQL (dữ liệu seed V4).
 */
class PhieuDoiDaoImplTest {

  private static final String MA_NV_DUYET = "NVQUANLY-2026-001";
  private static final LocalDate NGAY_DUYET = LocalDate.of(2026, 11, 4);

  private PhieuDoiDaoImpl dao;
  private Connection ketNoi;

  @BeforeEach
  void setUp() throws SQLException {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "no database available");
    ketNoi = ConnectDB.getDataSource().getConnection();
    ketNoi.setAutoCommit(false);
    dao = new PhieuDoiDaoImpl(PhieuDuyetDbFixture.nguonCungGiaoDich(ketNoi));
  }

  @AfterEach
  void tearDown() throws SQLException {
    if (ketNoi != null) {
      try (Connection conn = ketNoi) {
        conn.rollback();
      }
    }
  }

  @Test
  @DisplayName("findChoDuyet lọc phiếu và sắp xếp theo ngày tạo, mã phiếu")
  void findChoDuyetLocVaSapXep() throws SQLException {
    String maChoDuyet = PhieuDuyetDbFixture.taoPhieuDoi(ketNoi);
    String maTuChoi = PhieuDuyetDbFixture.taoPhieuDoi(ketNoi);
    assertTrue(dao.capNhatQuyetDinh(
        maTuChoi, TrangThaiDuyet.TU_CHOI, MA_NV_DUYET, NGAY_DUYET, "Lý do kiểm thử"));

    List<PhieuDuyet> danhSach = dao.findChoDuyet();
    var thuTu = Comparator.comparing(PhieuDuyet::ngayTao).thenComparing(PhieuDuyet::maPhieu);
    assertEquals(danhSach.stream().sorted(thuTu).toList(), danhSach);
    assertTrue(danhSach.stream().allMatch(phieu -> phieu.loai() == PhieuDuyet.LoaiPhieu.PHIEU_DOI));
    assertFalse(danhSach.stream().anyMatch(phieu -> maTuChoi.equals(phieu.maPhieu())));

    PhieuDuyet phieu = danhSach.stream()
        .filter(dong -> maChoDuyet.equals(dong.maPhieu())).findFirst().orElseThrow();
    assertEquals("HD-2026-000020", phieu.maHDGoc());
    assertEquals(0, BigDecimal.ZERO.compareTo(phieu.hoanDuKien()));
    assertEquals(LocalDate.of(2026, 6, 4), phieu.ngayTao());
    assertNotNull(phieu.tenKhachHang());
    assertFalse(phieu.tenKhachHang().isBlank(), "Phải nạp họ tên khách hàng");
    assertNotNull(phieu.soDienThoai());
    assertFalse(phieu.soDienThoai().isBlank(), "Phải nạp số điện thoại khách hàng");
    assertNotNull(phieu.tenNhanVienLap());
    assertFalse(phieu.tenNhanVienLap().isBlank(), "Phải nạp họ tên nhân viên lập phiếu");
    assertTrue(phieu.lyDo().contains("chờ xử lý"));
  }

  @Test
  @DisplayName("capNhatQuyetDinh chỉ ghi được khi phiếu đổi vẫn còn chờ duyệt")
  void capNhatQuyetDinhChiGhiKhiConChoDuyet() throws SQLException {
    String maPhieu = PhieuDuyetDbFixture.taoPhieuDoi(ketNoi);

    boolean lanDau = dao.capNhatQuyetDinh(
        maPhieu, TrangThaiDuyet.DA_DUYET, MA_NV_DUYET, NGAY_DUYET, "Ý kiến kiểm tra");
    assertTrue(lanDau, "Lần duyệt đầu tiên phải cập nhật đúng một dòng");

    var sauDuyet = dao.findById(maPhieu).orElseThrow();
    assertEquals(TrangThaiDuyet.DA_DUYET, sauDuyet.trangThaiDuyet());
    assertEquals(MA_NV_DUYET, sauDuyet.nhanVienDuyet().maNV());
    assertEquals(NGAY_DUYET, sauDuyet.ngayDuyet());
    assertEquals("Ý kiến kiểm tra", sauDuyet.lyDoDuyet());

    boolean lanHai = dao.capNhatQuyetDinh(
        maPhieu, TrangThaiDuyet.TU_CHOI, MA_NV_DUYET, NGAY_DUYET, "Ý kiến ghi đè");
    assertFalse(lanHai, "Phiếu đã xử lý thì không được cập nhật lần nữa");

    var sauLanHai = dao.findById(maPhieu).orElseThrow();
    assertEquals(TrangThaiDuyet.DA_DUYET, sauLanHai.trangThaiDuyet(), "Quyết định đầu tiên phải được giữ nguyên");
    assertEquals("Ý kiến kiểm tra", sauLanHai.lyDoDuyet(), "Ý kiến cũ không được bị ghi đè");
  }

}
