package com.dtaq.retail.controller;

import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.dao.NhaCungCapDao;
import com.dtaq.retail.dao.SanPhamDao;
import com.dtaq.retail.entity.DongSanPham;
import com.dtaq.retail.entity.NhaCungCap;
import com.dtaq.retail.entity.SanPham;
import com.dtaq.retail.entity.TrangThaiSanPham;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.util.ExcelImporter;
import com.dtaq.retail.util.ExcelTemplate;
import java.io.File;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Xử lý nghiệp vụ thêm máy mới vào kho và đồng bộ số lượng tồn theo UC008.
 */
public final class SanPhamController {

  private static final Logger log = LoggerFactory.getLogger(SanPhamController.class);

  private final SanPhamDao sanPhamDao;
  private final DongSanPhamDao dongSanPhamDao;
  private final NhaCungCapDao nhaCungCapDao;
  private final DataSource dataSource;

  public SanPhamController(
      SanPhamDao sanPhamDao,
      DongSanPhamDao dongSanPhamDao,
      NhaCungCapDao nhaCungCapDao,
      DataSource dataSource) {
    this.sanPhamDao = Objects.requireNonNull(sanPhamDao, "sanPhamDao");
    this.dongSanPhamDao = Objects.requireNonNull(dongSanPhamDao, "dongSanPhamDao");
    this.nhaCungCapDao = Objects.requireNonNull(nhaCungCapDao, "nhaCungCapDao");
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
  }

  public KetQua<SanPham> themMay(
      String soSerial,
      String maNCC,
      String maDongSP,
      BigDecimal giaNhap,
      LocalDate ngayNhapKhoBanDau,
      TrangThaiSanPham trangThai) {
    CurrentSession.yeuCauDangHoatDong();

    if (soSerial == null || soSerial.isBlank()) {
      return KetQua.loi("Số serial không được để trống");
    }
    if (giaNhap == null || giaNhap.compareTo(BigDecimal.ZERO) < 0) {
      return KetQua.loi("Giá nhập không hợp lệ");
    }
    if (giaNhap.stripTrailingZeros().scale() > 0) {
      return KetQua.loi("Giá nhập phải là số nguyên (VND)");
    }
    if (ngayNhapKhoBanDau != null && ngayNhapKhoBanDau.isAfter(LocalDate.now())) {
      return KetQua.loi("Ngày nhập kho ban đầu không được ở tương lai");
    }
    if (trangThai == null) {
      return KetQua.loi("Trạng thái sản phẩm không được để trống");
    }

    String serialChuanHoa = soSerial.trim();
    String maNccChuanHoa = maNCC == null ? "" : maNCC.trim();
    String maDongChuanHoa = maDongSP == null ? "" : maDongSP.trim();

    Optional<SanPham> tonTai = sanPhamDao.findById(serialChuanHoa);
    if (tonTai.isPresent()) {
      return KetQua.loi("Số serial đã tồn tại trong hệ thống");
    }

    Optional<NhaCungCap> nhaCungCap = nhaCungCapDao.findById(maNccChuanHoa);
    if (nhaCungCap.isEmpty()) {
      return KetQua.loi("Nhà cung cấp không tồn tại");
    }

    Optional<DongSanPham> dongSanPham = dongSanPhamDao.findById(maDongChuanHoa);
    if (dongSanPham.isEmpty()) {
      return KetQua.loi("Dòng sản phẩm không tồn tại");
    }
    if (!dongSanPham.get().trangThaiKinhDoanh()) {
      return KetQua.loi("Dòng sản phẩm đang ngừng kinh doanh");
    }

    try (Connection ketNoi = dataSource.getConnection()) {
      boolean oldAutoCommit = ketNoi.getAutoCommit();
      ketNoi.setAutoCommit(false);
      try {
        SanPham sanPham = new SanPham(
            serialChuanHoa,
            nhaCungCap.get(),
            dongSanPham.get(),
            giaNhap,
            ngayNhapKhoBanDau == null ? LocalDate.now() : ngayNhapKhoBanDau,
            trangThai,
            0,
            0);
        sanPhamDao.insert(ketNoi, sanPham);
        ketNoi.commit();
        return KetQua.thanhCong(sanPham, "Thêm máy mới thành công");
      } catch (Exception e) {
        quayLuiAnToan(ketNoi, e);
        throw e;
      } finally {
        khoiPhucAutoCommit(ketNoi, oldAutoCommit);
      }
    } catch (SQLException | DataAccessException e) {
      log.error("Lỗi khi lưu máy mới: {}", serialChuanHoa, e);
      return KetQua.loi(DataAccessException.thongBao(e, "Không thể lưu máy mới"));
    }
  }

  public KetQua<SanPham> capNhat(
      String soSerial,
      String maNCC,
      String maDongSP,
      BigDecimal giaNhap,
      LocalDate ngayNhapKhoBanDau,
      TrangThaiSanPham trangThai) {
    CurrentSession.yeuCauDangHoatDong();

    if (soSerial == null || soSerial.isBlank()) {
      return KetQua.loi("Số serial không được để trống");
    }
    if (giaNhap == null || giaNhap.compareTo(BigDecimal.ZERO) < 0) {
      return KetQua.loi("Giá nhập không hợp lệ");
    }
    if (giaNhap.stripTrailingZeros().scale() > 0) {
      return KetQua.loi("Giá nhập phải là số nguyên (VND)");
    }
    if (ngayNhapKhoBanDau != null && ngayNhapKhoBanDau.isAfter(LocalDate.now())) {
      return KetQua.loi("Ngày nhập kho ban đầu không được ở tương lai");
    }
    if (trangThai == null) {
      return KetQua.loi("Trạng thái sản phẩm không được để trống");
    }

    String serialChuanHoa = soSerial.trim();
    String maNccChuanHoa = maNCC == null ? "" : maNCC.trim();
    String maDongChuanHoa = maDongSP == null ? "" : maDongSP.trim();

    Optional<SanPham> sanPhamCu = sanPhamDao.findById(serialChuanHoa);
    if (sanPhamCu.isEmpty()) {
      return KetQua.loi("Không tìm thấy sản phẩm để cập nhật");
    }

    Optional<NhaCungCap> nhaCungCap = nhaCungCapDao.findById(maNccChuanHoa);
    if (nhaCungCap.isEmpty()) {
      return KetQua.loi("Nhà cung cấp không tồn tại");
    }

    Optional<DongSanPham> dongSanPham = dongSanPhamDao.findById(maDongChuanHoa);
    if (dongSanPham.isEmpty()) {
      return KetQua.loi("Dòng sản phẩm không tồn tại");
    }
    if (!dongSanPham.get().trangThaiKinhDoanh()) {
      return KetQua.loi("Dòng sản phẩm đang ngừng kinh doanh");
    }

    String maDongCu = sanPhamCu.get().dongSanPham().maDongSP();
    // XBR-04/RB38-39: trạng thái máy chỉ đổi qua bán hàng, đổi/trả, xử lý sản phẩm lỗi.
    if (trangThai != sanPhamCu.get().trangThai()) {
      return KetQua.loi(
          "Trạng thái máy chỉ thay đổi qua bán hàng, đổi/trả hoặc xử lý sản phẩm lỗi");
    }
    if (!maDongCu.equals(maDongChuanHoa)
        && sanPhamCu.get().trangThai() != TrangThaiSanPham.SAN_SANG_BAN) {
      return KetQua.loi("Chỉ đổi được dòng sản phẩm của máy đang sẵn sàng bán");
    }
    SanPham sanPhamCapNhat = new SanPham(
        serialChuanHoa,
        nhaCungCap.get(),
        dongSanPham.get(),
        giaNhap,
        ngayNhapKhoBanDau == null ? sanPhamCu.get().ngayNhapKhoBanDau() : ngayNhapKhoBanDau,
        trangThai,
        sanPhamCu.get().soLanDoiTra(),
        sanPhamCu.get().soLanSua());

    try (Connection ketNoi = dataSource.getConnection()) {
      boolean oldAutoCommit = ketNoi.getAutoCommit();
      ketNoi.setAutoCommit(false);
      try {
        // Khóa dòng máy trong giao dịch để tránh sửa đè máy vừa bị bán hoặc đổi trạng thái ở quầy khác.
        try (PreparedStatement khoa = ketNoi.prepareStatement(
            "SELECT \"trangThai\", \"maDongSP\" FROM \"SanPham\" WHERE \"soSerial\" = ? FOR UPDATE")) {
          khoa.setString(1, serialChuanHoa);
          try (ResultSet rs = khoa.executeQuery()) {
            if (!rs.next()) {
              throw new DataAccessException("Không tìm thấy sản phẩm để cập nhật");
            }
            TrangThaiSanPham trangThaiThucTe = TrangThaiSanPham.valueOf(rs.getString(1));
            String maDongThucTe = rs.getString(2);
            if (trangThai != trangThaiThucTe) {
              throw new DataAccessException(
                  "Trạng thái máy vừa thay đổi. Vui lòng tải lại danh sách trước khi cập nhật");
            }
            if (!maDongThucTe.equals(maDongChuanHoa)
                && trangThaiThucTe != TrangThaiSanPham.SAN_SANG_BAN) {
              throw new DataAccessException(
                  "Chỉ đổi được dòng sản phẩm của máy đang sẵn sàng bán");
            }
          }
        }
        sanPhamDao.update(ketNoi, sanPhamCapNhat);
        ketNoi.commit();
        return KetQua.thanhCong(sanPhamCapNhat, "Cập nhật thông tin máy thành công");
      } catch (Exception e) {
        quayLuiAnToan(ketNoi, e);
        throw e;
      } finally {
        khoiPhucAutoCommit(ketNoi, oldAutoCommit);
      }
    } catch (SQLException | DataAccessException e) {
      log.error("Lỗi khi cập nhật máy: {}", serialChuanHoa, e);
      return KetQua.loi(DataAccessException.thongBao(e, "Không thể cập nhật máy"));
    }
  }

  public static ExcelImporter.ImportSpec specNhapSanPham() {
    return new ExcelImporter.ImportSpec(
        ExcelTemplate.TEN_SHEET_DU_LIEU,
        List.of(
            new ExcelImporter.CotNhap("Số serial", ExcelImporter.KieuDuLieu.CHUOI, true, List.of()),
            new ExcelImporter.CotNhap("Mã nhà cung cấp", ExcelImporter.KieuDuLieu.CHUOI, true, List.of()),
            new ExcelImporter.CotNhap("Mã dòng sản phẩm", ExcelImporter.KieuDuLieu.CHUOI, true, List.of()),
            new ExcelImporter.CotNhap("Giá nhập", ExcelImporter.KieuDuLieu.SO_THAP_PHAN, true, List.of()),
            new ExcelImporter.CotNhap("Ngày nhập kho ban đầu", ExcelImporter.KieuDuLieu.NGAY, true, List.of()),
            new ExcelImporter.CotNhap("Trạng thái", ExcelImporter.KieuDuLieu.ENUM, false,
                List.of(TrangThaiSanPham.SAN_SANG_BAN.name()))),
        5000);
  }

  public KetQua<NhapKetQua> nhapDanhSach(File tep) {
    CurrentSession.yeuCauDangHoatDong();
    if (tep == null || !tep.isFile()) {
      return KetQua.loi("Tệp nhập không tồn tại");
    }
    ExcelImporter.ImportResult ketQuaDoc = ExcelImporter.doc(tep, specNhapSanPham());
    if (!ketQuaDoc.hopLe()) {
      String thongBao = ketQuaDoc.loi().stream()
          .limit(3)
          .map(loi -> {
            if (loi.soDongExcel() == 0 && loi.cot().isBlank()) {
              return loi.thongBao();
            }
            String viTri = loi.soDongExcel() == 0 ? "Tiêu đề" : "Dòng " + (loi.soDongExcel() + 1);
            return viTri + " (" + loi.cot() + "): " + loi.thongBao();
          })
          .reduce((a, b) -> a + "; " + b)
          .orElse("Tệp Excel không hợp lệ");
      return KetQua.loi(thongBao);
    }

    if (ketQuaDoc.dong().isEmpty()) {
      return KetQua.loi("Tệp Excel không có dòng dữ liệu nào để nhập");
    }

    // Nạp trước danh mục tham chiếu ngoài giao dịch ghi để không mượn kết nối thứ hai từ bể HikariCP.
    LocalDate homNay = LocalDate.now();
    Set<String> serialDaXem = new LinkedHashSet<>();
    Map<String, NhaCungCap> nccCache = new HashMap<>();
    Map<String, DongSanPham> dongCache = new HashMap<>();
    List<SanPham> danhSachCanLuu = new ArrayList<>(ketQuaDoc.dong().size());
    try {
      for (ExcelImporter.ImportRow dong : ketQuaDoc.dong()) {
        String serial = String.valueOf(dong.giaTri().get("Số serial")).trim();
        if (serial.isEmpty()) {
          return KetQua.loi("Số serial không được để trống");
        }
        if (!serialDaXem.add(serial)) {
          return KetQua.loi("Dòng excel trùng số serial: " + serial);
        }

        String maNcc = String.valueOf(dong.giaTri().get("Mã nhà cung cấp")).trim();
        String maDong = String.valueOf(dong.giaTri().get("Mã dòng sản phẩm")).trim();
        BigDecimal giaNhap = (BigDecimal) dong.giaTri().get("Giá nhập");
        if (giaNhap == null || giaNhap.compareTo(BigDecimal.ZERO) < 0) {
          return KetQua.loi("Giá nhập không hợp lệ: " + serial);
        }
        if (giaNhap.stripTrailingZeros().scale() > 0) {
          return KetQua.loi("Giá nhập phải là số nguyên (VND): " + serial);
        }
        LocalDate ngayNhap = (LocalDate) dong.giaTri().get("Ngày nhập kho ban đầu");
        if (ngayNhap == null || ngayNhap.isAfter(homNay)) {
          return KetQua.loi("Ngày nhập kho ban đầu không được ở tương lai: " + serial);
        }
        Object rawTrangThai = dong.giaTri().get("Trạng thái");
        TrangThaiSanPham trangThai =
            (rawTrangThai == null || rawTrangThai.toString().isBlank())
                ? TrangThaiSanPham.SAN_SANG_BAN
                : TrangThaiSanPham.valueOf(rawTrangThai.toString().trim());

        NhaCungCap nhaCungCap = nccCache.computeIfAbsent(maNcc, k -> nhaCungCapDao.findById(k).orElse(null));
        if (nhaCungCap == null) {
          return KetQua.loi("Mã nhà cung cấp không tồn tại: " + maNcc);
        }
        DongSanPham dongSanPham = dongCache.computeIfAbsent(maDong, k -> dongSanPhamDao.findById(k).orElse(null));
        if (dongSanPham == null) {
          return KetQua.loi("Mã dòng sản phẩm không tồn tại: " + maDong);
        }
        if (!dongSanPham.trangThaiKinhDoanh()) {
          return KetQua.loi("Dòng sản phẩm đang ngừng kinh doanh: " + maDong);
        }
        danhSachCanLuu.add(new SanPham(
            serial,
            nhaCungCap,
            dongSanPham,
            giaNhap,
            ngayNhap,
            trangThai,
            0,
            0));
      }
    } catch (Exception e) {
      log.error("Lỗi khi kiểm tra danh sách sản phẩm từ Excel", e);
      return KetQua.loi(DataAccessException.thongBao(e, "Không thể nhập danh sách sản phẩm"));
    }

    try (Connection ketNoi = dataSource.getConnection()) {
      boolean oldAutoCommit = ketNoi.getAutoCommit();
      ketNoi.setAutoCommit(false);
      try {
        try (PreparedStatement kiemTraSerial = ketNoi.prepareStatement(
            "SELECT 1 FROM \"SanPham\" WHERE \"soSerial\" = ?")) {
          for (SanPham sanPham : danhSachCanLuu) {
            kiemTraSerial.setString(1, sanPham.soSerial());
            try (ResultSet rs = kiemTraSerial.executeQuery()) {
              if (rs.next()) {
                throw new DataAccessException("Số serial đã tồn tại: " + sanPham.soSerial());
              }
            }
            sanPhamDao.insert(ketNoi, sanPham);
          }
        }
        ketNoi.commit();
        return KetQua.thanhCong(new NhapKetQua(danhSachCanLuu.size()),
            "Nhập " + danhSachCanLuu.size() + " sản phẩm thành công");
      } catch (Exception e) {
        quayLuiAnToan(ketNoi, e);
        throw e;
      } finally {
        khoiPhucAutoCommit(ketNoi, oldAutoCommit);
      }
    } catch (Exception e) {
      log.error("Lỗi khi nhập danh sách sản phẩm từ Excel", e);
      return KetQua.loi(DataAccessException.thongBao(e, "Không thể nhập danh sách sản phẩm"));
    }
  }

  private static void quayLuiAnToan(Connection ketNoi, Throwable loiGoc) {
    try {
      ketNoi.rollback();
    } catch (SQLException loiQuayLui) {
      loiGoc.addSuppressed(loiQuayLui);
    }
  }

  private static void khoiPhucAutoCommit(Connection ketNoi, boolean oldAutoCommit) {
    try {
      ketNoi.setAutoCommit(oldAutoCommit);
    } catch (SQLException ignored) {
      // Kết nối sắp đóng; không che ngoại lệ gốc.
    }
  }

  public record NhapKetQua(int soDong) {}

  public record KetQua<T>(boolean thanhCong, String thongBao, T duLieu) {
    public static <T> KetQua<T> thanhCong(T duLieu, String thongBao) {
      return new KetQua<>(true, thongBao, duLieu);
    }

    public static <T> KetQua<T> loi(String thongBao) {
      return new KetQua<>(false, thongBao, null);
    }
  }
}
