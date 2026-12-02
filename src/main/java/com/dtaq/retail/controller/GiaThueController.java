package com.dtaq.retail.controller;

import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.session.CurrentSession;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Nghiệp vụ cập nhật giá bán và thuế suất theo UC019.
 */
public final class GiaThueController {

  private static final Logger log = LoggerFactory.getLogger(GiaThueController.class);
  private static final String LOI_QUYEN = "Chỉ quản lý mới được cập nhật giá bán và thuế suất";

  private final DongSanPhamDao dongSanPhamDao;

  public GiaThueController(DongSanPhamDao dongSanPhamDao) {
    this.dongSanPhamDao = Objects.requireNonNull(dongSanPhamDao, "dongSanPhamDao");
  }

  public KetQua<CapNhatGiaThue> capNhat(
      String maDongSP,
      BigDecimal giaMoi,
      BigDecimal thueMoi) {
    yeuCauQuanLy();
    if (maDongSP == null || maDongSP.isBlank()) {
      return KetQua.loi("Mã dòng sản phẩm không được để trống");
    }
    if (giaMoi == null || giaMoi.compareTo(BigDecimal.ZERO) <= 0) {
      return KetQua.loi("Giá bán trước thuế không hợp lệ");
    }
    if (DongSanPhamController.coPhanLe(giaMoi)) {
      return KetQua.loi("Giá bán trước thuế phải là số nguyên (VND)");
    }
    if (thueMoi == null || thueMoi.compareTo(BigDecimal.ZERO) < 0 || thueMoi.compareTo(BigDecimal.valueOf(100)) > 0) {
      return KetQua.loi("Thuế suất không hợp lệ, phải nằm trong khoảng 0% đến 100%");
    }

    String maChuan = maDongSP.trim();
    try {
      Optional<DongSanPham> hienTai = dongSanPhamDao.findById(maChuan);
      if (hienTai.isEmpty()) {
        return KetQua.loi("Dòng sản phẩm không tồn tại");
      }

      DongSanPham dong = hienTai.get();
      BigDecimal giaCu = dong.donGiaBanTruocThue();
      BigDecimal thueCu = dong.thue();
      dongSanPhamDao.updateGiaThue(maChuan, giaMoi, thueMoi);
      return KetQua.thanhCong(
          new CapNhatGiaThue(maChuan, giaCu, giaMoi, thueCu, thueMoi),
          "Cập nhật giá bán và thuế suất thành công");
    } catch (Exception e) {
      log.warn("Không thể cập nhật giá và thuế cho {}: {}", maChuan, e.getMessage(), e);
      return KetQua.loi(DataAccessException.thongBao(e, "Không thể cập nhật giá và thuế"));
    }
  }

  public KetQua<CapNhatGiaThue> capNhatGiaThue(
      String maDongSP,
      BigDecimal giaMoi,
      BigDecimal thueMoi) {
    return capNhat(maDongSP, giaMoi, thueMoi);
  }

  /** Bắt buộc phiên đăng nhập hiện tại là Nhân viên quản lý đang hoạt động (UC019). */
  private static void yeuCauQuanLy() {
    boolean laQuanLy = CurrentSession.get()
        .map(nhanVien -> nhanVien.trangThaiHoatDong()
            && nhanVien.loaiQuyen() == LoaiQuyen.NHAN_VIEN_QUAN_LY)
        .orElse(false);
    if (!laQuanLy) {
      throw new SecurityException(LOI_QUYEN);
    }
  }

  public record CapNhatGiaThue(
      String maDongSP,
      BigDecimal giaCu,
      BigDecimal giaMoi,
      BigDecimal thueCu,
      BigDecimal thueMoi) {
  }

  public record KetQua<T>(boolean thanhCong, String thongBao, T duLieu) {
    public static <T> KetQua<T> thanhCong(T duLieu, String thongBao) {
      return new KetQua<>(true, thongBao, duLieu);
    }

    public static <T> KetQua<T> loi(String thongBao) {
      return new KetQua<>(false, thongBao, null);
    }
  }
}
