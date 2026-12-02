-- Đổi tên mặc định của tài khoản quản lý mẫu nếu tên đó vẫn đang được dùng.
UPDATE "NhanVien"
SET "hoTen" = 'Nguyễn Hải Đăng'
WHERE "maNV" = 'NVQUANLY-2026-001'
  AND "tenDangNhap" = 'NVQL2026001'
  AND "hoTen" = 'Đăng quản lý';
