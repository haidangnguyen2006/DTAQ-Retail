-- DTAQ Retail - V19: cập nhật trên CSDL đã áp dụng V18.
-- V18 giữ checksum gốc và chỉ mục UNIQUE SĐT. Không thay đổi lịch sử Flyway.

-- Dùng NO KEY UPDATE để khóa bộ đếm theo dòng sản phẩm mà không xung đột
-- với khóa KEY SHARE do khóa ngoại đặt khi thêm hoặc chuyển máy.
-- Lệnh khóa riêng vẫn giữ snapshot đọc tồn kho mới sau khi giao dịch trước commit.
CREATE OR REPLACE FUNCTION fn_dong_san_pham_cap_nhat_ton()
RETURNS TRIGGER AS $$
DECLARE
  v_ma1 VARCHAR;
  v_ma2 VARCHAR;
BEGIN
  IF TG_OP = 'DELETE' THEN
    PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = OLD."maDongSP" FOR NO KEY UPDATE;
    UPDATE "DongSanPham" d
    SET "soLuongTon" = (
      SELECT count(*)
      FROM "SanPham" s
      WHERE s."maDongSP" = d."maDongSP"
        AND s."trangThai" = 'SAN_SANG_BAN'
    )
    WHERE d."maDongSP" = OLD."maDongSP";
    RETURN OLD;
  END IF;

  IF TG_OP = 'UPDATE' AND OLD."maDongSP" IS DISTINCT FROM NEW."maDongSP" THEN
    -- Khóa theo thứ tự từ điển để tránh deadlock khi hai giao dịch chuyển dòng ngược chiều nhau.
    v_ma1 := LEAST(OLD."maDongSP", NEW."maDongSP");
    v_ma2 := GREATEST(OLD."maDongSP", NEW."maDongSP");
    PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = v_ma1 FOR NO KEY UPDATE;
    PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = v_ma2 FOR NO KEY UPDATE;

    UPDATE "DongSanPham" d
    SET "soLuongTon" = (
      SELECT count(*)
      FROM "SanPham" s
      WHERE s."maDongSP" = d."maDongSP"
        AND s."trangThai" = 'SAN_SANG_BAN'
    )
    WHERE d."maDongSP" IN (v_ma1, v_ma2);
    RETURN NEW;
  END IF;

  PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = NEW."maDongSP" FOR NO KEY UPDATE;
  UPDATE "DongSanPham" d
  SET "soLuongTon" = (
    SELECT count(*)
    FROM "SanPham" s
    WHERE s."maDongSP" = d."maDongSP"
      AND s."trangThai" = 'SAN_SANG_BAN'
  )
  WHERE d."maDongSP" = NEW."maDongSP";
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Hiệu chỉnh dữ liệu demo của V13 theo chứng từ gốc.
UPDATE "PhieuTra" pt
SET "tienKhachDua" = ct."tienSauKhuyenMai" + ct."tienThue"
FROM "ChiTietPhieuTra" cpt
JOIN "ChiTietHoaDon" ct ON ct."maHD" = cpt."maHD" AND ct."soSerial" = cpt."soSerial"
WHERE pt."maPhieuTra" = 'PT-2026-200001' AND pt."tienKhachDua" = 20890000
  AND cpt."maPhieuTra" = pt."maPhieuTra" AND cpt."maHD" = 'HD-2026-200004'
  AND cpt."soSerial" = 'SER-2026-0102';

UPDATE "SanPham" sp
SET "soLanDoiTra" = GREATEST(sp."soLanDoiTra", (
  SELECT count(*) FROM "ChiTietPhieuTra" cpt
  JOIN "PhieuTra" pt ON pt."maPhieuTra" = cpt."maPhieuTra"
  WHERE cpt."soSerial" = sp."soSerial" AND pt."trangThaiXuLyPhieu" = 'HOAN_TAT'
))
WHERE sp."soSerial" IN ('SER-2026-0102', 'SER-2026-0103')
  AND EXISTS (
    SELECT 1 FROM "ChiTietPhieuTra" cpt
    WHERE cpt."soSerial" = sp."soSerial"
      AND cpt."maPhieuTra" IN ('PT-2026-200001', 'PT-2026-200002')
  );

INSERT INTO "SanPhamLoi" ("maLoi", "soSerial", "maPhieuTra", "moTaLoi", "ngayGhiNhan", "tinhTrangXuLy")
SELECT 'SPL-2026-200001', sp."soSerial", pt."maPhieuTra", cpt."lyDoTra", pt."ngayHoanTat", 'CHO_XU_LY'
FROM "PhieuTra" pt
JOIN "ChiTietPhieuTra" cpt ON cpt."maPhieuTra" = pt."maPhieuTra"
JOIN "SanPham" sp ON sp."soSerial" = cpt."soSerial"
WHERE pt."maPhieuTra" = 'PT-2026-200001' AND sp."soSerial" = 'SER-2026-0102'
  AND pt."ngayHoanTat" = DATE '2026-08-07' AND sp."trangThai" = 'HANG_LOI'
  AND NOT EXISTS (SELECT 1 FROM "SanPhamLoi" spl WHERE spl."soSerial" = sp."soSerial")
ON CONFLICT ("maLoi") DO NOTHING;

-- Chỉ hiệu chỉnh đúng các ngày demo gốc của V4, giữ khoảng cách đến lần xử lý.
UPDATE "SanPhamLoi" spl
SET "ngayGhiNhan" = pd."ngayHoanTat",
    "ngayCapNhap" = pd."ngayHoanTat" + (spl."ngayCapNhap" - spl."ngayGhiNhan")
FROM "PhieuDoi" pd, (VALUES
  ('SPL-2026-000006', 'PD-2026-000001', DATE '2026-02-10'),
  ('SPL-2026-000007', 'PD-2026-000002', DATE '2026-02-17'),
  ('SPL-2026-000008', 'PD-2026-000003', DATE '2026-02-24'),
  ('SPL-2026-000009', 'PD-2026-000004', DATE '2026-03-03'),
  ('SPL-2026-000010', 'PD-2026-000005', DATE '2026-03-10')
) AS mau(ma_loi, ma_phieu, ngay_cu)
WHERE spl."maLoi" = mau.ma_loi AND spl."maPhieuDoi" = mau.ma_phieu
  AND spl."ngayGhiNhan" = mau.ngay_cu AND pd."maPhieuDoi" = mau.ma_phieu
  AND pd."trangThaiXuLyPhieu" = 'HOAN_TAT' AND pd."ngayHoanTat" > spl."ngayGhiNhan";
