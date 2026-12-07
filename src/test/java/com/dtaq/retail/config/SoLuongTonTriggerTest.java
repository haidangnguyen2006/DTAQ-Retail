package com.dtaq.retail.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Kiểm thử trigger V6 bảo vệ bất biến tồn kho RB37 trên cơ sở dữ liệu phát triển.
 *
 * <p>RB37: {@code DongSanPham.soLuongTon} phải bằng số bản ghi {@code SanPham} của dòng đó đang ở
 * trạng thái {@code SAN_SANG_BAN}. Các bài kiểm thử một giao dịch tự tạo dòng và máy rồi rollback.
 * Bài kiểm thử đồng thời commit dữ liệu kiểm thử để hai kết nối cùng thấy, rồi xóa dữ liệu đó.
 */
class SoLuongTonTriggerTest {

  private static final String MIGRATION =
      "db/migration/V6__trigger_so_luong_ton.sql";

  private Connection ketNoi;

  @BeforeAll
  static void kiemTraCsdl() {
    Assumptions.assumeTrue(ConnectDB.isAvailable(), "no database available");
  }

  @BeforeEach
  void moGiaoDich() throws SQLException, IOException {
    ketNoi = ConnectDB.getDataSource().getConnection();
    ketNoi.setAutoCommit(false);
    damBaoTrigger(ketNoi);
  }

  @AfterEach
  void hoanNguyen() throws SQLException {
    if (ketNoi == null) {
      return;
    }
    try {
      ketNoi.rollback();
    } finally {
      ketNoi.close();
      ketNoi = null;
    }
  }

  @Test
  @DisplayName("Chuyển máy SAN_SANG_BAN sang DA_BAN thì tồn giảm 1")
  void chuyenMaySangDaBanThiTonGiamMot() throws SQLException {
    String maDong = taoDongKiemThu(ketNoi);
    String serial = themMay(ketNoi, maDong, "SAN_SANG_BAN");
    int tonTruoc = tonCuaDong(maDong);

    capNhatTrangThai(serial, "DA_BAN");

    assertEquals(
        tonTruoc - 1,
        tonCuaDong(maDong),
        "RB37: soLuongTon phai giam 1 khi mot may roi khoi SAN_SANG_BAN");
    assertEquals(
        soMaySanSangBan(maDong),
        tonCuaDong(maDong),
        "RB37: soLuongTon phai bang so may SAN_SANG_BAN");
  }

  @Test
  @DisplayName("Chuyển máy DA_BAN trở lại SAN_SANG_BAN thì tồn tăng 1")
  void chuyenMayVeSanSangBanThiTonTangMot() throws SQLException {
    String maDong = taoDongKiemThu(ketNoi);
    String serial = themMay(ketNoi, maDong, "DA_BAN");
    int tonTruoc = tonCuaDong(maDong);

    capNhatTrangThai(serial, "SAN_SANG_BAN");

    assertEquals(
        tonTruoc + 1,
        tonCuaDong(maDong),
        "RB37: soLuongTon phai tang 1 khi mot may quay lai SAN_SANG_BAN");
    assertEquals(
        soMaySanSangBan(maDong),
        tonCuaDong(maDong),
        "RB37: soLuongTon phai bang so may SAN_SANG_BAN");
  }

  @Test
  @DisplayName("Thêm máy mới cập nhật tồn theo trạng thái")
  void themMayMoiCapNhatTonTheoTrangThai() throws SQLException {
    String maDong = taoDongKiemThu(ketNoi);
    int tonTruoc = tonCuaDong(maDong);

    themMay(ketNoi, maDong, "SAN_SANG_BAN");
    assertEquals(
        tonTruoc + 1,
        tonCuaDong(maDong),
        "RB37: them may SAN_SANG_BAN phai lam soLuongTon tang 1");

    int tonSauKhiThemMayBanDuoc = tonCuaDong(maDong);
    themMay(ketNoi, maDong, "HANG_LOI");
    assertEquals(
        tonSauKhiThemMayBanDuoc,
        tonCuaDong(maDong),
        "RB37: them may HANG_LOI khong duoc lam thay doi soLuongTon");
    assertEquals(
        soMaySanSangBan(maDong),
        tonCuaDong(maDong),
        "RB37: soLuongTon phai bang so may SAN_SANG_BAN");
  }

  @Test
  @DisplayName("Xóa máy SAN_SANG_BAN thì tồn giảm 1")
  void xoaMaySanSangBanThiTonGiamMot() throws SQLException {
    String maDong = taoDongKiemThu(ketNoi);
    String serial = themMay(ketNoi, maDong, "SAN_SANG_BAN");
    int tonTruoc = tonCuaDong(maDong);

    try (PreparedStatement ps =
        ketNoi.prepareStatement("DELETE FROM \"SanPham\" WHERE \"soSerial\" = ?")) {
      ps.setString(1, serial);
      assertEquals(1, ps.executeUpdate(), "phai xoa dung mot may");
    }

    assertEquals(
        tonTruoc - 1,
        tonCuaDong(maDong),
        "RB37: soLuongTon phai giam 1 khi xoa may SAN_SANG_BAN");
    assertEquals(
        soMaySanSangBan(maDong),
        tonCuaDong(maDong),
        "RB37: soLuongTon phai bang so may SAN_SANG_BAN");
  }

  @Test
  @DisplayName("RB37: hai giao dịch đồng thời bán hai serial cùng dòng không làm lệch soLuongTon")
  void haiGiaoDichDongThoiCapNhatHaiSerialKhongLamLechSoLuongTon() throws Exception {
    try (PreparedStatement ps = ketNoi.prepareStatement(
        "SELECT pg_get_functiondef('fn_dong_san_pham_cap_nhat_ton'::regproc)");
        ResultSet rs = ps.executeQuery()) {
      Assumptions.assumeTrue(
          rs.next() && (rs.getString(1).contains("FOR NO KEY UPDATE")
              || rs.getString(1).contains("FOR UPDATE")),
          "V18/V19 chưa được áp dụng");
    }

    String maDong;
    String serial1;
    String serial2;
    try (Connection setup = ConnectDB.getDataSource().getConnection()) {
      setup.setAutoCommit(false);
      maDong = taoDongKiemThu(setup);
      serial1 = themMay(setup, maDong, "SAN_SANG_BAN");
      serial2 = themMay(setup, maDong, "SAN_SANG_BAN");
      setup.commit();
    }

    try (Connection c1 = ConnectDB.getDataSource().getConnection();
        Connection c2 = ConnectDB.getDataSource().getConnection();
        var pool = java.util.concurrent.Executors.newSingleThreadExecutor()) {
      c1.setAutoCommit(false);
      c2.setAutoCommit(false);
      // c1 cập nhật serial1 trước để giữ khóa dòng DongSanPham.
      try (PreparedStatement ps = c1.prepareStatement(
          "UPDATE \"SanPham\" SET \"trangThai\" = 'DA_BAN' WHERE \"soSerial\" = ?")) {
        ps.setString(1, serial1);
        assertEquals(1, ps.executeUpdate());
      }
      var batDauC2 = new java.util.concurrent.CountDownLatch(1);
      var xongC2 = pool.submit(() -> {
        batDauC2.countDown();
        try (PreparedStatement ps = c2.prepareStatement(
            "UPDATE \"SanPham\" SET \"trangThai\" = 'DA_BAN' WHERE \"soSerial\" = ?")) {
          ps.setString(1, serial2);
          ps.executeUpdate();
        }
        c2.commit();
        return null;
      });
      assertTrue(batDauC2.await(5, java.util.concurrent.TimeUnit.SECONDS));
      Thread.sleep(150);
      c1.commit();
      xongC2.get(10, java.util.concurrent.TimeUnit.SECONDS);

      try (Connection kiemTra = ConnectDB.getDataSource().getConnection();
          PreparedStatement ps = kiemTra.prepareStatement(
              "SELECT \"soLuongTon\" FROM \"DongSanPham\" WHERE \"maDongSP\" = ?")) {
        ps.setString(1, maDong);
        try (ResultSet rs = ps.executeQuery()) {
          assertTrue(rs.next());
          assertEquals(0, rs.getInt(1),
              "RB37: sau khi bán cả 2 máy đồng thời, soLuongTon phải là 0");
        }
      }
    } finally {
      try (Connection cleanup = ConnectDB.getDataSource().getConnection()) {
        try (PreparedStatement ps = cleanup.prepareStatement(
            "DELETE FROM \"SanPham\" WHERE \"maDongSP\" = ?")) {
          ps.setString(1, maDong);
          ps.executeUpdate();
        }
        try (PreparedStatement ps = cleanup.prepareStatement(
            "DELETE FROM \"DongSanPham\" WHERE \"maDongSP\" = ?")) {
          ps.setString(1, maDong);
          ps.executeUpdate();
        }
      }
    }
  }

  private int tonCuaDong(String maDongSP) throws SQLException {
    String sql = "SELECT \"soLuongTon\" FROM \"DongSanPham\" WHERE \"maDongSP\" = ?";
    try (PreparedStatement ps = ketNoi.prepareStatement(sql)) {
      ps.setString(1, maDongSP);
      try (ResultSet rs = ps.executeQuery()) {
        assertTrue(rs.next(), "khong tim thay dong san pham " + maDongSP);
        return rs.getInt(1);
      }
    }
  }

  private int soMaySanSangBan(String maDongSP) throws SQLException {
    String sql =
        "SELECT count(*) FROM \"SanPham\" "
            + "WHERE \"maDongSP\" = ? AND \"trangThai\" = 'SAN_SANG_BAN'";
    try (PreparedStatement ps = ketNoi.prepareStatement(sql)) {
      ps.setString(1, maDongSP);
      try (ResultSet rs = ps.executeQuery()) {
        assertTrue(rs.next(), "khong dem duoc so may cua dong " + maDongSP);
        return rs.getInt(1);
      }
    }
  }

  private String taoDongKiemThu(Connection conn) throws SQLException {
    String maDong = "TEST-TRG-" + UUID.randomUUID();
    String sql =
        "INSERT INTO \"DongSanPham\" (\"maDongSP\", \"tenDongSP\", \"maDanhMuc\", \"donViTinh\", "
            + "\"soLuongTon\", \"thue\", \"donGiaBanTruocThue\", \"trangThaiKinhDoanh\") "
            + "SELECT ?, 'Dòng kiểm thử tồn kho', \"maDanhMuc\", 'Chiếc', 0, 10, 1000000, TRUE "
            + "FROM \"DanhMucSanPham\" ORDER BY \"maDanhMuc\" LIMIT 1";
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      ps.setString(1, maDong);
      assertEquals(1, ps.executeUpdate(), "can mot danh muc de tao dong san pham kiem thu");
      return maDong;
    }
  }

  private void capNhatTrangThai(String soSerial, String trangThai) throws SQLException {
    try (PreparedStatement ps =
        ketNoi.prepareStatement("UPDATE \"SanPham\" SET \"trangThai\" = ? WHERE \"soSerial\" = ?")) {
      ps.setString(1, trangThai);
      ps.setString(2, soSerial);
      assertEquals(1, ps.executeUpdate(), "phai cap nhat dung mot may");
    }
  }

  private String themMay(Connection conn, String maDongSP, String trangThai) throws SQLException {
    String soSerial = "TEST-TRG-" + UUID.randomUUID();
    String maNCC = maNhaCungCapDauTien(conn);
    String sql =
        "INSERT INTO \"SanPham\" (\"soSerial\", \"maNCC\", \"maDongSP\", \"giaNhap\", "
            + "\"ngayNhapKhoBanDau\", \"trangThai\", \"soLanDoiTra\", \"soLanSua\") "
            + "VALUES (?, ?, ?, ?, CURRENT_DATE, ?, 0, 0)";
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      ps.setString(1, soSerial);
      ps.setString(2, maNCC);
      ps.setString(3, maDongSP);
      ps.setBigDecimal(4, new BigDecimal("1000000"));
      ps.setString(5, trangThai);
      assertEquals(1, ps.executeUpdate(), "phai them dung mot may");
      return soSerial;
    }
  }

  private String maNhaCungCapDauTien(Connection conn) throws SQLException {
    String sql = "SELECT \"maNCC\" FROM \"NhaCungCap\" ORDER BY \"maNCC\" LIMIT 1";
    try (PreparedStatement ps = conn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      assertTrue(rs.next(), "khong co nha cung cap nao de gan cho may moi");
      return rs.getString(1);
    }
  }

  /**
   * Bảo đảm trigger V6 có mặt trong giao dịch hiện tại.
   *
   * <p>Cơ sở dữ liệu phát triển có thể mới ở phiên bản V5 (Flyway chỉ chạy khi khởi động ứng dụng),
   * nên nếu trigger chưa được cài đặt thì lớp kiểm thử nạp chính nội dung của file migration V6
   * trong giao dịch đang mở; rollback ở {@link #hoanNguyen()} sẽ hoàn nguyên mọi thay đổi.
   */
  private void damBaoTrigger(Connection conn) throws SQLException, IOException {
    if (triggerDaTonTai(conn)) {
      return;
    }
    for (String lenh : docCacCauLenh()) {
      try (Statement st = conn.createStatement()) {
        st.execute(lenh);
      }
    }
  }

  private boolean triggerDaTonTai(Connection conn) throws SQLException {
    String sql = "SELECT 1 FROM pg_trigger WHERE tgname = 'trg_sanpham_cap_nhat_ton'";
    try (PreparedStatement ps = conn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      return rs.next();
    }
  }

  /** Đọc file migration V6 và tách thành từng câu lệnh, bỏ qua dấu ; bên trong chuỗi và $$. */
  private List<String> docCacCauLenh() throws IOException {
    String script;
    try (InputStream in = getClass().getClassLoader().getResourceAsStream(MIGRATION)) {
      assertNotNull(in, "khong doc duoc file migration " + MIGRATION);
      script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }

    List<String> ketQua = new ArrayList<>();
    StringBuilder hienTai = new StringBuilder();
    int i = 0;
    while (i < script.length()) {
      char c = script.charAt(i);
      if (c == '-' && i + 1 < script.length() && script.charAt(i + 1) == '-') {
        int hetDong = script.indexOf('\n', i);
        i = hetDong < 0 ? script.length() : hetDong + 1;
        hienTai.append('\n');
      } else if (c == '\'') {
        int j = i + 1;
        while (j < script.length()) {
          if (script.charAt(j) == '\'') {
            if (j + 1 < script.length() && script.charAt(j + 1) == '\'') {
              j += 2;
              continue;
            }
            j++;
            break;
          }
          j++;
        }
        hienTai.append(script, i, j);
        i = j;
      } else if (c == '$' && laMoDollarQuote(script, i)) {
        String the = script.substring(i, script.indexOf('$', i + 1) + 1);
        int het = script.indexOf(the, i + the.length());
        int cuoi = het < 0 ? script.length() : het + the.length();
        hienTai.append(script, i, cuoi);
        i = cuoi;
      } else if (c == ';') {
        if (!hienTai.toString().isBlank()) {
          ketQua.add(hienTai.toString());
        }
        hienTai.setLength(0);
        i++;
      } else {
        hienTai.append(c);
        i++;
      }
    }
    if (!hienTai.toString().isBlank()) {
      ketQua.add(hienTai.toString());
    }
    return ketQua;
  }

  private boolean laMoDollarQuote(String script, int viTri) {
    int j = viTri + 1;
    while (j < script.length()
        && (Character.isLetterOrDigit(script.charAt(j)) || script.charAt(j) == '_')) {
      j++;
    }
    return j < script.length() && script.charAt(j) == '$';
  }
}
