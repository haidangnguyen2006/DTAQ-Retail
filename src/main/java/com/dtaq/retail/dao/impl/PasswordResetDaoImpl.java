package com.dtaq.retail.dao.impl;

import com.dtaq.retail.dao.PasswordResetDao;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.util.OtpCodes;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import javax.sql.DataSource;

/** Triển khai JDBC của {@link PasswordResetDao} trên bảng {@code "DatLaiMatKhau"}. */
public class PasswordResetDaoImpl implements PasswordResetDao {

  private static final String SAVE_TICKET =
      "INSERT INTO \"DatLaiMatKhau\""
          + " (\"maNV\", \"maBam\", \"taoLuc\", \"hetHanLuc\", \"soLanThu\", \"lanGuiCuoi\")"
          + " VALUES (?, ?, ?, ?, ?, ?)"
          + " ON CONFLICT (\"maNV\") DO UPDATE SET"
          + " \"maBam\" = EXCLUDED.\"maBam\","
          + " \"taoLuc\" = EXCLUDED.\"taoLuc\","
          + " \"hetHanLuc\" = EXCLUDED.\"hetHanLuc\","
          + " \"soLanThu\" = EXCLUDED.\"soLanThu\","
          + " \"lanGuiCuoi\" = EXCLUDED.\"lanGuiCuoi\""
          + " WHERE \"DatLaiMatKhau\".\"lanGuiCuoi\" <= ?";

  private static final String SELECT_TICKET =
      "SELECT \"maNV\", \"maBam\", \"taoLuc\", \"hetHanLuc\", \"soLanThu\", \"lanGuiCuoi\""
          + " FROM \"DatLaiMatKhau\" WHERE \"maNV\" = ?";

  private static final String DIEU_KIEN_PHIEU =
      " WHERE \"maNV\" = ? AND \"maBam\" = ? AND \"taoLuc\" = ?";

  private static final String INCREMENT_ATTEMPTS =
      "UPDATE \"DatLaiMatKhau\" SET \"soLanThu\" = \"soLanThu\" + 1"
          + DIEU_KIEN_PHIEU + " AND \"soLanThu\" < ? RETURNING \"soLanThu\"";

  private static final String DELETE_TICKET = "DELETE FROM \"DatLaiMatKhau\"" + DIEU_KIEN_PHIEU;

  private static final String CONSUME_TICKET = DELETE_TICKET
      + " AND \"soLanThu\" < ? AND \"hetHanLuc\" > ?";

  private static final String UPDATE_MAT_KHAU =
      "UPDATE \"NhanVien\" SET \"matKhau\" = ? WHERE \"maNV\" = ? AND \"trangThaiHoatDong\"";

  private final DataSource dataSource;

  /**
   * Khởi tạo DAO với nguồn dữ liệu dùng chung của ứng dụng.
   *
   * @param dataSource nguồn dữ liệu dùng chung; không được {@code null}
   */
  public PasswordResetDaoImpl(DataSource dataSource) {
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
  }

  @Override
  public boolean saveTicket(Ticket ticket) {
    Objects.requireNonNull(ticket, "ticket");
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(SAVE_TICKET)) {
      statement.setString(1, ticket.maNV());
      statement.setString(2, ticket.codeHash());
      setInstant(statement, 3, ticket.createdAt());
      setInstant(statement, 4, ticket.expiresAt());
      statement.setInt(5, ticket.soLanThu());
      setInstant(statement, 6, ticket.lastSentAt());
      setInstant(statement, 7, ticket.lastSentAt().minus(OtpCodes.THOI_GIAN_CHO_GUI_LAI));
      return statement.executeUpdate() == 1;
    } catch (SQLException e) {
      throw new DataAccessException("Không thể lưu phiếu đặt lại mật khẩu", e);
    }
  }

  @Override
  public Optional<Ticket> findTicket(String maNV) {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(SELECT_TICKET)) {
      statement.setString(1, maNV);
      try (ResultSet resultSet = statement.executeQuery()) {
        if (!resultSet.next()) {
          return Optional.empty();
        }
        return Optional.of(new Ticket(
            resultSet.getString("maNV"),
            resultSet.getString("maBam"),
            getInstant(resultSet, "taoLuc"),
            getInstant(resultSet, "hetHanLuc"),
            resultSet.getInt("soLanThu"),
            getInstant(resultSet, "lanGuiCuoi")));
      }
    } catch (SQLException e) {
      throw new DataAccessException("Không thể tra cứu phiếu đặt lại mật khẩu", e);
    }
  }

  @Override
  public int incrementAttempts(Ticket ticket) {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(INCREMENT_ATTEMPTS)) {
      datDinhDanh(statement, ticket);
      statement.setInt(4, OtpCodes.SO_LAN_THU_TOI_DA);
      try (ResultSet rs = statement.executeQuery()) {
        return rs.next() ? rs.getInt(1) : 0;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Không thể cập nhật số lần thử đặt lại mật khẩu", e);
    }
  }

  @Override
  public void deleteTicket(Ticket ticket) {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement(DELETE_TICKET)) {
      datDinhDanh(statement, ticket);
      statement.executeUpdate();
    } catch (SQLException e) {
      throw new DataAccessException("Không thể xóa phiếu đặt lại mật khẩu", e);
    }
  }

  @Override
  public boolean consume(Ticket ticket, String newPasswordHash, Instant now) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      try (PreparedStatement claim = connection.prepareStatement(CONSUME_TICKET);
          PreparedStatement update = connection.prepareStatement(UPDATE_MAT_KHAU)) {
        datDinhDanh(claim, ticket);
        claim.setInt(4, OtpCodes.SO_LAN_THU_TOI_DA);
        setInstant(claim, 5, now);
        if (claim.executeUpdate() != 1) {
          connection.rollback();
          return false;
        }
        update.setString(1, newPasswordHash);
        update.setString(2, ticket.maNV());
        if (update.executeUpdate() != 1) {
          connection.rollback();
          return false;
        }
        connection.commit();
        return true;
      } catch (SQLException | RuntimeException e) {
        try {
          connection.rollback();
        } catch (SQLException rollbackError) {
          e.addSuppressed(rollbackError);
        }
        throw e;
      }
    } catch (SQLException e) {
      throw new DataAccessException("Không thể hoàn tất đặt lại mật khẩu", e);
    }
  }

  private static void datDinhDanh(PreparedStatement statement, Ticket ticket) throws SQLException {
    statement.setString(1, ticket.maNV());
    statement.setString(2, ticket.codeHash());
    setInstant(statement, 3, ticket.createdAt());
  }

  private static void setInstant(PreparedStatement statement, int index, Instant instant)
      throws SQLException {
    statement.setObject(index, OffsetDateTime.ofInstant(instant, ZoneOffset.UTC));
  }

  private static Instant getInstant(ResultSet resultSet, String column) throws SQLException {
    return resultSet.getObject(column, OffsetDateTime.class).toInstant();
  }
}
