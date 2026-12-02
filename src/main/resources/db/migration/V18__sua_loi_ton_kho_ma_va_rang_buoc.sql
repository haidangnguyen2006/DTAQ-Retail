-- DTAQ Retail - V18: sửa lỗi đồng thời trigger tồn kho (RB37), chống tái sử dụng mã đã xóa (RB02),
-- duy nhất SĐT khách hàng, ràng buộc duyệt phiếu hoàn tất (RB54/RB56) và TIMESTAMPTZ cho lịch sử sao lưu.

-- 1) Sửa race condition READ COMMITTED (EvalPlanQual) trong trigger cập nhật DongSanPham.soLuongTon (RB37).
-- Khóa dòng DongSanPham ở một câu lệnh riêng (FOR UPDATE) trước khi chạy UPDATE đếm lại từ SanPham
-- để PostgreSQL lấy snapshot mới sau khi giao dịch trước đã commit.
CREATE OR REPLACE FUNCTION fn_dong_san_pham_cap_nhat_ton()
RETURNS TRIGGER AS $$
DECLARE
  v_ma1 VARCHAR;
  v_ma2 VARCHAR;
BEGIN
  IF TG_OP = 'DELETE' THEN
    PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = OLD."maDongSP" FOR UPDATE;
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
    PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = v_ma1 FOR UPDATE;
    PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = v_ma2 FOR UPDATE;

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

  PERFORM 1 FROM "DongSanPham" WHERE "maDongSP" = NEW."maDongSP" FOR UPDATE;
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

DROP TRIGGER IF EXISTS trg_sanpham_cap_nhat_ton ON "SanPham";
CREATE TRIGGER trg_sanpham_cap_nhat_ton
  AFTER INSERT OR DELETE OR UPDATE OF "trangThai", "maDongSP" ON "SanPham"
  FOR EACH ROW
  EXECUTE FUNCTION fn_dong_san_pham_cap_nhat_ton();

-- Đồng bộ lại bộ đếm tồn kho phòng trường hợp dữ liệu trước đó đã bị lệch.
UPDATE "DongSanPham" d
SET "soLuongTon" = (
  SELECT count(*)
  FROM "SanPham" s
  WHERE s."maDongSP" = d."maDongSP"
    AND s."trangThai" = 'SAN_SANG_BAN'
);

-- 2) Bảng lưu mốc số thứ tự cao nhất của mã đã bị xóa để MaGenerator không bao giờ tái sử dụng mã (RB02).
-- Không dùng PostgreSQL SEQUENCE/IDENTITY/DEFAULT; việc sinh mã vẫn do tầng ứng dụng (MaGenerator) thực hiện.
CREATE TABLE IF NOT EXISTS "BoDemMa" (
  "bang" VARCHAR(64) NOT NULL,
  "tienTo" VARCHAR(32) NOT NULL,
  "nam" INTEGER NOT NULL,
  "soCuoi" BIGINT NOT NULL,
  CONSTRAINT pk_bodemma PRIMARY KEY ("bang", "tienTo", "nam"),
  CONSTRAINT ck_bodemma_socuoi CHECK ("soCuoi" >= 0)
);

CREATE OR REPLACE FUNCTION fn_danhmuc_luu_moc_ma_da_xoa()
RETURNS TRIGGER AS $$
DECLARE
  v_phan TEXT[];
  v_nam INTEGER;
  v_so BIGINT;
BEGIN
  v_phan := regexp_match(OLD."maDanhMuc", '^([A-Z][A-Z0-9]*)-([0-9]{4})-([0-9]+)$');
  IF v_phan IS NOT NULL THEN
    v_nam := v_phan[2]::INTEGER;
    v_so := v_phan[3]::BIGINT;
    INSERT INTO "BoDemMa" ("bang", "tienTo", "nam", "soCuoi")
    VALUES ('DanhMucSanPham', v_phan[1], v_nam, v_so)
    ON CONFLICT ("bang", "tienTo", "nam")
    DO UPDATE SET "soCuoi" = GREATEST("BoDemMa"."soCuoi", EXCLUDED."soCuoi");
  END IF;
  RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_danhmuc_luu_moc_ma_da_xoa ON "DanhMucSanPham";
CREATE TRIGGER trg_danhmuc_luu_moc_ma_da_xoa
  BEFORE DELETE ON "DanhMucSanPham"
  FOR EACH ROW
  EXECUTE FUNCTION fn_danhmuc_luu_moc_ma_da_xoa();

-- 3) Đảm bảo số điện thoại khách hàng duy nhất ở mức CSDL để chặn race condition khi cập nhật/thêm đồng thời.
CREATE UNIQUE INDEX IF NOT EXISTS uq_khachhang_sodienthoai
  ON "KhachHang" ("soDienThoai");

-- 4) Bổ sung ràng buộc duyệt khi hoàn tất phiếu trả và phiếu đổi (RB54, RB56).
ALTER TABLE "PhieuTra"
  DROP CONSTRAINT IF EXISTS ck_phieutra_hoantat_duyet,
  ADD CONSTRAINT ck_phieutra_hoantat_duyet
    CHECK ("trangThaiXuLyPhieu" <> 'HOAN_TAT'
           OR "trangThaiDuyet" IN ('KHONG_CAN_DUYET', 'DA_DUYET')),
  DROP CONSTRAINT IF EXISTS ck_phieutra_hoantat_nguong_duyet,
  ADD CONSTRAINT ck_phieutra_hoantat_nguong_duyet
    CHECK ("trangThaiXuLyPhieu" <> 'HOAN_TAT'
           OR "tienKhachDua" < 3000000
           OR "trangThaiDuyet" = 'DA_DUYET');

ALTER TABLE "PhieuDoi"
  DROP CONSTRAINT IF EXISTS ck_phieudoi_hoantat_duyet,
  ADD CONSTRAINT ck_phieudoi_hoantat_duyet
    CHECK ("trangThaiXuLyPhieu" <> 'HOAN_TAT'
           OR "trangThaiDuyet" IN ('KHONG_CAN_DUYET', 'DA_DUYET'));

-- 5) Chuyển cột thời điểm của lịch sử sao lưu và sự cố sức khỏe sang TIMESTAMPTZ để nhất quán múi giờ.
ALTER TABLE "LichSuSaoLuu"
  ALTER COLUMN "createdAt" TYPE TIMESTAMPTZ;

ALTER TABLE "SuCoSucKhoe"
  ALTER COLUMN "detectedAt" TYPE TIMESTAMPTZ,
  ALTER COLUMN "resolvedAt" TYPE TIMESTAMPTZ;
