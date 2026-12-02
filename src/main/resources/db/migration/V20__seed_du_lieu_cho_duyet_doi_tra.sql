-- Bộ chứng từ demo dùng để kiểm thử UC006/UC018 và phân trang.
CREATE TEMP TABLE seed_doi_tra_v20 ON COMMIT DROP AS
SELECT i,
       'HD-2026-' || (300000 + i) AS ma_hd,
       CASE WHEN i <= 14 THEN 'PT-2026-' || (300000 + i)
            ELSE 'PD-2026-' || (300000 + i - 14) END AS ma_phieu,
       'SER-DT-' || lpad(i::text, 4, '0') AS serial,
       'SER-DT-REP-' || lpad((i - 14)::text, 2, '0') AS serial_thay,
       'KH-2026-' || lpad(i::text, 6, '0') AS khach,
       'NVBANHANG-2026-00' || (1 + (i - 1) % 5) AS nhan_vien,
       'NCC-2026-' || lpad((1 + (i - 1) % 10)::text, 6, '0') AS ncc,
       DATE '2026-10-10' + 2 * (i - 1) - CASE WHEN i = 20 THEN 2 ELSE 0 END AS ngay_ban,
       DATE '2026-10-15' + 2 * (i - 1) AS ngay_tao,
       CASE WHEN i % 2 = 0 THEN 'HANG_LOI' ELSE 'NGUYEN_VEN' END AS tinh_trang,
       d."maDongSP" AS dong, t."maDongSP" AS dong_thay,
       d."donGiaBanTruocThue" AS gia, t."donGiaBanTruocThue" AS gia_thay,
       d."thue" AS thue,
       round(d."donGiaBanTruocThue" * d."thue" / 100) AS tien_thue,
       t."donGiaBanTruocThue" + round(t."donGiaBanTruocThue" * t."thue" / 100) AS tong_thay
FROM generate_series(1, 20) AS s(i)
JOIN "DongSanPham" d ON d."maDongSP" = 'DSP-2026-' || lpad((13 + (i - 1) % 4)::text, 6, '0')
JOIN "DongSanPham" t ON t."maDongSP" = CASE WHEN i % 2 = 0 THEN 'DSP-2026-000017' ELSE d."maDongSP" END
WHERE d."trangThaiKinhDoanh" AND t."trangThaiKinhDoanh";

INSERT INTO "SanPham" ("soSerial", "maNCC", "maDongSP", "giaNhap", "ngayNhapKhoBanDau",
                       "trangThai", "soLanDoiTra", "soLanSua")
SELECT serial, ncc, dong, round(gia * 0.7), ngay_ban - 10, 'DA_BAN', 0, 0 FROM seed_doi_tra_v20
UNION ALL
SELECT serial_thay, ncc, dong_thay, round(gia_thay * 0.7), ngay_ban - 10, 'SAN_SANG_BAN', 0, 0
FROM seed_doi_tra_v20 WHERE i > 14
ON CONFLICT DO NOTHING;

INSERT INTO "HoaDon" ("maHD", "ngayLap", "nhanVienLap", "khachHang", "trangThaiThanhToan")
SELECT ma_hd, ngay_ban, nhan_vien, khach, TRUE FROM seed_doi_tra_v20
ON CONFLICT DO NOTHING;

INSERT INTO "ChiTietHoaDon" ("maHD", "soSerial", "maDongSP", "soLuong", "donGiaBanTaiLucBan",
    "thueSuatTaiLucBan", "maKM", "tyLeGiamTaiLucBan", "tienKhuyenMaiThucTe",
    "tienTruocKhuyenMai", "tienSauKhuyenMai", "tienThue")
SELECT ma_hd, serial, dong, 1, gia, thue, NULL, NULL, 0, gia, gia, tien_thue FROM seed_doi_tra_v20
ON CONFLICT DO NOTHING;

INSERT INTO "PhieuTra" ("maPhieuTra", "nhanVienLap", "hoaDon", "ngayTao",
    "trangThaiDuyet", "trangThaiXuLyPhieu", "tienKhachDua")
SELECT ma_phieu, nhan_vien, ma_hd, ngay_tao, 'CHO_DUYET', 'CHO_XU_LY', gia + tien_thue
FROM seed_doi_tra_v20 WHERE i <= 14
ON CONFLICT DO NOTHING;

INSERT INTO "ChiTietPhieuTra" ("maPhieuTra", "maHD", "soSerial", "tinhTrangHangTra", "lyDoTra")
SELECT ma_phieu, ma_hd, serial, tinh_trang,
       (ARRAY['Công suất không phù hợp với phòng', 'Máy tự tắt sau khi khởi động',
              'Khách mua nhầm kích cỡ, còn nguyên hộp', 'Quạt dàn lạnh phát tiếng kêu bất thường',
              'Khách đổi ý, máy còn nguyên tem', 'Điều khiển không kết nối được'])[1 + (i - 1) % 6]
FROM seed_doi_tra_v20 WHERE i <= 14
ON CONFLICT DO NOTHING;

INSERT INTO "PhieuDoi" ("maPhieuDoi", "nhanVienLap", "hoaDon", "ngayTao",
    "trangThaiDuyet", "trangThaiXuLyPhieu", "tienKhachDuaThem", "tienChenhLech")
SELECT ma_phieu, nhan_vien, ma_hd, ngay_tao, 'CHO_DUYET', 'CHO_XU_LY', 0, tong_thay - gia - tien_thue
FROM seed_doi_tra_v20 WHERE i > 14
ON CONFLICT DO NOTHING;

INSERT INTO "ChiTietPhieuDoi" ("maPhieuDoi", "maHD", "soSerial", "tinhTrangHangTra", "lyDoDoi",
                             "chiTietSanPhamDoi")
SELECT ma_phieu, ma_hd, serial, tinh_trang,
       CASE WHEN tinh_trang = 'HANG_LOI' THEN 'Máy báo lỗi khi vận hành, khách chọn máy giá thấp hơn'
            ELSE 'Máy nguyên vẹn, khách muốn đổi sang máy cùng dòng' END,
       serial_thay
FROM seed_doi_tra_v20 WHERE i > 14
ON CONFLICT DO NOTHING;

DO $$
BEGIN
  IF (SELECT count(*) FROM seed_doi_tra_v20) <> 20 OR EXISTS (
    SELECT 1 FROM seed_doi_tra_v20 s
    LEFT JOIN "HoaDon" hd ON hd."maHD" = s.ma_hd
    LEFT JOIN "ChiTietHoaDon" ct ON ct."maHD" = s.ma_hd AND ct."soSerial" = s.serial
    LEFT JOIN "SanPham" sp ON sp."soSerial" = s.serial
    LEFT JOIN "PhieuTra" pt ON pt."maPhieuTra" = s.ma_phieu
    LEFT JOIN "ChiTietPhieuTra" cpt ON cpt."maPhieuTra" = s.ma_phieu AND cpt."soSerial" = s.serial
    LEFT JOIN "PhieuDoi" pd ON pd."maPhieuDoi" = s.ma_phieu
    LEFT JOIN "ChiTietPhieuDoi" cpd ON cpd."maPhieuDoi" = s.ma_phieu AND cpd."soSerial" = s.serial
    LEFT JOIN "SanPham" thay ON thay."soSerial" = s.serial_thay
    WHERE hd."trangThaiThanhToan" IS DISTINCT FROM TRUE
       OR hd."nhanVienLap" IS DISTINCT FROM s.nhan_vien OR hd."khachHang" IS DISTINCT FROM s.khach
       OR sp."maDongSP" IS DISTINCT FROM s.dong OR sp."trangThai" IS DISTINCT FROM 'DA_BAN'
       OR sp."ngayNhapKhoBanDau" > hd."ngayLap" OR sp."soLanDoiTra" <> 0 OR sp."soLanSua" <> 0
       OR ct."soLuong" IS DISTINCT FROM 1 OR ct."maDongSP" IS DISTINCT FROM s.dong
       OR ct."donGiaBanTaiLucBan" IS DISTINCT FROM s.gia OR ct."thueSuatTaiLucBan" IS DISTINCT FROM s.thue
       OR ct."tienTruocKhuyenMai" IS DISTINCT FROM s.gia OR ct."tienSauKhuyenMai" IS DISTINCT FROM s.gia
       OR ct."tienThue" IS DISTINCT FROM s.tien_thue OR ct."tienKhuyenMaiThucTe" IS DISTINCT FROM 0
       OR ct."maKM" IS NOT NULL OR ct."tyLeGiamTaiLucBan" IS NOT NULL
       OR (s.i <= 14 AND (
           pt."hoaDon" IS DISTINCT FROM s.ma_hd OR cpt."maHD" IS DISTINCT FROM s.ma_hd
           OR pt."nhanVienLap" IS DISTINCT FROM s.nhan_vien OR pt."ngayTao" < hd."ngayLap"
           OR pt."trangThaiDuyet" IS DISTINCT FROM 'CHO_DUYET'
           OR pt."trangThaiXuLyPhieu" IS DISTINCT FROM 'CHO_XU_LY'
           OR pt."ngayHoanTat" IS NOT NULL OR pt."nhanVienDuyet" IS NOT NULL
           OR pt."ngayDuyet" IS NOT NULL OR pt."lyDoDuyet" IS NOT NULL
           OR pt."tienKhachDua" IS DISTINCT FROM ct."tienSauKhuyenMai" + ct."tienThue"
           OR pt."tienKhachDua" < 3000000 OR cpt."tinhTrangHangTra" IS DISTINCT FROM s.tinh_trang))
       OR (s.i > 14 AND (
           pd."hoaDon" IS DISTINCT FROM s.ma_hd OR cpd."maHD" IS DISTINCT FROM s.ma_hd
           OR pd."nhanVienLap" IS DISTINCT FROM s.nhan_vien OR pd."ngayTao" < hd."ngayLap"
           OR pd."trangThaiDuyet" IS DISTINCT FROM 'CHO_DUYET'
           OR pd."trangThaiXuLyPhieu" IS DISTINCT FROM 'CHO_XU_LY'
           OR pd."ngayHoanTat" IS NOT NULL OR pd."nhanVienDuyet" IS NOT NULL
           OR pd."ngayDuyet" IS NOT NULL OR pd."lyDoDuyet" IS NOT NULL
           OR pd."tienKhachDuaThem" IS DISTINCT FROM 0 OR pd."tienChenhLech" > 0
           OR pd."tienChenhLech" IS DISTINCT FROM s.tong_thay - ct."tienSauKhuyenMai" - ct."tienThue"
           OR cpd."tinhTrangHangTra" IS DISTINCT FROM s.tinh_trang
           OR cpd."chiTietSanPhamDoi" IS DISTINCT FROM s.serial_thay OR cpd."chiTietSanPhamDoi" = s.serial
           OR thay."maDongSP" IS DISTINCT FROM s.dong_thay
           OR thay."trangThai" IS DISTINCT FROM 'SAN_SANG_BAN'))
  ) THEN
    RAISE EXCEPTION 'V20: Chứng từ đổi trả demo vi phạm RB23/24/30/38/54/56 hoặc D17';
  END IF;

  IF EXISTS (
    SELECT 1 FROM "DongSanPham" d
    WHERE EXISTS (SELECT 1 FROM seed_doi_tra_v20 s WHERE d."maDongSP" IN (s.dong, s.dong_thay))
      AND d."soLuongTon" <> (SELECT count(*) FROM "SanPham" sp
          WHERE sp."maDongSP" = d."maDongSP" AND sp."trangThai" = 'SAN_SANG_BAN')
  ) THEN
    RAISE EXCEPTION 'V20: Số lượng tồn demo vi phạm RB37';
  END IF;
END
$$;
