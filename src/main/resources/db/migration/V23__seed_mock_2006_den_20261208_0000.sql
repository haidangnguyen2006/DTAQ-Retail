-- V23 FINAL - MOT CUA HANG DIEN MAY GIA LAP, 01/01/2006 den 08/12/2026 00:00 +07.
-- 12:00 AM la nua dem; giao dich cuoi cung thuoc ngay 07/12 (gio mo cua 08:00-21:00).
-- CHI DUNG LOCAL TEST. Khong phai du lieu doanh nghiep, gia thi truong hay thue lich su.
-- Ba bien dong: GFC 2008-2009, COVID 2020-2021, suc mua/canh tranh gia Viet Nam 2023.
-- Nguon (truy cap 07/12/2026), chi dung de dinh huong, khong sao chep giao dich:
-- S1 Best Buy FY2009 Q4: comparable sales -4.9%; doanh thu hop nhat tang do M&A/mo cua hang.
-- https://www.sec.gov/Archives/edgar/data/764478/000110465909020137/a09-8609_1ex99.htm
-- S2 Sony AR2009: Electronics -17.0%, nam tai chinh ket thuc 31/03/2009, khong phai nam duong lich.
-- https://www.sony.com/en/SonyInfo/IR/library/ar/SonyAR09-E.pdf
-- S3 MWG AR2021: gan 2.000 TGDD/DMX dong/han che ban Q3, phuc hoi manh Q4.
-- https://cdnv2.tgdd.vn/mwgvn/ir/eng/2022/4/mwg_annual-report-2021-1.pdf
-- S4 MWG AR2023: suc mua ICT/CE yeu, uu tien doanh so/thi phan hon loi nhuan.
-- https://cdnv2.tgdd.vn/mwgvn/ir/eng/2024/4/mwg---annual-report-2023-7.pdf
-- S5 World Bank 10/08/2023: cau noi dia yeu cung cac tro ngai ben ngoai.
-- https://www.worldbank.org/en/news/press-release/2023/08/10/vietnam-s-economic-growth-slows-due-to-global-headwinds-and-internal-constraints
-- S6 Sony IR 26/10/2006: CRT TV, LCD TV, DVD cung ton tai; khong dung TV 4K cho nam 2006.
-- https://www.sony.com/SonyInfo/IR/library/presen/er/06q2_eleki.pdf
-- He so, gia VND, thoi diem cua hang chon ban SKU va ty le tra 1/67 DEU la gia dinh.
-- Khong duoc dien giai loi nhuan MWG -96% thanh doanh thu cua hang giam 96%.
-- Khoang dong cua la kich ban cua cua hang mo phong, khong dai dien moi cua hang Viet Nam.
SET LOCAL DateStyle TO 'ISO, YMD';

CREATE TEMP TABLE m06_catalog (
 id int PRIMARY KEY,name text,category int,first_year int,last_year int,rate numeric,
 first_price numeric,last_price numeric,cost_ratio numeric,discretionary boolean
) ON COMMIT DROP;
-- Moc mo ban bao thu cho cua hang mo phong, khong khang dinh la nam ra mat san pham.
INSERT INTO m06_catalog VALUES
 (1,'Tivi CRT 21 inch',1,2006,2009,.65,2800000,2300000,.82,true),
 (2,'Tivi LCD 32 inch',1,2006,2014,.45,15000000,6500000,.82,true),
 (3,'Tu lanh 2 cua 180L',2,2006,2015,.85,4500000,7200000,.80,false),
 (4,'May giat cua tren 7kg',3,2006,2015,.75,3800000,6200000,.80,false),
 (5,'Dieu hoa on-off 1HP',4,2006,2013,.70,5200000,7200000,.81,false),
 (6,'Noi com dien 1.8L',6,2006,2026,1.05,600000,1500000,.72,false),
 (7,'Quat dung',8,2006,2026,1.00,350000,1100000,.70,false),
 (8,'Dau DVD gia dinh',7,2006,2012,.45,1300000,850000,.78,true),
 (9,'Tivi LED 40 inch',1,2012,2018,.65,11500000,7500000,.82,true),
 (10,'Tu lanh inverter 300L',2,2012,2026,.90,11500000,12900000,.81,false),
 (11,'May giat cua truoc 9kg',3,2014,2026,.75,11500000,9900000,.80,false),
 (12,'Dieu hoa inverter 1HP',4,2012,2026,.85,9800000,8900000,.82,false),
 (13,'May loc nuoc RO 7 loi',5,2014,2026,.55,5200000,4900000,.76,false),
 (14,'Smart TV 4K 55 inch',1,2015,2026,.75,32000000,14900000,.83,true),
 (15,'Noi chien khong dau 5L',6,2018,2026,1.20,2400000,1590000,.73,false),
 (16,'Loa thanh',7,2016,2026,.25,4500000,3490000,.78,true),
 (17,'May say quan ao 8kg',9,2018,2026,.30,14500000,10900000,.80,true),
 (18,'Bo dieu khien nha thong minh',10,2020,2026,.15,2800000,1990000,.74,true),
 (19,'Loa thanh mau cu - lo ton lau',7,2024,2026,0,3900000,3290000,.78,true),
 (20,'Bo dieu khien mau cu - lo ton lau',10,2024,2026,0,2600000,1890000,.74,true);
CREATE TEMP TABLE m06_year(y int PRIMARY KEY,level numeric) ON COMMIT DROP;
INSERT INTO m06_year VALUES
 (2006,1.00),(2007,1.08),(2008,1.12),(2009,1.14),(2010,1.18),(2011,1.22),
 (2012,1.25),(2013,1.28),(2014,1.30),(2015,1.33),(2016,1.36),(2017,1.39),
 (2018,1.42),(2019,1.45),(2020,1.50),(2021,1.55),(2022,1.65),(2023,1.68),
 (2024,1.76),(2025,1.88),(2026,1.96);

DO $$ BEGIN
 IF (SELECT count(*) FROM "DanhMucSanPham" WHERE "maDanhMuc" BETWEEN 'DM-2026-000001' AND 'DM-2026-000010')<>10
   OR NOT EXISTS(SELECT 1 FROM "NhanVien" WHERE "tenDangNhap"='NVBH2026001') THEN
  RAISE EXCEPTION 'M06 requires the V1-V22 demo foundation';
 END IF;
END $$;
INSERT INTO "NhanVien" ("maNV","hoTen","soDienThoai","email","ngayVaoLam","tenDangNhap","matKhau","loaiQuyen","trangThaiHoatDong")
SELECT CASE WHEN i=3 THEN 'NVQUANLY-2006-901' ELSE 'NVBANHANG-2006-'||(900+i) END,
 '[M06] Nhan vien lich su '||i,'099689000'||i,'mock-2006-'||i||'@dtaq.example',DATE '2006-01-01',
 'MOCK2006-'||i,n."matKhau",CASE WHEN i=3 THEN 'NHAN_VIEN_QUAN_LY' ELSE 'NHAN_VIEN_BAN_HANG' END,false
FROM generate_series(1,3) g(i) CROSS JOIN (SELECT "matKhau" FROM "NhanVien" WHERE "tenDangNhap"='NVBH2026001') n;
INSERT INTO "KhachHang" ("maKH","hoTen","soDienThoai","diaChi")
SELECT 'KH-2006-'||(800000+i),'[M06] Khach mo phong '||lpad(i::text,4,'0'),
 '09968'||lpad(i::text,5,'0'),'Dia chi gia lap - TP.HCM' FROM generate_series(1,1000) g(i);
INSERT INTO "NhaCungCap" ("maNCC","tenNCC") VALUES ('NCC-2006-800001','[M06] Nha cung cap mo phong');
INSERT INTO "DongSanPham" ("maDongSP","tenDongSP","maDanhMuc","donViTinh","soLuongTon","thue",
 "donGiaBanTruocThue","trangThaiKinhDoanh","ngayNhapKho","ngayCapNhapCuoi")
SELECT 'DSP-'||first_year||'-'||(800000+id),'[M06] '||name,'DM-2026-'||lpad(category::text,6,'0'),
 'Chiec',0,10,last_price,last_year=2026,make_date(first_year,1,1),
 CASE WHEN last_year=2026 THEN DATE '2026-12-07' ELSE make_date(last_year,12,31) END FROM m06_catalog;

CREATE TEMP TABLE m06_campaign ON COMMIT DROP AS
SELECT y,c.id,make_date(y,c.sm,c.sd) AS start_date,make_date(y,c.em,c.ed) AS end_date,
 CASE WHEN y=2023 AND c.id=4 THEN 12 ELSE c.discount END AS discount,c.name
FROM m06_year CROSS JOIN (VALUES
 (1,1,20,2,5,4,'Uu dai dau nam'),(2,5,1,6,30,3,'Mua nong'),
 (3,9,1,9,7,4,'Tuan le gia dung'),(4,11,20,11,30,6,'Cuoi thang 11')) c(id,sm,sd,em,ed,discount,name)
UNION ALL SELECT 2021,5,DATE '2021-10-01',DATE '2021-10-20',10,'Mo cua lai sau gian cach';
INSERT INTO "KhuyenMai" ("maKM","tenKM","ngayBatDau","ngayKetThuc","tyLeGiam","moTa","dangApDung")
SELECT 'KM-'||y||'-'||(800000+id),'[M06] '||name||' '||y,start_date,end_date,discount,
 'Chuong trinh mo phong, khong phai du lieu lich su doanh nghiep',false FROM m06_campaign;
INSERT INTO "ChiTietKhuyenMai" ("maKM","maDongSP")
SELECT 'KM-'||p.y||'-'||(800000+p.id),'DSP-'||m.first_year||'-'||(800000+m.id)
FROM m06_campaign p JOIN m06_catalog m ON p.y BETWEEN m.first_year AND m.last_year
WHERE m.rate>0 AND (p.id<>2 OR m.category IN(2,4,8));

-- Dong cua mo phong: 01-22/04/2020 va 09/07-30/09/2021. Khong sinh kenh online.
CREATE TEMP TABLE m06_profile ON COMMIT DROP AS
WITH days AS (
 SELECT d::date AS sold,extract(year FROM d)::int AS y FROM generate_series(
   TIMESTAMP '2006-01-01',TIMESTAMP '2026-12-07',INTERVAL '1 day') g(d)
), factors AS (
 SELECT d.*,m.*,p.id AS campaign_id,p.discount,
  (m.first_price+(m.last_price-m.first_price)*(d.y-m.first_year)/greatest(1,m.last_year-m.first_year)) AS anchor_price,
  CASE WHEN d.sold BETWEEN DATE '2008-09-01' AND DATE '2009-12-31'
    THEN CASE WHEN m.discretionary THEN .72 ELSE .86 END
   WHEN d.sold BETWEEN DATE '2020-04-01' AND DATE '2020-04-22' THEN 0
   WHEN d.sold BETWEEN DATE '2021-07-09' AND DATE '2021-09-30' THEN 0
   WHEN d.sold BETWEEN DATE '2021-10-01' AND DATE '2021-12-31' THEN 1.90
   WHEN d.y=2023 THEN .82
   WHEN d.sold BETWEEN DATE '2020-10-01' AND DATE '2020-12-31' THEN 1.10 ELSE 1 END AS shock,
  CASE WHEN m.category IN(2,4,8) THEN (ARRAY[.75,.8,1.1,1.5,1.7,1.5,1.1,.9,.8,.8,.9,.9])[extract(month FROM d.sold)::int]
    WHEN m.category=9 THEN (ARRAY[.8,.8,.8,.8,.8,.9,1.1,1.4,1.5,1.4,1.3,1.1])[extract(month FROM d.sold)::int]
    ELSE (ARRAY[1.15,1.05,.85,.95,1,1,1,1,1,1,1.25,1.25])[extract(month FROM d.sold)::int] END AS season,
  lev.level
 FROM days d JOIN m06_year lev ON lev.y=d.y JOIN m06_catalog m ON d.y BETWEEN m.first_year AND m.last_year
 LEFT JOIN m06_campaign p ON p.y=d.y AND d.sold BETWEEN p.start_date AND p.end_date
   AND (p.id<>2 OR m.category IN(2,4,8)) WHERE m.rate>0
)
-- Quy mo cua hang demo nho = 0.25, khong phai quy mo chuoi ban le trong bao cao.
SELECT f.*,.25*f.rate*f.level*f.season*f.shock
 *CASE WHEN extract(isodow FROM sold) IN(6,7) THEN 1.25 ELSE .90 END
 *CASE WHEN campaign_id IS NULL THEN 1 ELSE 1.08 END
 *(.85+(('x'||substr(md5(sold::text||':'||id||':M06'),1,6))::bit(24)::int%31)/100.0)
 *CASE WHEN id=1 THEN greatest(.4,1-.20*(y-first_year))
   WHEN id IN(2,9,14) THEN least(1,.55+.15*(y-first_year)) ELSE 1 END AS amount
FROM factors f;

CREATE TEMP TABLE m06_sale ON COMMIT DROP AS
WITH cumulative AS (
 SELECT *,sum(amount) OVER(PARTITION BY y,id ORDER BY sold) AS accumulated FROM m06_profile
), units AS (
 SELECT c.*,n FROM cumulative c CROSS JOIN LATERAL
 generate_series(1,(floor(accumulated)-floor(accumulated-amount))::int) g(n)
), numbered AS (
 SELECT *,row_number() OVER(PARTITION BY y ORDER BY sold,id,n)::int AS unit_no,
 (row_number() OVER(PARTITION BY sold ORDER BY id,n)-1)/2 AS bill_group FROM units
), billed AS (
 SELECT *,dense_rank() OVER(PARTITION BY y ORDER BY sold,bill_group)::int AS bill_no FROM numbered
)
SELECT y,unit_no,id AS model,sold,
 'HD-'||y||'-'||(800000+bill_no) AS invoice,'M06-S-'||y||'-'||lpad(unit_no::text,6,'0') AS serial,
 'DSP-'||first_year||'-'||(800000+id) AS ma_dong,
 'NVBANHANG-2006-'||(901+bill_no%2) AS staff,
 'KH-2006-'||(800001+(('x'||substr(md5(y||':'||bill_no||':customer'),1,6))::bit(24)::int%1000)) AS customer,
 round(anchor_price*CASE WHEN y=2023 THEN .97 ELSE 1 END/1000)*1000 AS price,10::numeric AS tax,
 CASE WHEN campaign_id IS NULL THEN NULL ELSE 'KM-'||y||'-'||(800000+campaign_id) END AS campaign,discount,
 greatest(make_date(first_year,1,1),sold-7) AS receipt,round(anchor_price*cost_ratio) AS cost
FROM billed;

CREATE TEMP TABLE m06_return ON COMMIT DROP AS
WITH candidates AS (
 SELECT s.*,sold+2+unit_no%4 AS planned FROM m06_sale s WHERE unit_no%67=0
), adjusted AS (
 SELECT *,CASE WHEN planned BETWEEN DATE '2020-04-01' AND DATE '2020-04-22' THEN DATE '2020-04-23'
   WHEN planned BETWEEN DATE '2021-07-09' AND DATE '2021-09-30' THEN DATE '2021-10-01'
   ELSE planned END AS returned FROM candidates
)
SELECT *,row_number() OVER(ORDER BY returned,invoice,serial)::int AS return_no
FROM adjusted WHERE returned<=DATE '2026-12-07';
CREATE UNIQUE INDEX ON m06_sale(y,unit_no);
CREATE UNIQUE INDEX ON m06_return(serial);
-- Lo nho de trigger ton kho khong tao chuoi cap nhat qua dai trong mot cau INSERT.
-- Giu nguyen trigger va khoa ngoai, van rollback toan bo V23 neu co loi.
DO $$ DECLARE batch record; BEGIN
 FOR batch IN SELECT y,(unit_no-1)/250 AS part FROM m06_sale GROUP BY 1,2 ORDER BY 1,2 LOOP
  INSERT INTO "SanPham" ("soSerial","maNCC","maDongSP","giaNhap","ngayNhapKhoBanDau","trangThai","soLanDoiTra","soLanSua")
  SELECT s.serial,'NCC-2006-800001',s.ma_dong,s.cost,s.receipt,
   CASE WHEN r.serial IS NULL THEN 'DA_BAN' WHEN r.returned<DATE '2026-12-07'-90 THEN 'DA_THANH_LY' ELSE 'HANG_LOI' END,
   CASE WHEN r.serial IS NULL THEN 0 ELSE 1 END,0 FROM m06_sale s LEFT JOIN m06_return r ON r.serial=s.serial
  WHERE s.y=batch.y AND s.unit_no BETWEEN batch.part*250+1 AND batch.part*250+250;
 END LOOP;
END $$;
INSERT INTO "HoaDon" ("maHD","ngayLap","nhanVienLap","khachHang","trangThaiThanhToan")
SELECT DISTINCT invoice,sold,staff,customer,true FROM m06_sale;
INSERT INTO "ChiTietHoaDon" ("maHD","soSerial","maDongSP","soLuong","donGiaBanTaiLucBan","thueSuatTaiLucBan",
 "maKM","tyLeGiamTaiLucBan","tienKhuyenMaiThucTe","tienTruocKhuyenMai","tienSauKhuyenMai","tienThue")
SELECT invoice,serial,ma_dong,1,price,tax,campaign,discount,round(price*coalesce(discount,0)/100),
 price,price-round(price*coalesce(discount,0)/100),round((price-round(price*coalesce(discount,0)/100))*tax/100) FROM m06_sale;
INSERT INTO "PhieuTra" ("maPhieuTra","nhanVienLap","hoaDon","ngayTao","ngayHoanTat","trangThaiDuyet",
 "trangThaiXuLyPhieu","nhanVienDuyet","ngayDuyet","lyDoDuyet","tienKhachDua")
SELECT 'PT-'||extract(year FROM r.returned)::int||'-'||(800000+r.return_no),r.staff,r.invoice,r.returned,r.returned,
 CASE WHEN ct."tienSauKhuyenMai"+ct."tienThue">=3000000 THEN 'DA_DUYET' ELSE 'KHONG_CAN_DUYET' END,
 'HOAN_TAT',CASE WHEN ct."tienSauKhuyenMai"+ct."tienThue">=3000000 THEN 'NVQUANLY-2006-901' END,
 CASE WHEN ct."tienSauKhuyenMai"+ct."tienThue">=3000000 THEN r.returned END,
 '[M06] Hoan theo snapshot goc',ct."tienSauKhuyenMai"+ct."tienThue"
FROM m06_return r JOIN "ChiTietHoaDon" ct ON ct."maHD"=r.invoice AND ct."soSerial"=r.serial;
INSERT INTO "ChiTietPhieuTra" ("maPhieuTra","maHD","soSerial","tinhTrangHangTra","lyDoTra")
SELECT 'PT-'||extract(year FROM returned)::int||'-'||(800000+return_no),invoice,serial,'HANG_LOI','[M06] Loi ky thuat mo phong' FROM m06_return;
INSERT INTO "SanPhamLoi" ("maLoi","soSerial","maPhieuTra","moTaLoi","ngayGhiNhan","tinhTrangXuLy","ngayCapNhap","ghiChuXuLy")
SELECT 'SPL-'||extract(year FROM returned)::int||'-'||(800000+return_no),serial,
 'PT-'||extract(year FROM returned)::int||'-'||(800000+return_no),'[M06] Ho so loi mo phong',returned,
 CASE WHEN returned<DATE '2026-12-07'-90 THEN 'THANH_LY' ELSE 'CHO_XU_LY' END,
 CASE WHEN returned<DATE '2026-12-07'-90 THEN returned+30 ELSE returned END,
 CASE WHEN returned<DATE '2026-12-07'-90 THEN 'Mo phong: dong ho so, thanh ly sau 30 ngay; khong sinh doanh thu thanh ly' END
FROM m06_return;

-- Ton hien tai: lo moi sau luong da ban theo FIFO; hai SKU rate=0 la lo ton 120 ngay.
INSERT INTO "SanPham" ("soSerial","maNCC","maDongSP","giaNhap","ngayNhapKhoBanDau","trangThai","soLanDoiTra","soLanSua")
SELECT 'M06-Z-2026-'||lpad(m.id::text,2,'0')||'-'||lpad(n::text,3,'0'),'NCC-2006-800001',
 'DSP-'||m.first_year||'-'||(800000+m.id),round(m.last_price*m.cost_ratio),
 CASE WHEN m.id IN(19,20) THEN DATE '2026-12-07'-120 ELSE DATE '2026-12-07' END,'SAN_SANG_BAN',0,0
FROM m06_catalog m CROSS JOIN LATERAL generate_series(1,CASE WHEN m.id IN(19,20) THEN 60 ELSE 18 END) g(n)
WHERE m.last_year=2026;

CREATE TEMP TABLE m06_month ON COMMIT DROP AS
WITH flows AS (
 SELECT h."ngayLap" AS d,c."tienSauKhuyenMai" AS amount FROM "HoaDon" h JOIN "ChiTietHoaDon" c USING("maHD")
 WHERE h."maHD" IN(SELECT invoice FROM m06_sale)
 UNION ALL SELECT p."ngayHoanTat",-c."tienSauKhuyenMai" FROM "PhieuTra" p
 JOIN "ChiTietPhieuTra" t USING("maPhieuTra") JOIN "ChiTietHoaDon" c ON c."maHD"=t."maHD" AND c."soSerial"=t."soSerial"
 WHERE p."maPhieuTra" IN(SELECT 'PT-'||extract(year FROM returned)::int||'-'||(800000+return_no) FROM m06_return)
)
SELECT date_trunc('month',d)::date AS month,sum(amount) AS revenue FROM flows GROUP BY 1;
DO $$
DECLARE yr record;gfc_before numeric;gfc_after numeric;demand_before numeric;demand_after numeric;
BEGIN
 IF (SELECT count(DISTINCT y) FROM m06_sale)<>21
   OR EXISTS(SELECT 1 FROM m06_sale s JOIN m06_catalog m ON m.id=s.model
     JOIN "NhanVien" n ON n."maNV"=s.staff WHERE s.y NOT BETWEEN m.first_year AND m.last_year
       OR s.receipt>s.sold OR n."ngayVaoLam">s.sold OR s.sold>DATE '2026-12-07') THEN
  RAISE EXCEPTION 'M06 dates, technology era or staff chronology failed';
 END IF;
 IF EXISTS(SELECT serial FROM m06_sale GROUP BY serial HAVING count(*)>1)
   OR EXISTS(SELECT 1 FROM m06_sale WHERE sold BETWEEN DATE '2020-04-01' AND DATE '2020-04-22'
      OR sold BETWEEN DATE '2021-07-09' AND DATE '2021-09-30') THEN
  RAISE EXCEPTION 'M06 duplicate serial or closure-window sales';
 END IF;
 IF EXISTS(SELECT 1 FROM "DongSanPham" d JOIN m06_catalog m ON d."maDongSP"='DSP-'||m.first_year||'-'||(800000+m.id)
   WHERE d."soLuongTon"<>(SELECT count(*) FROM "SanPham" s WHERE s."maDongSP"=d."maDongSP" AND s."trangThai"='SAN_SANG_BAN')) THEN
  RAISE EXCEPTION 'M06 inventory counter mismatch';
 END IF;
 IF EXISTS(SELECT 1 FROM m06_sale s JOIN "ChiTietHoaDon" c ON c."maHD"=s.invoice AND c."soSerial"=s.serial
   WHERE c."tienKhuyenMaiThucTe"<>round(s.price*coalesce(s.discount,0)/100)
     OR c."tienSauKhuyenMai"<>c."tienTruocKhuyenMai"-c."tienKhuyenMaiThucTe"
     OR c."tienThue"<>round(c."tienSauKhuyenMai"*c."thueSuatTaiLucBan"/100)) THEN
  RAISE EXCEPTION 'M06 monetary rounding mismatch';
 END IF;
 IF EXISTS(SELECT 1 FROM m06_sale s LEFT JOIN "KhuyenMai" k ON k."maKM"=s.campaign
   WHERE s.campaign IS NOT NULL AND (k."maKM" IS NULL OR s.sold NOT BETWEEN k."ngayBatDau" AND k."ngayKetThuc"
    OR k."tyLeGiam" IS DISTINCT FROM s.discount OR NOT EXISTS(SELECT 1 FROM "ChiTietKhuyenMai" c
      WHERE c."maKM"=s.campaign AND c."maDongSP"=s.ma_dong))) THEN
  RAISE EXCEPTION 'M06 promotion snapshot mismatch';
 END IF;
 IF EXISTS(SELECT 1 FROM "PhieuTra" p JOIN "ChiTietPhieuTra" t USING("maPhieuTra")
   JOIN "ChiTietHoaDon" c ON c."maHD"=t."maHD" AND c."soSerial"=t."soSerial"
   WHERE t."soSerial" LIKE 'M06-S-%' AND (p."tienKhachDua"<>c."tienSauKhuyenMai"+c."tienThue"
    OR (p."tienKhachDua">=3000000 AND (p."trangThaiDuyet"<>'DA_DUYET' OR p."nhanVienDuyet" IS NULL)))) THEN
  RAISE EXCEPTION 'M06 refund approval mismatch';
 END IF;
 SELECT sum(revenue) INTO gfc_before FROM m06_month WHERE month BETWEEN DATE '2008-01-01' AND DATE '2008-12-01';
 SELECT sum(revenue) INTO gfc_after FROM m06_month WHERE month BETWEEN DATE '2009-01-01' AND DATE '2009-12-01';
 SELECT sum(revenue) INTO demand_before FROM m06_month WHERE month BETWEEN DATE '2022-01-01' AND DATE '2022-12-01';
 SELECT sum(revenue) INTO demand_after FROM m06_month WHERE month BETWEEN DATE '2023-01-01' AND DATE '2023-12-01';
 IF gfc_after>=gfc_before OR demand_after>=demand_before THEN RAISE EXCEPTION 'M06 annual shock direction failed'; END IF;
 IF (SELECT coalesce(sum(revenue),0) FROM m06_month WHERE month BETWEEN DATE '2021-07-01' AND DATE '2021-09-01')
    >=(SELECT sum(revenue)*.30 FROM m06_month WHERE month BETWEEN DATE '2019-07-01' AND DATE '2019-09-01')
   OR (SELECT sum(revenue) FROM m06_month WHERE month BETWEEN DATE '2021-10-01' AND DATE '2021-12-01')
    <=(SELECT sum(revenue) FROM m06_month WHERE month BETWEEN DATE '2020-10-01' AND DATE '2020-12-01') THEN
  RAISE EXCEPTION 'M06 COVID trough or recovery direction failed';
 END IF;
 FOR yr IN SELECT y,count(DISTINCT invoice) AS bills,count(*) AS units FROM m06_sale GROUP BY y ORDER BY y LOOP
  RAISE NOTICE 'M06 year %: % invoices, % units',yr.y,yr.bills,yr.units;
 END LOOP;
 RAISE NOTICE 'M06 FINAL: % invoices, % sold units, % returns; GFC 2009 YoY % pct, demand 2023 YoY % pct',
  (SELECT count(DISTINCT invoice) FROM m06_sale),(SELECT count(*) FROM m06_sale),(SELECT count(*) FROM m06_return),
  round((gfc_after/gfc_before-1)*100,1),round((demand_after/demand_before-1)*100,1);
END $$;

-- PHU LUC CUOI V23: Minh Quy, hai hoa don chua lap phieu de nhan vien demo UC006/UC018.
-- KhachHang la ho so khach, khong phai tai khoan dang nhap. Ngay demo 07/12/2026.
INSERT INTO "KhachHang" ("maKH","hoTen","soDienThoai","diaChi")
VALUES ('KH-2026-899901','Minh Quý','0903372311','');
INSERT INTO "SanPham" ("soSerial","maNCC","maDongSP","giaNhap","ngayNhapKhoBanDau","trangThai","soLanDoiTra","soLanSua")
VALUES
 ('M06-DEMO-TRA-001','NCC-2006-800001','DSP-2015-800014',12367000,DATE '2026-12-01','DA_BAN',0,0),
 ('M06-DEMO-DOI-001','NCC-2006-800001','DSP-2016-800016',2722200,DATE '2026-12-01','DA_BAN',0,0);
INSERT INTO "HoaDon" ("maHD","ngayLap","nhanVienLap","khachHang","trangThaiThanhToan")
VALUES ('HD-2026-899901',DATE '2026-12-07','NVBANHANG-2026-001','KH-2026-899901',true),
       ('HD-2026-899902',DATE '2026-12-07','NVBANHANG-2026-001','KH-2026-899901',true);
INSERT INTO "ChiTietHoaDon" ("maHD","soSerial","maDongSP","soLuong","donGiaBanTaiLucBan","thueSuatTaiLucBan",
 "maKM","tyLeGiamTaiLucBan","tienKhuyenMaiThucTe","tienTruocKhuyenMai","tienSauKhuyenMai","tienThue")
VALUES
 ('HD-2026-899901','M06-DEMO-TRA-001','DSP-2015-800014',1,14900000,10,NULL,NULL,0,14900000,14900000,1490000),
 ('HD-2026-899902','M06-DEMO-DOI-001','DSP-2016-800016',1,3490000,10,NULL,NULL,0,3490000,3490000,349000);
DO $$ BEGIN
 IF (SELECT count(*) FROM "HoaDon" WHERE "khachHang"='KH-2026-899901' AND "trangThaiThanhToan")<>2
 OR (SELECT sum("tienSauKhuyenMai"+"tienThue") FROM "ChiTietHoaDon" WHERE "maHD"='HD-2026-899901')<>16390000
 OR (SELECT sum("tienSauKhuyenMai"+"tienThue") FROM "ChiTietHoaDon" WHERE "maHD"='HD-2026-899902')<>3839000
 OR NOT EXISTS(SELECT 1 FROM "SanPham" s JOIN "DongSanPham" d USING("maDongSP")
   WHERE s."soSerial"='M06-Z-2026-19-001' AND s."trangThai"='SAN_SANG_BAN' AND d."trangThaiKinhDoanh"
    AND d."donGiaBanTruocThue"+round(d."donGiaBanTruocThue"*d."thue"/100)=3619000)
 OR EXISTS(SELECT 1 FROM "PhieuTra" WHERE "hoaDon" IN('HD-2026-899901','HD-2026-899902'))
 OR EXISTS(SELECT 1 FROM "PhieuDoi" WHERE "hoaDon" IN('HD-2026-899901','HD-2026-899902')) THEN
  RAISE EXCEPTION 'V23 Minh Quy: invoices, exchange stock or initial demo state failed';
 END IF;
 IF EXISTS(SELECT 1 FROM "DongSanPham" d WHERE d."soLuongTon"<>(SELECT count(*) FROM "SanPham" s
    WHERE s."maDongSP"=d."maDongSP" AND s."trangThai"='SAN_SANG_BAN')) THEN
  RAISE EXCEPTION 'V23 Minh Quy: stock mismatch';
 END IF;
END $$;

