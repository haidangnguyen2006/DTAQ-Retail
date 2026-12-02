package com.dtaq.retail.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Chạy V1–V22 trong schema riêng và rollback toàn bộ, kể cả khi assertion thất bại. */
class V22SimulationMigrationTest {
  private static final Pattern VERSION = Pattern.compile("V(\\d+)__.*\\.sql");

  @Test
  void simulationPreservesSerialMoneyAndSeasonalInvariants() throws Exception {
    Assumptions.assumeTrue("jdbc:postgresql://127.0.0.1:55476/dtaq_w6_test"
        .equals(System.getenv("DTAQ_DB_URL")), "Cần chủ động chọn DB test W6");
    try (Connection conn = ConnectDB.getDataSource().getConnection()) {
      assertEquals("dtaq_w6_test", scalarText(conn, "SELECT current_database()"));
      conn.setAutoCommit(false);
      try {
        String schema = "v22_" + UUID.randomUUID().toString().replace("-", "");
        try (var stmt = conn.createStatement()) {
          stmt.execute("CREATE SCHEMA " + schema);
          stmt.execute("SET LOCAL search_path TO " + schema);
        }
        try (var files = Files.list(Path.of("src/main/resources/db/migration"))) {
          var migrations = files.filter(p -> VERSION.matcher(p.getFileName().toString()).matches())
              .filter(p -> version(p) <= 22).sorted(Comparator.comparingInt(V22SimulationMigrationTest::version)).toList();
          assertEquals(22, migrations.size());
          for (var migration : migrations) {
            try (var stmt = conn.createStatement()) {
              stmt.execute(Files.readString(migration, StandardCharsets.UTF_8));
            }
          }
        }
        assertEquals(2000, count(conn, "SELECT count(*) FROM \"KhachHang\" WHERE \"maKH\" BETWEEN 'KH-2026-220001' AND 'KH-2026-222000'"));
        assertEquals(3747, count(conn, "SELECT count(DISTINCT invoice) FROM v22_sale"));
        assertEquals(4507, count(conn, "SELECT count(*) FROM v22_sale"));
        assertEquals(4725, count(conn, "SELECT count(*) FROM v22_stock"));
        assertEquals(218, count(conn, "SELECT count(*) FROM v22_stock WHERE status='SAN_SANG_BAN'"));
        assertEquals(73, count(conn, "SELECT count(*) FROM v22_return"));
        assertEquals(221, count(conn, "SELECT count(*) FROM v22_receipt"));
        assertEquals("2026-12-02", scalarText(conn, "SELECT max(sold)::text FROM v22_sale"));
        assertTrue(count(conn, "SELECT count(*) FROM v22_sale WHERE sold='2026-12-02'") > 0);
        assertEquals(0, count(conn, "SELECT count(*) FROM v22_sale WHERE sold>'2026-12-02' OR received>sold"));
        assertEquals(0, count(conn, "SELECT count(*) FROM v22_sale WHERE sold BETWEEN '2026-02-16' AND '2026-02-19'"));
        assertEquals(0, count(conn, "SELECT count(*) FROM v22_receipt WHERE day BETWEEN '2026-02-16' AND '2026-02-19'"));
        assertEquals(0, count(conn, "SELECT count(*) FROM v22_return WHERE returned BETWEEN '2026-02-16' AND '2026-02-19'"));
        assertEquals(0, count(conn, """
            SELECT count(*) FROM (
              SELECT received, lag(received) OVER(PARTITION BY model ORDER BY seq) AS previous
              FROM v22_sale
            ) fifo WHERE received<previous
            """));
        assertTrue(count(conn, "SELECT count(*) FROM v22_sale WHERE extract(month FROM sold)=5")
            > count(conn, "SELECT count(*) FROM v22_sale WHERE extract(month FROM sold)=3"));
        assertTrue(count(conn, "SELECT count(*) FROM v22_sale WHERE extract(month FROM sold)=11")
            > count(conn, "SELECT count(*) FROM v22_sale WHERE extract(month FROM sold)=10"));
        assertTrue(count(conn, "SELECT count(*) FROM v22_stock WHERE status='SAN_SANG_BAN' AND receipt<'2026-06-01'") > 0);
        assertTrue(count(conn, "SELECT count(*) FROM v22_sale WHERE campaign IS NOT NULL") > 0);
        // Các assertion tài chính, phê duyệt, tồn và liên kết KM cũng nằm cuối migration.
        assertEquals(0, count(conn, """
            SELECT count(*) FROM "ChiTietHoaDon" ct JOIN v22_sale s
              ON ct."maHD"=s.invoice AND ct."soSerial"=s.serial
            WHERE ct."tienKhuyenMaiThucTe"<>round(ct."tienTruocKhuyenMai"*coalesce(ct."tyLeGiamTaiLucBan",0)/100)
              OR ct."tienThue"<>round(ct."tienSauKhuyenMai"*ct."thueSuatTaiLucBan"/100)
            """));
      } finally {
        conn.rollback();
      }
    }
  }

  private static int version(Path path) {
    var matcher = VERSION.matcher(path.getFileName().toString());
    if (!matcher.matches()) throw new IllegalArgumentException(path.toString());
    return Integer.parseInt(matcher.group(1));
  }

  private static long count(Connection conn, String sql) throws SQLException {
    try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(sql)) {
      assertTrue(rs.next());
      return rs.getLong(1);
    }
  }

  private static String scalarText(Connection conn, String sql) throws SQLException {
    try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(sql)) {
      assertTrue(rs.next());
      return rs.getString(1);
    }
  }
}
