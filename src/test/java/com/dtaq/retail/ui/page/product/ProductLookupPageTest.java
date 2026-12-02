package com.dtaq.retail.ui.page.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.dtaq.retail.controller.TraCuuSanPhamController;
import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.dao.SanPhamDao;
import com.dtaq.retail.dao.Trang;
import com.dtaq.retail.entity.DanhMucSanPham;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.entity.SanPham;
import com.dtaq.retail.entity.TrangThaiSanPham;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.ui.component.PagedLoader;
import com.dtaq.retail.ui.shell.PageId;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Kiểm thử khởi tạo màn hình tra cứu sản phẩm và tồn kho. */
class ProductLookupPageTest {

  @AfterEach
  void xoaPhien() {
    CurrentSession.clear();
  }

  @Test
  @DisplayName("Trang ProductLookupPage phải có id, tiêu đề và section đúng")
  void pageProperties_ok() {
    TraCuuSanPhamController controller = new TraCuuSanPhamController(new FakeSanPhamDao(), new FakeDongSanPhamDao());
    ProductLookupPage page = new ProductLookupPage(controller);

    assertEquals(PageId.PRODUCT_LOOKUP, page.id());
    assertEquals("Tra cứu sản phẩm", page.title());
    assertEquals("Bán hàng", page.section());
    assertFalse(page.scrollable());
    assertNotNull(page.view());
  }

  @Test
  @DisplayName("Mở trang nạp sẵn trang 1, chỉ truy vấn trang 2 khi chuyển trang và giữ bộ nhớ đệm trong phiên")
  void onShowNapTrangDauVaGiuBoDemKhiChuyenTrang() throws Exception {
    CurrentSession.set(new NhanVien("NV-1", "Nhân viên", "0900000002", null,
        LocalDate.of(2026, 1, 1), "nvbh", "hash", LoaiQuyen.NHAN_VIEN_BAN_HANG, true));
    FakeDongSanPhamDao dongDao = new FakeDongSanPhamDao(25);
    TraCuuSanPhamController controller = new TraCuuSanPhamController(new FakeSanPhamDao(), dongDao);
    ProductLookupPage[] ref = new ProductLookupPage[1];
    SwingUtilities.invokeAndWait(() -> {
      ref[0] = new ProductLookupPage(controller);
      ref[0].onShow();
    });
    waitUntil(() -> dongDao.soLanGoiTimTrang.get() == 1);
    Thread.sleep(150);
    SwingUtilities.invokeAndWait(() -> {});
    assertEquals(List.of(0), dongDao.cacOffsetDaGoi, "lần mở đầu chỉ được nạp trang 1 (offset 0)");

    var field = ProductLookupPage.class.getDeclaredField("ketQuaTrang");
    field.setAccessible(true);
    PagedLoader<?> loader = (PagedLoader<?>) field.get(ref[0]);

    // Chuyển sang trang 2: truy vấn thêm đúng trang 2.
    SwingUtilities.invokeAndWait(() -> loader.chuyenTrang(2));
    waitUntil(() -> dongDao.soLanGoiTimTrang.get() == 2);
    Thread.sleep(150);
    SwingUtilities.invokeAndWait(() -> {});
    assertEquals(List.of(0, 20), dongDao.cacOffsetDaGoi);

    // Quay lại trang 1 và mở lại màn hình: dùng bộ nhớ đệm phiên, không truy vấn thêm.
    SwingUtilities.invokeAndWait(() -> {
      loader.chuyenTrang(1);
      ref[0].onShow();
    });
    Thread.sleep(150);
    assertEquals(2, dongDao.soLanGoiTimTrang.get(), "quay lại trang đã tải không được truy vấn lại");
  }

  private static void waitUntil(java.util.function.BooleanSupplier ok) throws InterruptedException {
    long deadline = System.currentTimeMillis() + 5_000;
    while (!ok.getAsBoolean() && System.currentTimeMillis() < deadline) {
      Thread.sleep(20);
    }
  }

  private static final class FakeSanPhamDao implements SanPhamDao {
    @Override
    public void insert(Connection ketNoi, SanPham sanPham) {}

    @Override
    public Optional<SanPham> findById(String soSerial) {
      return Optional.empty();
    }

    @Override
    public List<SanPham> findByDongSanPham(String maDongSP) {
      return List.of();
    }

    @Override
    public List<SanPham> findByTrangThai(TrangThaiSanPham trangThai) {
      return List.of();
    }

    @Override
    public List<SanPham> findAll() {
      return List.of();
    }

    @Override
    public void updateTrangThai(String soSerial, TrangThaiSanPham trangThai) {}
  }

  private static final class FakeDongSanPhamDao implements DongSanPhamDao {
    private final List<DongSanPham> ds = new ArrayList<>();
    final AtomicInteger soLanGoiTimTrang = new AtomicInteger();
    final List<Integer> cacOffsetDaGoi = java.util.Collections.synchronizedList(new ArrayList<>());

    FakeDongSanPhamDao() {
      this(0);
    }

    FakeDongSanPhamDao(int soDong) {
      DanhMucSanPham dm = new DanhMucSanPham("DM-2026-000001", "Tivi", null);
      for (int i = 1; i <= soDong; i++) {
        ds.add(new DongSanPham(String.format("DSP-2026-%06d", i), "Sản phẩm " + i, dm, "Chiếc",
            1, BigDecimal.TEN, new BigDecimal("1000000"), true, null, null));
      }
    }

    @Override
    public void insert(Connection ketNoi, DongSanPham dongSanPham) {}

    @Override
    public Optional<DongSanPham> findById(String maDongSP) {
      return Optional.empty();
    }

    @Override
    public List<DongSanPham> findAll() {
      return List.copyOf(ds);
    }

    @Override
    public Trang<DongSanPham> timTrang(String tuKhoa, int boQua, int gioiHan) {
      soLanGoiTimTrang.incrementAndGet();
      cacOffsetDaGoi.add(boQua);
      return Trang.cat(ds, boQua, gioiHan);
    }

    @Override
    public List<DongSanPham> findByDanhMuc(String maDanhMuc) {
      return List.of();
    }

    @Override
    public void updateSoLuongTon(String maDongSP, int soLuongTon) {}

    @Override
    public void updateTrangThaiKinhDoanh(String maDongSP, boolean trangThaiKinhDoanh) {}
  }
}
