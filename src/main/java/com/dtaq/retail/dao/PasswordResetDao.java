package com.dtaq.retail.dao;

import java.time.Instant;
import java.util.Optional;

/** Lưu và quản lý phiếu đặt lại mật khẩu theo từng nhân viên. */
public interface PasswordResetDao {

  /**
   * Phiếu đặt lại mật khẩu của một nhân viên.
   *
   * @param maNV mã nhân viên
   * @param codeHash mã đặt lại đã băm
   * @param createdAt thời điểm tạo phiếu
   * @param expiresAt thời điểm hết hạn
   * @param soLanThu số lần nhập sai đã ghi nhận
   * @param lastSentAt thời điểm gửi mã gần nhất
   */
  record Ticket(
      String maNV,
      String codeHash,
      Instant createdAt,
      Instant expiresAt,
      int soLanThu,
      Instant lastSentAt) {}

  /** Ghi phiếu mới nếu tài khoản đã qua thời gian chờ gửi lại. */
  boolean saveTicket(Ticket ticket);

  /** Tìm phiếu đang lưu của nhân viên. */
  Optional<Ticket> findTicket(String maNV);

  /** Tăng số lần thử của đúng phiếu, trả về 0 nếu phiếu đã bị xóa hoặc thay thế. */
  int incrementAttempts(Ticket ticket);

  /** Xóa đúng phiếu đã đọc hoặc đã gửi. */
  void deleteTicket(Ticket ticket);

  /** Dùng một lần đúng phiếu còn hiệu lực để đổi mật khẩu của tài khoản đang hoạt động. */
  boolean consume(Ticket ticket, String newPasswordHash, Instant now);
}
