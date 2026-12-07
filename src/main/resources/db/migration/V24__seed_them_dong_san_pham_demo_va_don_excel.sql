-- DTAQ Retail - V24: dọn dữ liệu mẫu Excel dư thừa và bổ sung 40 dòng sản phẩm điện máy
-- (Tivi và các nhóm điện máy khác), mỗi dòng có từ 3 đến 7 máy SAN_SANG_BAN để phục vụ demo ổn định.
SET LOCAL DateStyle TO 'ISO, YMD';

DO $$
BEGIN
  IF (SELECT count(*) FROM "DanhMucSanPham"
      WHERE "maDanhMuc" BETWEEN 'DM-2026-000001' AND 'DM-2026-000010') <> 10
     OR (SELECT count(*) FROM "NhaCungCap"
         WHERE "maNCC" BETWEEN 'NCC-2026-000001' AND 'NCC-2026-000010') <> 10 THEN
    RAISE EXCEPTION 'V24 yêu cầu dữ liệu nền DanhMucSanPham và NhaCungCap từ V1-V4';
  END IF;
END $$;

-- 1) Xóa các dòng sản phẩm rác phát sinh từ quá trình thử nghiệm nhập Excel (chỉ xóa dòng không bị tham chiếu).
DELETE FROM "DongSanPham" d
WHERE (d."tenDongSP" LIKE 'Dòng nhập Excel%' OR d."tenDongSP" LIKE 'Mẫu Excel DSP%')
  AND NOT EXISTS (SELECT 1 FROM "SanPham" sp WHERE sp."maDongSP" = d."maDongSP")
  AND NOT EXISTS (SELECT 1 FROM "ChiTietHoaDon" ct WHERE ct."maDongSP" = d."maDongSP")
  AND NOT EXISTS (SELECT 1 FROM "ChiTietKhuyenMai" km WHERE km."maDongSP" = d."maDongSP");

-- 2) Danh sách 40 dòng sản phẩm bổ sung (DSP-2026-000201 .. DSP-2026-000240), mỗi dòng 3-7 máy SAN_SANG_BAN.
CREATE TEMP TABLE v24_dong_sp (
  id INTEGER PRIMARY KEY,
  ten_dong VARCHAR NOT NULL,
  ma_dm VARCHAR NOT NULL,
  ma_ncc VARCHAR NOT NULL,
  tien_to_serial VARCHAR NOT NULL,
  gia_ban NUMERIC NOT NULL,
  gia_nhap NUMERIC NOT NULL,
  thue NUMERIC NOT NULL,
  so_luong INTEGER NOT NULL,
  ngay_nhap DATE NOT NULL
) ON COMMIT DROP;

INSERT INTO v24_dong_sp (id, ten_dong, ma_dm, ma_ncc, tien_to_serial, gia_ban, gia_nhap, thue, so_luong, ngay_nhap) VALUES
  -- Tivi (DM-2026-000001) - 8 dòng
  (201, 'Smart Tivi Samsung QLED 4K 55 inch QA55Q60D',       'DM-2026-000001', 'NCC-2026-000001', 'TV24', 15490000, 12600000, 10, 6, DATE '2026-11-22'),
  (202, 'Smart Tivi Samsung Neo QLED 4K 65 inch QA65QN85D',  'DM-2026-000001', 'NCC-2026-000001', 'TV24', 29990000, 24800000, 10, 4, DATE '2026-11-23'),
  (203, 'Smart Tivi LG OLED 4K 55 inch OLED55C4PSA',         'DM-2026-000001', 'NCC-2026-000002', 'TV24', 31490000, 26100000, 10, 3, DATE '2026-11-24'),
  (204, 'Smart Tivi LG NanoCell 4K 65 inch 65NANO81TSA',     'DM-2026-000001', 'NCC-2026-000002', 'TV24', 18290000, 14900000,  8, 5, DATE '2026-11-24'),
  (205, 'Google Tivi Sony Bravia 4K 55 inch K-55S30',        'DM-2026-000001', 'NCC-2026-000006', 'TV24', 17890000, 14600000, 10, 5, DATE '2026-11-25'),
  (206, 'Google Tivi Sony Mini LED 4K 65 inch K-65XR70',     'DM-2026-000001', 'NCC-2026-000006', 'TV24', 36900000, 30600000, 10, 3, DATE '2026-11-26'),
  (207, 'Google Tivi TCL QLED 4K 50 inch 50C655',            'DM-2026-000001', 'NCC-2026-000008', 'TV24',  9490000,  7600000,  8, 7, DATE '2026-11-27'),
  (208, 'Smart Tivi Hisense QLED 4K 55 inch 55Q6N',          'DM-2026-000001', 'NCC-2026-000008', 'TV24', 10290000,  8200000,  8, 6, DATE '2026-11-28'),

  -- Tủ lạnh (DM-2026-000002) - 5 dòng
  (209, 'Tủ lạnh Samsung Inverter 382L RT38CG6584B1',        'DM-2026-000002', 'NCC-2026-000001', 'TL24', 13990000, 11300000, 10, 5, DATE '2026-11-21'),
  (210, 'Tủ lạnh LG Inverter Multi Door 470L GR-B50BL',      'DM-2026-000002', 'NCC-2026-000002', 'TL24', 18490000, 15100000, 10, 4, DATE '2026-11-22'),
  (211, 'Tủ lạnh Panasonic Inverter 410L NR-BX468WKVN',      'DM-2026-000002', 'NCC-2026-000004', 'TL24', 17290000, 14100000,  8, 4, DATE '2026-11-25'),
  (212, 'Tủ lạnh Aqua Inverter 456L AQR-IG525AM',            'DM-2026-000002', 'NCC-2026-000005', 'TL24', 15690000, 12700000,  8, 6, DATE '2026-11-26'),
  (213, 'Tủ lạnh Hitachi Inverter 509L R-FW650PGV8',         'DM-2026-000002', 'NCC-2026-000007', 'TL24', 22490000, 18400000, 10, 3, DATE '2026-11-29'),

  -- Máy giặt (DM-2026-000003) - 5 dòng
  (214, 'Máy giặt Samsung Bespoke AI 11kg WW11CGP44DSH',     'DM-2026-000003', 'NCC-2026-000001', 'MG24', 11890000,  9500000, 10, 5, DATE '2026-11-21'),
  (215, 'Máy giặt LG AI DD Inverter 10kg FV1410S4W1',        'DM-2026-000003', 'NCC-2026-000002', 'MG24', 10990000,  8800000, 10, 6, DATE '2026-11-23'),
  (216, 'Máy giặt Electrolux UltimateCare 10kg EWF1024D3WB', 'DM-2026-000003', 'NCC-2026-000004', 'MG24', 12490000, 10100000,  8, 4, DATE '2026-11-24'),
  (217, 'Máy giặt Panasonic Inverter 9.5kg NA-V95FC1LVT',    'DM-2026-000003', 'NCC-2026-000005', 'MG24', 10490000,  8400000,  8, 5, DATE '2026-11-27'),
  (218, 'Máy giặt Aqua Inverter 9kg AQD-A900F',              'DM-2026-000003', 'NCC-2026-000007', 'MG24',  7890000,  6200000,  8, 7, DATE '2026-11-29'),

  -- Điều hòa (DM-2026-000004) - 4 dòng
  (219, 'Điều hòa Daikin Inverter 1HP ATKF25YVMV',           'DM-2026-000004', 'NCC-2026-000005', 'DH24', 10890000,  8800000, 10, 6, DATE '2026-11-22'),
  (220, 'Điều hòa Panasonic Inverter 1.5HP CU/CS-XU12ZKH-8', 'DM-2026-000004', 'NCC-2026-000004', 'DH24', 14290000, 11700000, 10, 4, DATE '2026-11-24'),
  (221, 'Điều hòa Casper Inverter 1HP GC-09IS35',            'DM-2026-000004', 'NCC-2026-000007', 'DH24',  6990000,  5500000,  8, 7, DATE '2026-11-26'),
  (222, 'Điều hòa Mitsubishi Heavy Inverter 1.5HP SRK13YXS', 'DM-2026-000004', 'NCC-2026-000005', 'DH24', 13590000, 11100000, 10, 4, DATE '2026-11-30'),

  -- Máy lọc nước (DM-2026-000005) - 3 dòng
  (223, 'Máy lọc nước RO Karofi Nóng Lạnh KAD-D66S',         'DM-2026-000005', 'NCC-2026-000003', 'LN24',  8890000,  6900000, 10, 5, DATE '2026-11-23'),
  (224, 'Máy lọc nước Kangaroo Hydrogen Ion Kiềm KG100EO',   'DM-2026-000005', 'NCC-2026-000003', 'LN24', 11490000,  9100000, 10, 4, DATE '2026-11-26'),
  (225, 'Máy lọc nước RO Mutosi 10 lõi MP-S100H',            'DM-2026-000005', 'NCC-2026-000008', 'LN24',  7290000,  5600000,  8, 6, DATE '2026-12-01'),

  -- Gia dụng nhà bếp (DM-2026-000006) - 4 dòng
  (226, 'Nồi cơm điện cao tần Cuckoo 1.8L CRP-PK1000S',      'DM-2026-000006', 'NCC-2026-000003', 'GD24',  4890000,  3700000,  8, 6, DATE '2026-11-24'),
  (227, 'Nồi chiên không dầu Philips 6.2L HD9270/90',        'DM-2026-000006', 'NCC-2026-000003', 'GD24',  3190000,  2400000,  8, 7, DATE '2026-11-25'),
  (228, 'Lò vi sóng có nướng Electrolux 23L EMG23K22B',      'DM-2026-000006', 'NCC-2026-000004', 'GD24',  2690000,  2000000, 10, 5, DATE '2026-11-28'),
  (229, 'Bếp từ đôi cảm ứng Bluestone ICB-6818',             'DM-2026-000006', 'NCC-2026-000008', 'GD24',  6490000,  4950000, 10, 4, DATE '2026-12-02'),

  -- Âm thanh – Loa (DM-2026-000007) - 3 dòng
  (230, 'Loa thanh Samsung HW-Q600C 3.1.2 Dolby Atmos',      'DM-2026-000007', 'NCC-2026-000006', 'AT24',  6290000,  4900000, 10, 5, DATE '2026-11-25'),
  (231, 'Loa Bluetooth JBL Charge 5 Wi-Fi',                  'DM-2026-000007', 'NCC-2026-000006', 'AT24',  4290000,  3300000,  8, 7, DATE '2026-11-28'),
  (232, 'Loa kéo karaoke Dalton TS-12G450X 500W',            'DM-2026-000007', 'NCC-2026-000009', 'AT24',  5790000,  4450000, 10, 4, DATE '2026-12-02'),

  -- Quạt và làm mát (DM-2026-000008) - 3 dòng
  (233, 'Quạt đứng Mitsubishi Electric LV16-RB',             'DM-2026-000008', 'NCC-2026-000003', 'QT24',  1990000,  1450000,  8, 7, DATE '2026-11-24'),
  (234, 'Quạt trần 5 cánh Panasonic F-60WWK',                'DM-2026-000008', 'NCC-2026-000004', 'QT24',  5490000,  4250000, 10, 5, DATE '2026-11-27'),
  (235, 'Máy làm mát không khí Daikiosan DM102',             'DM-2026-000008', 'NCC-2026-000007', 'QT24',  4190000,  3200000,  8, 6, DATE '2026-12-03'),

  -- Máy sấy quần áo (DM-2026-000009) - 3 dòng
  (236, 'Máy sấy bơm nhiệt LG Inverter 9kg DVHP09B',         'DM-2026-000009', 'NCC-2026-000002', 'MS24', 16490000, 13400000, 10, 4, DATE '2026-11-26'),
  (237, 'Máy sấy bơm nhiệt Electrolux 9kg EDH903R7WC',       'DM-2026-000009', 'NCC-2026-000004', 'MS24', 17990000, 14600000, 10, 3, DATE '2026-11-29'),
  (238, 'Máy sấy ngưng tụ Candy 9kg CSO C9TE-S',             'DM-2026-000009', 'NCC-2026-000010', 'MS24',  8990000,  7100000,  8, 5, DATE '2026-12-03'),

  -- Thiết bị nhà thông minh (DM-2026-000010) - 2 dòng
  (239, 'Robot hút bụi lau nhà Roborock Q Revo S',           'DM-2026-000010', 'NCC-2026-000009', 'SM24', 13990000, 11200000, 10, 5, DATE '2026-11-30'),
  (240, 'Máy lọc không khí thông minh Xiaomi Air Purifier 4 Pro', 'DM-2026-000010', 'NCC-2026-000010', 'SM24', 4690000, 3600000, 8, 6, DATE '2026-12-04');

INSERT INTO "DongSanPham" (
  "maDongSP", "tenDongSP", "maDanhMuc", "donViTinh", "soLuongTon", "thue",
  "donGiaBanTruocThue", "trangThaiKinhDoanh", "ngayNhapKho", "ngayCapNhapCuoi"
)
SELECT
  'DSP-2026-' || lpad(id::text, 6, '0'),
  ten_dong,
  ma_dm,
  'Chiếc',
  0,
  thue,
  gia_ban,
  TRUE,
  ngay_nhap,
  ngay_nhap
FROM v24_dong_sp
ON CONFLICT ("maDongSP") DO NOTHING;

INSERT INTO "SanPham" (
  "soSerial", "maNCC", "maDongSP", "giaNhap", "ngayNhapKhoBanDau",
  "trangThai", "soLanDoiTra", "soLanSua"
)
SELECT
  v.tien_to_serial || '-' || v.id || '-' || lpad(g.n::text, 2, '0'),
  v.ma_ncc,
  'DSP-2026-' || lpad(v.id::text, 6, '0'),
  v.gia_nhap,
  v.ngay_nhap,
  'SAN_SANG_BAN',
  0,
  0
FROM v24_dong_sp v
CROSS JOIN LATERAL generate_series(1, v.so_luong) AS g(n)
ON CONFLICT ("soSerial") DO NOTHING;

-- 3) Kiểm tra toàn vẹn sau khi thêm dữ liệu V24 (RB37 và phạm vi tồn 3-7 máy).
DO $$
BEGIN
  IF (SELECT count(*) FROM "DongSanPham" d
      JOIN v24_dong_sp v ON d."maDongSP" = 'DSP-2026-' || lpad(v.id::text, 6, '0')
      WHERE d."trangThaiKinhDoanh" = TRUE
        AND d."soLuongTon" = v.so_luong
        AND d."soLuongTon" BETWEEN 3 AND 7) <> 40 THEN
    RAISE EXCEPTION 'V24: 40 dòng sản phẩm demo chưa đủ hoặc lệch tồn kho 3-7 máy';
  END IF;

  IF EXISTS (
    SELECT 1 FROM "DongSanPham" d
    WHERE d."soLuongTon" <> (
      SELECT count(*) FROM "SanPham" sp
      WHERE sp."maDongSP" = d."maDongSP" AND sp."trangThai" = 'SAN_SANG_BAN'
    )
  ) THEN
    RAISE EXCEPTION 'V24: phát hiện sai lệch bộ đếm soLuongTon (RB37)';
  END IF;
END $$;
