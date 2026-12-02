-- V22 - Du lieu MO PHONG mot cua hang dien may, 01/01/2026 den 02/12/2026 12:00 +07.
-- Nguon tham khao (doc ngay 02/12/2026, chi dung dinh huong, khong sao chep giao dich):
-- [1] NSO, 05/01/2026: ban le hang hoa/dich vu nam 2025 +9,2% danh nghia.
-- https://www.nso.gov.vn/du-lieu-va-so-lieu-thong-ke/2026/01/thong-cao-bao-chi-tinh-hinh-kinh-te-xa-hoi-quy-iv-va-nam-2025/
-- [2] Kafi Research, 17/06/2026: tu lanh 5T +55% YoY, mua cao diem may lanh;
-- bang nganh hang co TV, may giat, gia dung (trang 2).
-- https://finance.vietstock.vn/downloadedoc/20879
-- [3] DMX, 28/10/2026: doanh thu 9T +25% (+29% so sanh tuong duong).
-- https://cdnv2-tmdt.dmx.vn/dmxvn/investorrelations/files/posts/2026/10/0/f7/75/f7759125d2a449d790e9695c89179a9a.pdf
-- Gia dinh MO PHONG: xu huong tang 25% tu dau den cuoi ky (khong phai tang truong YoY),
-- dien lanh cao T4-T6, may say cao T8-T11, TV/gia dung manh truoc Tet va cuoi nam.
-- Cuoi tuan x1,28; ngay thuong x0,90; dip sale x1,65; bien dong x0,80..1,20
-- bang md5 co dinh. He so, gia, ty le tra ~1/61 va 10 mau hang deu do tac gia mo phong.
-- 16-19/02 dong cua theo kich ban; 02/12 chi tinh 4/13 gio mo cua (08:00-12:00).
-- Kho nhap lo Thu Hai/Thu Nam theo diem dat hang, FIFO theo ngay nhap/serial.
-- Co hai SKU du ton lau ngay de doi chieu bao cao ton va khuyen nghi.
-- Nhap hang duoc luu bang SanPham.giaNhap/ngayNhapKhoBanDau theo schema hien huu.
-- HoaDon va SanPham chi co DATE: gio cutoff la tham so sinh du lieu, DB khong luu gio giao dich.
-- Giu nguyen so lieu cu. Them SKU/khach rieng co nhan [V22], dung tai khoan demo V4.
-- Ma seed tinh san, khong tao sequence/default sinh ma. Va cham ma thi rollback ca migration.
-- Chay mot lan boi Flyway tren DB demo. Moi bang tam tu huy khi commit.

SET LOCAL DateStyle TO 'ISO, YMD';

CREATE TEMP TABLE v22_model (
  id integer PRIMARY KEY, name text, price numeric, rate numeric, margin numeric,
  season numeric[], initial_stock integer, tax numeric
) ON COMMIT DROP;

INSERT INTO v22_model VALUES
 (1,'Tivi 4K 55 inch',14900000,0.90,0.76,ARRAY[1.3,1.3,.8,.9,1,1.1,1,1,1,1.1,1.5,1.3],24,NULL),
 (2,'Tu lanh inverter 300L',12900000,1.10,0.79,ARRAY[1.1,1.1,.9,1.7,1.8,1.6,1.2,1,1,1,1.2,1.2],28,NULL),
 (3,'May giat cua truoc 9kg',9900000,0.90,0.78,ARRAY[1.2,1.1,.8,1,1,1.1,1.1,1.3,1.4,1.3,1.5,1.2],24,NULL),
 (4,'Dieu hoa inverter 1HP',8900000,1.20,0.80,ARRAY[.6,.6,1.1,2.5,2.8,2.2,1.3,.9,.7,.6,.6,.5],32,NULL),
 (5,'May loc nuoc RO',4900000,0.65,0.74,ARRAY[1,1,.9,1.3,1.4,1.3,1.1,1,1,1,1.2,1.1],20,NULL),
 (6,'Noi chien khong dau 5L',1590000,1.80,0.70,ARRAY[1.4,1.3,.9,1,1,1,1,1.1,1.1,1.2,1.6,1.4],42,NULL),
 (7,'Loa thanh mau cu',3490000,0.20,0.72,ARRAY[1.3,1.2,1,1,1,1,.6,.5,.4,.3,.3,.3],90,NULL),
 (8,'Quat dung tiet kiem dien',1290000,1.40,0.70,ARRAY[.6,.7,1.3,2.6,2.8,2.2,1.3,.9,.7,.6,.6,.5],36,NULL),
 (9,'May say quan ao 8kg',10900000,0.35,0.78,ARRAY[.9,.8,.6,.6,.6,.8,1.2,1.8,2,1.8,1.6,1.1],14,NULL),
 (10,'Bo dieu khien nha thong minh mau cu',1990000,0.09,0.68,ARRAY[1,1,1,1,1,1,.8,.7,.6,.5,.4,.4],80,NULL);

-- Thue dung lai cau hinh demo cua SKU dai dien cung danh muc, khong suy dien thue tu bao cao tai chinh.
UPDATE v22_model m SET tax = d."thue" FROM "DongSanPham" d
WHERE d."maDongSP" = 'DSP-2026-' || lpad((1 + (m.id-1)*4)::text,6,'0');

DO $$ BEGIN
  IF (SELECT count(*) FROM v22_model WHERE tax IS NOT NULL) <> 10
    OR (SELECT count(*) FROM "DanhMucSanPham" WHERE "maDanhMuc" IN
      (SELECT 'DM-2026-' || lpad(id::text,6,'0') FROM v22_model)) <> 10
    OR NOT EXISTS(SELECT 1 FROM "NhanVien" WHERE "loaiQuyen"='NHAN_VIEN_BAN_HANG'
      AND "trangThaiHoatDong" AND "ngayVaoLam" <= DATE '2026-01-01')
    OR NOT EXISTS(SELECT 1 FROM "NhanVien" WHERE "loaiQuyen"='NHAN_VIEN_QUAN_LY'
      AND "trangThaiHoatDong" AND "ngayVaoLam" <= DATE '2026-01-01')
    OR NOT EXISTS(SELECT 1 FROM "KhachHang") THEN
    RAISE EXCEPTION 'V22 requires the V4 demo catalog, customers and staff';
  END IF;
END $$;

-- 2000 khach hu cau de tan suat mua lai hop ly hon tap 60 khach cua V4.
-- Ho ten/SĐT la gia lap, khong lay tu nguon tai chinh hoac du lieu ca nhan that.
INSERT INTO "KhachHang" ("maKH","hoTen","soDienThoai","diaChi")
SELECT 'KH-2026-'||(220000+i), '[V22] '
  || (ARRAY['Nguyen','Tran','Le','Pham','Hoang','Vu','Dang','Bui','Do','Ngo'])[1+(i%10)] || ' '
  || (ARRAY['Minh','Thanh','Ngoc','Anh','Quoc','Thuy','Bao','Gia'])[1+((i/10)%8)] || ' '
  || (ARRAY['An','Binh','Chau','Dung','Giang','Ha','Khanh','Linh','Nam','Phuong','Quan','Tam','Trang'])[1+((i/80)%13)],
  '09922'||lpad(i::text,5,'0'),'Dia chi gia lap V22 - TP.HCM'
FROM generate_series(1,2000) AS g(i);

INSERT INTO "DongSanPham" ("maDongSP","tenDongSP","maDanhMuc","donViTinh","soLuongTon",
  "thue","donGiaBanTruocThue","trangThaiKinhDoanh","ngayNhapKho","ngayCapNhapCuoi")
SELECT 'DSP-2026-' || (220000+id), '[V22] ' || name, 'DM-2026-' || lpad(id::text,6,'0'),
  'Chiec',0,tax,price,true,DATE '2026-01-01',DATE '2026-12-02' FROM v22_model;

CREATE TEMP TABLE v22_campaign (id integer PRIMARY KEY, start_date date, end_date date, discount numeric, name text) ON COMMIT DROP;
INSERT INTO v22_campaign VALUES
 (1,'2026-01-25','2026-02-15',5,'Sam sua truoc Tet'),
 (2,'2026-04-01','2026-05-31',5,'Mua nong dien lanh'),
 (3,'2026-09-01','2026-09-07',6,'Tuan le gia dung'),
 (4,'2026-11-20','2026-11-30',9,'Cao diem cuoi thang 11'),
 (5,'2026-12-01','2026-12-02',4,'Dau thang 12');
INSERT INTO "KhuyenMai" ("maKM","tenKM","ngayBatDau","ngayKetThuc","tyLeGiam","moTa","dangApDung")
SELECT 'KM-2026-' || (220000+id),'[V22] ' || name,start_date,end_date,discount,
  'Chuong trinh mo phong V22, he so tac dong cau la gia dinh.',true FROM v22_campaign;
INSERT INTO "ChiTietKhuyenMai" ("maKM","maDongSP")
SELECT 'KM-2026-' || (220000+c.id),'DSP-2026-' || (220000+m.id)
FROM v22_campaign c CROSS JOIN v22_model m
WHERE c.id <> 2 OR m.id IN (2,4,5,8);

CREATE TEMP TABLE v22_stock (serial text PRIMARY KEY, model integer, receipt date, cost numeric, status text) ON COMMIT DROP;
CREATE TEMP TABLE v22_sale (seq integer PRIMARY KEY, invoice text, serial text, model integer, sold date,
  staff text, customer text, price numeric, tax numeric, campaign text, discount numeric, received date) ON COMMIT DROP;
CREATE TEMP TABLE v22_receipt (day date, model integer, quantity integer) ON COMMIT DROP;

DO $$
DECLARE
  cutoff constant timestamp := TIMESTAMP '2026-12-02 12:00:00'; -- local Asia/Ho_Chi_Minh
  d date := DATE '2026-01-01'; m record; s record; c record;
  staff_ids text[]; customer_ids text[];
  trend numeric; weekly numeric; event_factor numeric; noise numeric; rate numeric;
  demand integer; have integer; delivery integer; target integer;
  carry numeric[] := array_fill(0::numeric,ARRAY[10]);
  serial_no integer := 0; unit_no integer := 0; bill_no integer := 0; daily_unit integer;
  bill text; employee text; customer text; serial text; sale_price numeric; inbound_price numeric;
BEGIN
  SELECT array_agg("maNV" ORDER BY "maNV") INTO staff_ids FROM "NhanVien"
    WHERE "loaiQuyen"='NHAN_VIEN_BAN_HANG' AND "trangThaiHoatDong" AND "ngayVaoLam" <= d;
  SELECT array_agg("maKH" ORDER BY "maKH") INTO customer_ids FROM "KhachHang"
    WHERE "maKH" BETWEEN 'KH-2026-220001' AND 'KH-2026-222000';
  WHILE d <= cutoff::date LOOP
    daily_unit := 0;
    FOR m IN SELECT * FROM v22_model ORDER BY id LOOP
      trend := 1 + .25*(d-DATE '2026-01-01')/335;
      weekly := CASE WHEN extract(isodow FROM d) IN (6,7) THEN 1.28 ELSE .90 END;
      SELECT cp.* INTO c FROM v22_campaign cp
        WHERE d BETWEEN cp.start_date AND cp.end_date AND (cp.id<>2 OR m.id IN (2,4,5,8));
      event_factor := CASE WHEN c.id IS NULL THEN 1 ELSE 1.65 END;
      noise := .80 + (('x'||substr(md5(d::text||':'||m.id),1,6))::bit(24)::int % 41)/100.0;
      rate := m.rate*m.season[extract(month FROM d)::integer]*trend;
      SELECT count(*) INTO have FROM v22_stock WHERE model=m.id AND status='SAN_SANG_BAN';
      target := ceil(rate*event_factor*14)+4;
      delivery := CASE WHEN d=DATE '2026-01-01' THEN m.initial_stock
        WHEN d BETWEEN DATE '2026-02-16' AND DATE '2026-02-19' THEN 0
        WHEN extract(isodow FROM d) IN (1,4) AND have < ceil(rate*7)+2
          THEN greatest(0,target-have) ELSE 0 END;
      IF delivery > 0 THEN
        INSERT INTO v22_receipt VALUES(d,m.id,delivery);
        inbound_price := round(m.price*(1-.004*(extract(month FROM d)-1))*m.margin);
        FOR j IN 1..delivery LOOP
          serial_no := serial_no+1;
          INSERT INTO v22_stock VALUES('V22-2026-'||lpad(serial_no::text,6,'0'),m.id,d,inbound_price,'SAN_SANG_BAN');
        END LOOP;
      END IF;
      carry[m.id] := carry[m.id] + rate*weekly*event_factor*noise
        * CASE WHEN d=cutoff::date THEN 4.0/13 ELSE 1 END
        * CASE WHEN d BETWEEN DATE '2026-02-16' AND DATE '2026-02-19' THEN 0 ELSE 1 END;
      demand := floor(carry[m.id]);
      carry[m.id] := carry[m.id]-demand;
      sale_price := round(m.price*(1-.004*(extract(month FROM d)-1))/1000)*1000;
      FOR s IN SELECT * FROM v22_stock WHERE model=m.id AND status='SAN_SANG_BAN'
        ORDER BY receipt,serial LIMIT demand LOOP
        daily_unit := daily_unit+1;
        unit_no := unit_no+1;
        -- 4 hoa don/5 may: gio hang thu 4 co 2 may; nhan vien/khach duoc giu chung theo hoa don.
        IF daily_unit % 5 <> 0 THEN
          bill_no := bill_no+1;
          bill := 'HD-2026-'||(220000+bill_no);
          employee := staff_ids[1+(('x'||substr(md5(bill||':staff'),1,6))::bit(24)::int % array_length(staff_ids,1))];
          customer := customer_ids[1+(('x'||substr(md5(bill||':customer'),1,6))::bit(24)::int % array_length(customer_ids,1))];
        END IF;
        INSERT INTO v22_sale VALUES(unit_no,bill,s.serial,m.id,d,employee,customer,sale_price,m.tax,
          CASE WHEN c.id IS NULL THEN NULL ELSE 'KM-2026-'||(220000+c.id) END,c.discount,s.receipt);
        UPDATE v22_stock SET status='DA_BAN' WHERE v22_stock.serial=s.serial;
      END LOOP;
    END LOOP;
    d := d+1;
  END LOOP;
END $$;

-- Khoang 1,64% may ban duoc tra loi sau 2..5 ngay (nghi Tet doi den 20/02), truoc cutoff.
CREATE TEMP TABLE v22_return ON COMMIT DROP AS
SELECT s.*, CASE WHEN s.sold+2+(s.seq%4) BETWEEN DATE '2026-02-16' AND DATE '2026-02-19'
    THEN DATE '2026-02-20' ELSE s.sold+2+(s.seq%4) END AS returned,
  round(s.price*coalesce(s.discount,0)/100) AS saving,
  'PT-2026-'||(220000+s.seq) AS return_id
FROM v22_sale s WHERE s.seq%61=0 AND s.sold+2+(s.seq%4) <= DATE '2026-12-02';
UPDATE v22_stock st SET status='HANG_LOI' FROM v22_return r WHERE r.serial=st.serial;

INSERT INTO "SanPham" ("soSerial","maNCC","maDongSP","giaNhap","ngayNhapKhoBanDau","trangThai","soLanDoiTra","soLanSua")
SELECT st.serial,'NCC-2026-'||lpad(st.model::text,6,'0'),'DSP-2026-'||(220000+st.model),
  st.cost,st.receipt,st.status,CASE WHEN st.status='HANG_LOI' THEN 1 ELSE 0 END,0 FROM v22_stock st;
INSERT INTO "HoaDon" ("maHD","ngayLap","nhanVienLap","khachHang","trangThaiThanhToan")
SELECT DISTINCT invoice,sold,staff,customer,true FROM v22_sale;
INSERT INTO "ChiTietHoaDon" ("maHD","soSerial","maDongSP","soLuong","donGiaBanTaiLucBan",
  "thueSuatTaiLucBan","maKM","tyLeGiamTaiLucBan","tienKhuyenMaiThucTe","tienTruocKhuyenMai","tienSauKhuyenMai","tienThue")
SELECT invoice,serial,'DSP-2026-'||(220000+model),1,price,tax,campaign,discount,
  round(price*coalesce(discount,0)/100),price,price-round(price*coalesce(discount,0)/100),
  round((price-round(price*coalesce(discount,0)/100))*tax/100) FROM v22_sale;

INSERT INTO "PhieuTra" ("maPhieuTra","nhanVienLap","hoaDon","ngayTao","ngayHoanTat","trangThaiDuyet",
  "trangThaiXuLyPhieu","nhanVienDuyet","ngayDuyet","lyDoDuyet","tienKhachDua")
SELECT r.return_id,r.staff,r.invoice,r.returned-1,r.returned,
  CASE WHEN ct."tienSauKhuyenMai"+ct."tienThue">=3000000 THEN 'DA_DUYET' ELSE 'KHONG_CAN_DUYET' END,
  'HOAN_TAT',CASE WHEN ct."tienSauKhuyenMai"+ct."tienThue">=3000000 THEN manager.id END,
  CASE WHEN ct."tienSauKhuyenMai"+ct."tienThue">=3000000 THEN r.returned END,
  'Mo phong: kiem tra loi va hoan theo snapshot goc',ct."tienSauKhuyenMai"+ct."tienThue"
FROM v22_return r JOIN "ChiTietHoaDon" ct ON ct."maHD"=r.invoice AND ct."soSerial"=r.serial
CROSS JOIN (SELECT min("maNV") AS id FROM "NhanVien" WHERE "loaiQuyen"='NHAN_VIEN_QUAN_LY'
  AND "trangThaiHoatDong" AND "ngayVaoLam"<=DATE '2026-01-01') manager;
INSERT INTO "ChiTietPhieuTra" ("maPhieuTra","maHD","soSerial","tinhTrangHangTra","lyDoTra")
SELECT return_id,invoice,serial,'HANG_LOI','[V22] Loi ky thuat sau khi giao, da doi chieu serial' FROM v22_return;
INSERT INTO "SanPhamLoi" ("maLoi","soSerial","maPhieuTra","moTaLoi","ngayGhiNhan","tinhTrangXuLy")
SELECT 'SPL-2026-'||(220000+seq),serial,return_id,'[V22] Cho xu ly bao hanh sau hoan tra',returned,'CHO_XU_LY' FROM v22_return;

-- Gia hien tai khop muc gia thang 12. Gia/thue/khuyen mai cua hoa don lich su la snapshot rieng.
UPDATE "DongSanPham" d SET "donGiaBanTruocThue"=round(m.price*(1-.004*11)/1000)*1000,
  "ngayNhapKho"=st.first_receipt,"ngayCapNhapCuoi"=DATE '2026-12-02'
FROM v22_model m JOIN (SELECT model,min(receipt) AS first_receipt FROM v22_stock GROUP BY model) st ON st.model=m.id
WHERE d."maDongSP"='DSP-2026-'||(220000+m.id);

-- Self-check bat buoc: neu sai thi Flyway rollback toan bo V22.
DO $$ BEGIN
  IF NOT EXISTS(SELECT 1 FROM v22_sale WHERE sold=DATE '2026-12-02')
    OR EXISTS(SELECT 1 FROM v22_sale WHERE sold>DATE '2026-12-02' OR received>sold)
    OR EXISTS(SELECT 1 FROM v22_stock WHERE receipt>DATE '2026-12-02') THEN
    RAISE EXCEPTION 'V22 cutoff or receipt-before-sale check failed';
  END IF;
  IF EXISTS(SELECT 1 FROM "DongSanPham" d JOIN v22_model m ON d."maDongSP"='DSP-2026-'||(220000+m.id)
    WHERE d."soLuongTon"<>(SELECT count(*) FROM "SanPham" sp WHERE sp."maDongSP"=d."maDongSP" AND sp."trangThai"='SAN_SANG_BAN')) THEN
    RAISE EXCEPTION 'V22 stock counter mismatch';
  END IF;
  IF EXISTS(SELECT 1 FROM v22_sale s JOIN "ChiTietHoaDon" ct ON ct."maHD"=s.invoice AND ct."soSerial"=s.serial
    WHERE ct."tienSauKhuyenMai"<>ct."tienTruocKhuyenMai"-ct."tienKhuyenMaiThucTe"
      OR ct."tienThue"<>round(ct."tienSauKhuyenMai"*ct."thueSuatTaiLucBan"/100)) THEN
    RAISE EXCEPTION 'V22 money snapshot mismatch';
  END IF;
  IF EXISTS(SELECT serial FROM v22_sale GROUP BY serial HAVING count(*)>1)
    OR (SELECT sum(quantity) FROM v22_receipt)<>(SELECT count(*) FROM v22_stock)
    OR (SELECT count(*) FROM v22_stock)<>(SELECT count(*) FROM v22_sale)
       +(SELECT count(*) FROM v22_stock WHERE status='SAN_SANG_BAN') THEN
    RAISE EXCEPTION 'V22 serial flow mismatch';
  END IF;
  IF EXISTS(SELECT 1 FROM v22_return r JOIN "PhieuTra" pt ON pt."maPhieuTra"=r.return_id
    JOIN "ChiTietHoaDon" ct ON ct."maHD"=r.invoice AND ct."soSerial"=r.serial
    WHERE pt."tienKhachDua"<>ct."tienSauKhuyenMai"+ct."tienThue"
      OR (pt."tienKhachDua">=3000000 AND pt."trangThaiDuyet"<>'DA_DUYET')) THEN
    RAISE EXCEPTION 'V22 refund snapshot or approval mismatch';
  END IF;
  IF EXISTS(SELECT 1 FROM v22_sale s JOIN "KhuyenMai" km ON km."maKM"=s.campaign
    WHERE s.sold NOT BETWEEN km."ngayBatDau" AND km."ngayKetThuc"
      OR s.discount<>km."tyLeGiam" OR NOT EXISTS(SELECT 1 FROM "ChiTietKhuyenMai" ct
        WHERE ct."maKM"=s.campaign AND ct."maDongSP"='DSP-2026-'||(220000+s.model))) THEN
    RAISE EXCEPTION 'V22 promotion membership or validity mismatch';
  END IF;
  RAISE NOTICE 'V22 complete: % receipts, % serials, % invoices, % sold units, % returns; cutoff 2026-12-02 12:00 +07',
    (SELECT count(*) FROM v22_receipt),(SELECT count(*) FROM v22_stock),
    (SELECT count(DISTINCT invoice) FROM v22_sale),(SELECT count(*) FROM v22_sale),(SELECT count(*) FROM v22_return);
END $$;
