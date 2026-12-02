package com.dtaq.retail.dao.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dtaq.retail.util.MaGenerator;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;

/** Tạo bản ghi kiểm thử trong giao dịch của bài test để có thể rollback cả phiếu và quyết định. */
final class PhieuDuyetDbFixture {

  private PhieuDuyetDbFixture() {}

  static String taoPhieuTra(Connection conn) throws SQLException {
    String maPhieu = MaGenerator.next(conn, "PhieuTra", "maPhieuTra", "PT");
    String phieuNguon = "PT-2026-000010";
    insert(conn, """
        INSERT INTO "PhieuTra" ("maPhieuTra", "nhanVienLap", "hoaDon", "ngayTao",
            "trangThaiDuyet", "trangThaiXuLyPhieu", "tienKhachDua")
        SELECT ?, "nhanVienLap", "hoaDon", "ngayTao", 'CHO_DUYET', 'CHO_XU_LY', "tienKhachDua"
        FROM "PhieuTra" WHERE "maPhieuTra" = ?
        """, maPhieu, phieuNguon);
    insert(conn, """
        INSERT INTO "ChiTietPhieuTra" ("maPhieuTra", "maHD", "soSerial",
            "tinhTrangHangTra", "lyDoTra")
        SELECT ?, "maHD", "soSerial", "tinhTrangHangTra", "lyDoTra"
        FROM "ChiTietPhieuTra" WHERE "maPhieuTra" = ?
        """, maPhieu, phieuNguon);
    return maPhieu;
  }

  static String taoPhieuDoi(Connection conn) throws SQLException {
    String maPhieu = MaGenerator.next(conn, "PhieuDoi", "maPhieuDoi", "PD");
    String phieuNguon = "PD-2026-000008";
    insert(conn, """
        INSERT INTO "PhieuDoi" ("maPhieuDoi", "nhanVienLap", "hoaDon", "ngayTao",
            "trangThaiDuyet", "trangThaiXuLyPhieu", "tienKhachDuaThem", "tienChenhLech")
        SELECT ?, "nhanVienLap", "hoaDon", "ngayTao", 'CHO_DUYET', 'CHO_XU_LY',
            "tienKhachDuaThem", "tienChenhLech"
        FROM "PhieuDoi" WHERE "maPhieuDoi" = ?
        """, maPhieu, phieuNguon);
    insert(conn, """
        INSERT INTO "ChiTietPhieuDoi" ("maPhieuDoi", "maHD", "soSerial",
            "tinhTrangHangTra", "lyDoDoi", "chiTietSanPhamDoi")
        SELECT ?, "maHD", "soSerial", "tinhTrangHangTra", "lyDoDoi", "chiTietSanPhamDoi"
        FROM "ChiTietPhieuDoi" WHERE "maPhieuDoi" = ?
        """, maPhieu, phieuNguon);
    return maPhieu;
  }

  private static void insert(Connection conn, String sql, String maPhieu, String phieuNguon)
      throws SQLException {
    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
      stmt.setString(1, maPhieu);
      stmt.setString(2, phieuNguon);
      assertEquals(1, stmt.executeUpdate(), "Thiếu dữ liệu gốc cho fixture " + phieuNguon);
    }
  }

  /** DAO được đóng mỗi lượt mượn kết nối, còn lớp kiểm thử sở hữu giao dịch thật. */
  static DataSource nguonCungGiaoDich(Connection conn) {
    Connection luotMuon = (Connection) Proxy.newProxyInstance(
        Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
        (proxy, method, args) -> {
          if (method.getName().equals("close")) {
            return null;
          }
          try {
            return method.invoke(conn, args);
          } catch (InvocationTargetException e) {
            throw e.getCause();
          }
        });
    return (DataSource) Proxy.newProxyInstance(
        DataSource.class.getClassLoader(), new Class<?>[] {DataSource.class},
        (proxy, method, args) -> {
          if (method.getName().equals("getConnection") && method.getParameterCount() == 0) {
            return luotMuon;
          }
          throw new UnsupportedOperationException(method.getName());
        });
  }
}
