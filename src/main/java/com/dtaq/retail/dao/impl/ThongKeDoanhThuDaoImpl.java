package com.dtaq.retail.dao.impl;

import com.dtaq.retail.dao.ThongKeDoanhThuDao;
import com.dtaq.retail.exception.DataAccessException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;

/** JDBC implementation UC017. Return adjustments use the original invoice snapshots. */
public final class ThongKeDoanhThuDaoImpl implements ThongKeDoanhThuDao {
  private static final String SQL_DOANH_THU =
      "SELECT hd.\"ngayLap\", ct.\"maDongSP\", dsp.\"tenDongSP\","
          + " COALESCE(dm.\"tenDanhMuc\", 'Chưa phân loại'), NULL::VARCHAR,"
          + " SUM(ct.\"tienSauKhuyenMai\"), SUM(ct.\"tienThue\")"
          + " FROM \"HoaDon\" hd JOIN \"ChiTietHoaDon\" ct ON ct.\"maHD\"=hd.\"maHD\""
          + " JOIN \"DongSanPham\" dsp ON dsp.\"maDongSP\"=ct.\"maDongSP\""
          + " LEFT JOIN \"DanhMucSanPham\" dm ON dm.\"maDanhMuc\"=dsp.\"maDanhMuc\""
          + " WHERE hd.\"trangThaiThanhToan\"=true AND hd.\"ngayLap\" BETWEEN ? AND ?"
          + " GROUP BY hd.\"ngayLap\", ct.\"maDongSP\", dsp.\"tenDongSP\", dm.\"tenDanhMuc\""
          + " ORDER BY 1,3";

  private static final String SQL_DIEU_CHINH =
      "SELECT daTra.\"ngayHoanTat\", ct.\"maDongSP\", dsp.\"tenDongSP\","
          + " COALESCE(dm.\"tenDanhMuc\", 'Chưa phân loại'),"
          + " daTra.\"maPhieuTra\", -ct.\"tienSauKhuyenMai\", -ct.\"tienThue\""
          + " FROM (SELECT DISTINCT ON (cpt.\"maHD\", cpt.\"soSerial\")"
          + "   cpt.\"maHD\", cpt.\"soSerial\", pt.\"maPhieuTra\", pt.\"ngayHoanTat\""
          + "   FROM \"PhieuTra\" pt"
          + "   JOIN \"ChiTietPhieuTra\" cpt ON cpt.\"maPhieuTra\" = pt.\"maPhieuTra\""
          + "   JOIN \"HoaDon\" hd ON hd.\"maHD\" = cpt.\"maHD\""
          + "   WHERE hd.\"trangThaiThanhToan\" = true"
          + "   AND pt.\"trangThaiXuLyPhieu\" = 'HOAN_TAT'"
          + "   AND pt.\"trangThaiDuyet\" IN ('KHONG_CAN_DUYET','DA_DUYET')"
          + "   AND pt.\"ngayHoanTat\" BETWEEN ? AND ?"
          + "   ORDER BY cpt.\"maHD\", cpt.\"soSerial\", pt.\"ngayHoanTat\", pt.\"maPhieuTra\") daTra"
          + " JOIN \"ChiTietHoaDon\" ct ON ct.\"maHD\" = daTra.\"maHD\" AND ct.\"soSerial\" = daTra.\"soSerial\""
          + " JOIN \"DongSanPham\" dsp ON dsp.\"maDongSP\" = ct.\"maDongSP\""
          + " LEFT JOIN \"DanhMucSanPham\" dm ON dm.\"maDanhMuc\" = dsp.\"maDanhMuc\""
          + " UNION ALL"
          + " SELECT daDoi.\"ngayHoanTat\", ct.\"maDongSP\", dsp.\"tenDongSP\","
          + " COALESCE(dm.\"tenDanhMuc\", 'Chưa phân loại'), daDoi.\"maPhieuDoi\", 0, 0"
          + " FROM (SELECT DISTINCT ON (cpd.\"maHD\", cpd.\"soSerial\")"
          + "   cpd.\"maHD\", cpd.\"soSerial\", pd.\"maPhieuDoi\", pd.\"ngayHoanTat\""
          + "   FROM \"PhieuDoi\" pd"
          + "   JOIN \"ChiTietPhieuDoi\" cpd ON cpd.\"maPhieuDoi\" = pd.\"maPhieuDoi\""
          + "   JOIN \"HoaDon\" hd ON hd.\"maHD\" = cpd.\"maHD\""
          + "   WHERE hd.\"trangThaiThanhToan\" = true"
          + "   AND pd.\"trangThaiXuLyPhieu\" = 'HOAN_TAT'"
          + "   AND pd.\"trangThaiDuyet\" IN ('KHONG_CAN_DUYET','DA_DUYET')"
          + "   AND pd.\"ngayHoanTat\" BETWEEN ? AND ?"
          + "   ORDER BY cpd.\"maHD\", cpd.\"soSerial\", pd.\"ngayHoanTat\", pd.\"maPhieuDoi\") daDoi"
          + " JOIN \"ChiTietHoaDon\" ct ON ct.\"maHD\" = daDoi.\"maHD\" AND ct.\"soSerial\" = daDoi.\"soSerial\""
          + " JOIN \"DongSanPham\" dsp ON dsp.\"maDongSP\" = ct.\"maDongSP\""
          + " LEFT JOIN \"DanhMucSanPham\" dm ON dm.\"maDanhMuc\" = dsp.\"maDanhMuc\""
          + " ORDER BY 1,3";

  private static final String SQL_GOP_BAN_TRA =
      "SELECT hd.\"ngayLap\" AS ngay, ct.\"tienSauKhuyenMai\" AS truocThue, ct.\"tienThue\" AS thue"
          + " FROM \"HoaDon\" hd"
          + " JOIN \"ChiTietHoaDon\" ct ON ct.\"maHD\" = hd.\"maHD\""
          + " WHERE hd.\"trangThaiThanhToan\" = true AND hd.\"ngayLap\" BETWEEN ? AND ?"
          + " UNION ALL"
          + " SELECT daTra.\"ngayHoanTat\" AS ngay, -ct.\"tienSauKhuyenMai\" AS truocThue, -ct.\"tienThue\" AS thue"
          + " FROM (SELECT DISTINCT ON (cpt.\"maHD\", cpt.\"soSerial\")"
          + "   cpt.\"maHD\", cpt.\"soSerial\", pt.\"ngayHoanTat\""
          + "   FROM \"PhieuTra\" pt"
          + "   JOIN \"ChiTietPhieuTra\" cpt ON cpt.\"maPhieuTra\" = pt.\"maPhieuTra\""
          + "   JOIN \"HoaDon\" hd ON hd.\"maHD\" = cpt.\"maHD\""
          + "   WHERE hd.\"trangThaiThanhToan\" = true"
          + "   AND pt.\"trangThaiXuLyPhieu\" = 'HOAN_TAT'"
          + "   AND pt.\"trangThaiDuyet\" IN ('KHONG_CAN_DUYET','DA_DUYET')"
          + "   AND pt.\"ngayHoanTat\" BETWEEN ? AND ?"
          + "   ORDER BY cpt.\"maHD\", cpt.\"soSerial\", pt.\"ngayHoanTat\", pt.\"maPhieuTra\") daTra"
          + " JOIN \"ChiTietHoaDon\" ct ON ct.\"maHD\" = daTra.\"maHD\" AND ct.\"soSerial\" = daTra.\"soSerial\"";

  private static final String SQL_TONG_KY =
      "SELECT COALESCE(SUM(truocThue), 0), COALESCE(SUM(thue), 0) FROM (" + SQL_GOP_BAN_TRA + ") gop";

  private static final String SQL_THEO_THANG =
      "SELECT EXTRACT(YEAR FROM ngay)::INT, EXTRACT(MONTH FROM ngay)::INT,"
          + " COALESCE(SUM(truocThue), 0), COALESCE(SUM(thue), 0)"
          + " FROM (" + SQL_GOP_BAN_TRA + ") gop"
          + " GROUP BY 1, 2 ORDER BY 1, 2";

  private final DataSource dataSource;

  public ThongKeDoanhThuDaoImpl(DataSource dataSource) {
    this.dataSource = Objects.requireNonNull(dataSource);
  }

  @Override
  public List<DongDoanhThu> doanhThu(LocalDate tuNgay, LocalDate denNgay) {
    return truyVan(SQL_DOANH_THU, tuNgay, denNgay);
  }

  @Override
  public List<DongDoanhThu> dieuChinh(LocalDate tuNgay, LocalDate denNgay) {
    return truyVan(SQL_DIEU_CHINH, tuNgay, denNgay);
  }

  @Override
  public TongDoanhThu tongTrongKy(LocalDate tuNgay, LocalDate denNgay) {
    kiemTraKy(tuNgay, denNgay);
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(SQL_TONG_KY)) {
      Date tu = Date.valueOf(tuNgay);
      Date den = Date.valueOf(denNgay);
      statement.setDate(1, tu);
      statement.setDate(2, den);
      statement.setDate(3, tu);
      statement.setDate(4, den);
      try (ResultSet rs = statement.executeQuery()) {
        if (!rs.next()) {
          return TongDoanhThu.KHONG;
        }
        return new TongDoanhThu(zero(rs.getBigDecimal(1)), zero(rs.getBigDecimal(2)));
      }
    } catch (SQLException e) {
      throw new DataAccessException("Không thể tổng hợp doanh thu theo kỳ", e);
    }
  }

  @Override
  public List<DoanhThuThang> doanhThuTheoThang(int tuNam, int denNam) {
    if (denNam < tuNam) {
      throw new IllegalArgumentException("Khoảng năm không hợp lệ");
    }
    Date tu = Date.valueOf(LocalDate.of(tuNam, 1, 1));
    Date den = Date.valueOf(LocalDate.of(denNam, 12, 31));
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(SQL_THEO_THANG)) {
      statement.setDate(1, tu);
      statement.setDate(2, den);
      statement.setDate(3, tu);
      statement.setDate(4, den);
      try (ResultSet rs = statement.executeQuery()) {
        List<DoanhThuThang> result = new ArrayList<>();
        while (rs.next()) {
          result.add(new DoanhThuThang(
              rs.getInt(1),
              rs.getInt(2),
              zero(rs.getBigDecimal(3)),
              zero(rs.getBigDecimal(4))));
        }
        return result;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Không thể tải doanh thu theo tháng nhiều năm", e);
    }
  }

  private List<DongDoanhThu> truyVan(String sql, LocalDate tuNgay, LocalDate denNgay) {
    kiemTraKy(tuNgay, denNgay);
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setDate(1, Date.valueOf(tuNgay));
      statement.setDate(2, Date.valueOf(denNgay));
      if (sql == SQL_DIEU_CHINH) {
        statement.setDate(3, Date.valueOf(tuNgay));
        statement.setDate(4, Date.valueOf(denNgay));
      }
      try (ResultSet resultSet = statement.executeQuery()) {
        List<DongDoanhThu> result = new ArrayList<>();
        while (resultSet.next()) {
          result.add(new DongDoanhThu(
              resultSet.getObject(1, LocalDate.class),
              resultSet.getString(2),
              resultSet.getString(3),
              resultSet.getString(4),
              resultSet.getString(5),
              resultSet.getBigDecimal(6),
              resultSet.getBigDecimal(7)));
        }
        return result;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Không thể tải thống kê doanh thu", e);
    }
  }

  private static void kiemTraKy(LocalDate tuNgay, LocalDate denNgay) {
    if (tuNgay == null || denNgay == null || denNgay.isBefore(tuNgay)) {
      throw new IllegalArgumentException("Kỳ báo cáo không hợp lệ");
    }
  }

  private static BigDecimal zero(BigDecimal v) {
    return v == null ? BigDecimal.ZERO : v;
  }
}
