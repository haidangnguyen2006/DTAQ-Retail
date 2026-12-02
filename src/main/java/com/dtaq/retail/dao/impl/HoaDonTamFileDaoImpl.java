package com.dtaq.retail.dao.impl;

import com.dtaq.retail.dao.HoaDonTamDao;
import com.dtaq.retail.exception.DataAccessException;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Triển khai {@link HoaDonTamDao} trên tệp thuộc tính cục bộ, mỗi hóa đơn tạm là một tệp
 * {@code <maTam>.properties} trong thư mục cấu hình.
 */
public final class HoaDonTamFileDaoImpl implements HoaDonTamDao {

  private static final Logger log = LoggerFactory.getLogger(HoaDonTamFileDaoImpl.class);

  private static final String DUOI_TEP = ".properties";
  private static final String TIEN_TO = "HDT";
  private static final String TEP_BO_DEM = ".counter";
  private static final String TEP_KHOA = ".lock";

  private final Path thuMuc;
  private final Clock dongHo;

  /**
   * Khởi tạo DAO với thư mục lưu trữ và đồng hồ chỉ định.
   *
   * @param thuMuc thư mục lưu hóa đơn tạm; không được {@code null}
   * @param dongHo đồng hồ dùng để sinh mã và ghi thời điểm lưu; không được {@code null}
   */
  public HoaDonTamFileDaoImpl(Path thuMuc, Clock dongHo) {
    this.thuMuc = Objects.requireNonNull(thuMuc, "thuMuc");
    this.dongHo = Objects.requireNonNull(dongHo, "dongHo");
  }

  /**
   * Thư mục lưu hóa đơn tạm mặc định.
   *
   * <p>Thứ tự ưu tiên: thuộc tính hệ thống {@code dtaq.draft.dir}, biến môi trường
   * {@code DTAQ_DRAFT_DIR}, sau cùng là {@code hoa-don-tam} trong thư mục làm việc.
   *
   * @return đường dẫn thư mục lưu hóa đơn tạm
   */
  public static Path macDinh() {
    String giaTri = System.getProperty("dtaq.draft.dir");
    if (giaTri == null || giaTri.isBlank()) {
      giaTri = System.getenv("DTAQ_DRAFT_DIR");
    }
    if (giaTri == null || giaTri.isBlank()) {
      return Path.of("hoa-don-tam");
    }
    return Path.of(giaTri.trim());
  }

  @Override
  public HoaDonTam luu(HoaDonTam banTam) {
    Objects.requireNonNull(banTam, "banTam");
    if (banTam.maNV() == null || banTam.maNV().isBlank()) {
      throw new IllegalArgumentException("Mã nhân viên không được để trống");
    }
    if (banTam.dongHang() == null) {
      throw new IllegalArgumentException("Danh sách dòng hàng không được để trống");
    }
    for (DongTam dong : banTam.dongHang()) {
      if (dong == null || dong.maDongSP() == null || dong.maDongSP().isBlank()) {
        throw new IllegalArgumentException("Hóa đơn tạm thiếu mã dòng sản phẩm");
      }
    }
    return giuKhoaThuMuc("Không thể lưu hóa đơn tạm", () -> {
      String maTam = chonMaDeLuu(banTam);
      HoaDonTam daLuu = new HoaDonTam(
          maTam,
          banTam.maNV(),
          banTam.tenNhanVien(),
          banTam.maKH(),
          banTam.tenKhachHang(),
          banTam.sdtKhachHang(),
          LocalDateTime.now(dongHo).withNano(0),
          List.copyOf(banTam.dongHang()));
      capNhatBoDemTuMa(maTam);
      ghi(daLuu);
      return daLuu;
    });
  }

  @FunctionalInterface
  private interface ThaoTacTep<T> {
    T chay() throws IOException;
  }

  private <T> T giuKhoaThuMuc(String thongBao, ThaoTacTep<T> thaoTac) {
    synchronized (HoaDonTamFileDaoImpl.class) {
      try {
        Files.createDirectories(thuMuc);
        try (FileChannel kenhKhoa = FileChannel.open(
            thuMuc.resolve(TEP_KHOA), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock ignored = kenhKhoa.lock()) {
          return thaoTac.chay();
        }
      } catch (IOException e) {
        throw new DataAccessException(thongBao, e);
      }
    }
  }

  private String chonMaDeLuu(HoaDonTam banTam) throws IOException {
    String maYeuCau = banTam.maTam();
    if (maYeuCau == null || maYeuCau.isBlank()) {
      return sinhMa();
    }
    Path tepDich = duongDanTepHopLe(maYeuCau);
    // Phòng vệ lớp hai: nếu tệp mang mã này đang thuộc nhân viên khác thì cấp mã mới, không ghi đè.
    if (Files.isRegularFile(tepDich)) {
      try {
        HoaDonTam hienCo = doc(tepDich);
        if (hienCo.maNV() != null && !banTam.maNV().equals(hienCo.maNV())) {
          return sinhMa();
        }
      } catch (IOException | RuntimeException ignored) {
        return sinhMa();
      }
    }
    return maYeuCau;
  }

  @Override
  public List<HoaDonTam> findByNhanVien(String maNV) {
    if (maNV == null || !Files.isDirectory(thuMuc)) {
      return List.of();
    }
    List<HoaDonTam> ketQua = new ArrayList<>();
    try (Stream<Path> luong = Files.list(thuMuc)) {
      for (Path tep : luong.filter(HoaDonTamFileDaoImpl::laTepHoaDon).toList()) {
        try {
          HoaDonTam hoaDon = doc(tep);
          if (maNV.equals(hoaDon.maNV())) {
            ketQua.add(hoaDon);
          }
        } catch (IOException | RuntimeException e) {
          log.warn("Bỏ qua tệp hóa đơn tạm không đọc được {}: {}",
              tep.getFileName(), e.getMessage());
        }
      }
    } catch (IOException e) {
      throw new DataAccessException("Không thể đọc thư mục hóa đơn tạm", e);
    }
    ketQua.sort(Comparator
        .comparing(HoaDonTam::luuLuc)
        .thenComparing(HoaDonTam::maTam)
        .reversed());
    return List.copyOf(ketQua);
  }

  @Override
  public Optional<HoaDonTam> findById(String maTam) {
    if (maTam == null || maTam.isBlank()) {
      return Optional.empty();
    }
    Path tep = duongDanTepHopLe(maTam);
    if (!Files.exists(tep)) {
      return Optional.empty();
    }
    try {
      return Optional.of(doc(tep));
    } catch (IOException | RuntimeException e) {
      throw new DataAccessException("Không thể đọc hóa đơn tạm " + maTam, e);
    }
  }

  @Override
  public boolean nhanNeuKhongDoi(HoaDonTam banDaDoc) {
    Objects.requireNonNull(banDaDoc, "banDaDoc");
    Path tep = duongDanTepHopLe(banDaDoc.maTam());
    return giuKhoaThuMuc("Không thể mở hóa đơn tạm", () -> {
      if (!Files.isRegularFile(tep) || !banDaDoc.equals(doc(tep))) {
        return false;
      }
      // Bản tạm cũ có thể đã được tạo trước khi có tệp bộ đếm.
      capNhatBoDemTuMa(banDaDoc.maTam());
      return Files.deleteIfExists(tep);
    });
  }

  @Override
  public void xoa(String maTam) {
    if (maTam == null || maTam.isBlank() || !laMaAnToan(maTam) || !Files.isDirectory(thuMuc)) {
      return;
    }
    Path tep = duongDanTepHopLe(maTam);
    giuKhoaThuMuc("Không thể xóa hóa đơn tạm " + maTam, () -> {
      if (Files.exists(tep)) {
        capNhatBoDemTuMa(maTam);
      }
      return Files.deleteIfExists(tep);
    });
  }

  /**
   * Sinh mã hóa đơn tạm theo quy ước {@code HDT-YYYY-NNNNNN}.
   *
   * <p>Số thứ tự luôn tăng đơn điệu dựa trên cả tệp {@code .counter} lẫn các tệp hiện có trong thư
   * mục, nên mã đã xóa (ví dụ khi nhân viên A mở lại bản tạm) không bao giờ được cấp lại cho nhân
   * viên B.
   */
  private String sinhMa() {
    int nam = LocalDateTime.now(dongHo).getYear();
    String tienTo = TIEN_TO + "-" + nam + "-";
    long soLonNhat = docBoDem(nam);
    if (Files.isDirectory(thuMuc)) {
      try (Stream<Path> luong = Files.list(thuMuc)) {
        for (Path tep : luong.filter(HoaDonTamFileDaoImpl::laTepHoaDon).toList()) {
          String ten = tep.getFileName().toString();
          if (!ten.startsWith(tienTo)) {
            continue;
          }
          String phanSo = ten.substring(tienTo.length(), ten.length() - DUOI_TEP.length());
          try {
            soLonNhat = Math.max(soLonNhat, Long.parseLong(phanSo));
          } catch (NumberFormatException ignored) {
            // Tên tệp không theo quy ước số thứ tự; bỏ qua khi tính mã kế tiếp.
          }
        }
      } catch (IOException e) {
        throw new DataAccessException("Không thể đọc thư mục hóa đơn tạm", e);
      }
    }
    long tiepTheo = soLonNhat + 1;
    return String.format("%s-%d-%06d", TIEN_TO, nam, tiepTheo);
  }

  private long docBoDem(int nam) {
    Path tep = thuMuc.resolve(TEP_BO_DEM);
    if (!Files.isRegularFile(tep)) {
      return 0L;
    }
    Properties props = new Properties();
    try (Reader reader = Files.newBufferedReader(tep, StandardCharsets.UTF_8)) {
      props.load(reader);
      String val = props.getProperty(Integer.toString(nam));
      return val == null || val.isBlank() ? 0L : Math.max(0L, Long.parseLong(val.trim()));
    } catch (IOException | IllegalArgumentException e) {
      log.warn("Không đọc được bộ đếm hóa đơn tạm: {}", e.getMessage());
      return 0L;
    }
  }

  private void ghiBoDem(int nam, long giaTri) {
    Path tep = thuMuc.resolve(TEP_BO_DEM);
    Properties props = new Properties();
    if (Files.isRegularFile(tep)) {
      try (Reader reader = Files.newBufferedReader(tep, StandardCharsets.UTF_8)) {
        props.load(reader);
      } catch (IOException | IllegalArgumentException ignored) {
        // Ghi lại bộ đếm mới nếu tệp cũ hỏng.
      }
    }
    String khoa = Integer.toString(nam);
    long hienCo = 0L;
    try {
      String cu = props.getProperty(khoa);
      if (cu != null && !cu.isBlank()) {
        hienCo = Long.parseLong(cu.trim());
      }
    } catch (NumberFormatException ignored) {
      hienCo = 0L;
    }
    if (giaTri <= hienCo && Files.isRegularFile(tep)) {
      return;
    }
    props.setProperty(khoa, Long.toString(Math.max(hienCo, giaTri)));
    Path tepTam = null;
    try {
      tepTam = Files.createTempFile(thuMuc, ".counter", ".tmp");
      try (BufferedWriter writer = Files.newBufferedWriter(tepTam, StandardCharsets.UTF_8)) {
        props.store(writer, null);
      }
      diChuyenAnToan(tepTam, tep);
    } catch (IOException e) {
      throw new DataAccessException("Không thể ghi bộ đếm hóa đơn tạm", e);
    } finally {
      if (tepTam != null) {
        try {
          Files.deleteIfExists(tepTam);
        } catch (IOException ignored) {
          // Bỏ qua lỗi xóa tệp tạm.
        }
      }
    }
  }

  private void capNhatBoDemTuMa(String maTam) {
    if (maTam == null || !maTam.startsWith(TIEN_TO + "-")) {
      return;
    }
    String[] phan = maTam.split("-");
    if (phan.length != 3) {
      return;
    }
    try {
      int nam = Integer.parseInt(phan[1]);
      long so = Long.parseLong(phan[2]);
      if (so > 0) {
        ghiBoDem(nam, so);
      }
    } catch (NumberFormatException ignored) {
      // Bỏ qua mã không theo mẫu số.
    }
  }

  private Path duongDanTepHopLe(String maTam) {
    if (!laMaAnToan(maTam)) {
      throw new IllegalArgumentException("Mã hóa đơn tạm không hợp lệ: " + maTam);
    }
    Path goc = thuMuc.toAbsolutePath().normalize();
    Path tepDich = goc.resolve(maTam + DUOI_TEP).normalize();
    if (!goc.equals(tepDich.getParent())) {
      throw new IllegalArgumentException("Mã hóa đơn tạm không hợp lệ: " + maTam);
    }
    return thuMuc.resolve(maTam + DUOI_TEP);
  }

  private static boolean laMaAnToan(String maTam) {
    return maTam != null
        && !maTam.isBlank()
        && !maTam.contains("/")
        && !maTam.contains("\\")
        && !maTam.contains("..");
  }

  private static void diChuyenAnToan(Path tepTam, Path tepDich) throws IOException {
    try {
      Files.move(tepTam, tepDich,
          StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (AtomicMoveNotSupportedException e) {
      Files.move(tepTam, tepDich, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private void ghi(HoaDonTam hoaDon) {
    Path tepDich = duongDanTepHopLe(hoaDon.maTam());
    Path tepTam = null;
    try {
      Files.createDirectories(thuMuc);
      Properties thuocTinh = new Properties();
      dat(thuocTinh, "maTam", hoaDon.maTam());
      dat(thuocTinh, "maNV", hoaDon.maNV());
      dat(thuocTinh, "tenNhanVien", hoaDon.tenNhanVien());
      dat(thuocTinh, "maKH", hoaDon.maKH());
      dat(thuocTinh, "tenKhachHang", hoaDon.tenKhachHang());
      dat(thuocTinh, "sdtKhachHang", hoaDon.sdtKhachHang());
      dat(thuocTinh, "luuLuc", hoaDon.luuLuc().toString());
      dat(thuocTinh, "soDong", Integer.toString(hoaDon.dongHang().size()));
      int chiSo = 0;
      for (DongTam dong : hoaDon.dongHang()) {
        String goc = "dong." + chiSo + ".";
        dat(thuocTinh, goc + "maDongSP", dong.maDongSP());
        dat(thuocTinh, goc + "tenDongSP", dong.tenDongSP());
        dat(thuocTinh, goc + "soLuong", Integer.toString(dong.soLuong()));
        dat(thuocTinh, goc + "donGiaTruocThue", chuoiSo(dong.donGiaTruocThue()));
        dat(thuocTinh, goc + "thueSuat", chuoiSo(dong.thueSuat()));
        chiSo++;
      }
      tepTam = Files.createTempFile(thuMuc, hoaDon.maTam(), ".tmp");
      try (BufferedWriter writer = Files.newBufferedWriter(tepTam, StandardCharsets.UTF_8)) {
        thuocTinh.store(writer, null);
      }
      diChuyenAnToan(tepTam, tepDich);
    } catch (IOException e) {
      throw new DataAccessException("Không thể lưu hóa đơn tạm " + hoaDon.maTam(), e);
    } finally {
      if (tepTam != null) {
        try {
          Files.deleteIfExists(tepTam);
        } catch (IOException ignored) {
          // Bỏ qua lỗi dọn tệp tạm.
        }
      }
    }
  }

  private static HoaDonTam doc(Path tep) throws IOException {
    Properties thuocTinh = new Properties();
    try (Reader reader = Files.newBufferedReader(tep, StandardCharsets.UTF_8)) {
      thuocTinh.load(reader);
    }
    String soDong = thuocTinh.getProperty("soDong", "0");
    int soLuongDong = Integer.parseInt(soDong.trim());
    List<DongTam> dongHang = new ArrayList<>(soLuongDong);
    for (int chiSo = 0; chiSo < soLuongDong; chiSo++) {
      String goc = "dong." + chiSo + ".";
      String maDongSP = thuocTinh.getProperty(goc + "maDongSP");
      if (maDongSP == null || maDongSP.isBlank()) {
        throw new IllegalStateException("Hóa đơn tạm thiếu mã dòng sản phẩm: " + tep);
      }
      dongHang.add(new DongTam(
          maDongSP,
          thuocTinh.getProperty(goc + "tenDongSP"),
          Integer.parseInt(thuocTinh.getProperty(goc + "soLuong", "0").trim()),
          so(thuocTinh.getProperty(goc + "donGiaTruocThue")),
          so(thuocTinh.getProperty(goc + "thueSuat"))));
    }
    String luuLuc = thuocTinh.getProperty("luuLuc");
    if (luuLuc == null || luuLuc.isBlank()) {
      throw new IllegalStateException("Tệp hóa đơn tạm thiếu thời điểm lưu: " + tep);
    }
    return new HoaDonTam(
        thuocTinh.getProperty("maTam"),
        thuocTinh.getProperty("maNV"),
        thuocTinh.getProperty("tenNhanVien"),
        thuocTinh.getProperty("maKH"),
        thuocTinh.getProperty("tenKhachHang"),
        thuocTinh.getProperty("sdtKhachHang"),
        LocalDateTime.parse(luuLuc.trim()),
        List.copyOf(dongHang));
  }

  private static boolean laTepHoaDon(Path tep) {
    return Files.isRegularFile(tep)
        && tep.getFileName().toString().endsWith(DUOI_TEP);
  }

  private static void dat(Properties thuocTinh, String khoa, String giaTri) {
    if (giaTri != null) {
      thuocTinh.setProperty(khoa, giaTri);
    }
  }

  private static String chuoiSo(BigDecimal giaTri) {
    return giaTri == null ? null : giaTri.toPlainString();
  }

  private static BigDecimal so(String giaTri) {
    return giaTri == null ? null : new BigDecimal(giaTri);
  }
}
