-- Chuyển tên mặc định của tài khoản mẫu; giữ lại tên đã được chỉnh sau khi cài.
UPDATE "NhanVien"
SET "hoTen" = 'Nguyễn Hải Đăng'
WHERE "maNV" = 'NVBANHANG-2026-001'
  AND "tenDangNhap" = 'NVBH2026001'
  AND "hoTen" = 'Đăng bán hàng';
