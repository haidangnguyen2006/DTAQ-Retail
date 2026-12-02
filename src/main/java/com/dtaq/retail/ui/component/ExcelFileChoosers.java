package com.dtaq.retail.ui.component;

import com.dtaq.retail.util.AppInfo;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Cấu hình chung cho hộp thoại nhập và xuất Excel. */
public final class ExcelFileChoosers {

  public static final String KEY_MOI_TRUONG = "DTAQ_ENV";

  private static final Path THU_MUC_DU_LIEU = Path.of("docs", "test-data");

  private ExcelFileChoosers() {}

  public static JFileChooser taoHopThoaiNhap(String tieuDe) {
    return taoHopThoaiNhap(tieuDe, laBanPhatHanh(), Path.of(""));
  }

  static JFileChooser taoHopThoaiNhap(String tieuDe, boolean banPhatHanh, Path thuMucLamViec) {
    JFileChooser chooser = taoHopThoaiCoBan(tieuDe);
    if (banPhatHanh) {
      // Bản phát hành giữ thư mục mặc định của hệ điều hành.
    } else {
      timThuMucDuLieuNhap(thuMucLamViec).ifPresent(dir -> chooser.setCurrentDirectory(dir.toFile()));
    }
    return chooser;
  }

  public static JFileChooser taoHopThoaiXuat(String tieuDe, String tenTepMacDinh) {
    return taoHopThoaiXuat(tieuDe, tenTepMacDinh, laBanPhatHanh());
  }

  static JFileChooser taoHopThoaiXuat(String tieuDe, String tenTepMacDinh, boolean banPhatHanh) {
    JFileChooser chooser = taoHopThoaiCoBan(tieuDe);
    if (banPhatHanh) {
      // Bản phát hành giữ thư mục mặc định của hệ điều hành.
    } else {
      // Dev/test cũng dùng thư mục mặc định để tránh ghi đè dữ liệu nhập mẫu.
    }
    if (tenTepMacDinh != null && !tenTepMacDinh.isBlank()) {
      chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), tenTepMacDinh));
    }
    return chooser;
  }

  private static JFileChooser taoHopThoaiCoBan(String tieuDe) {
    JFileChooser chooser = new JFileChooser();
    if (tieuDe != null && !tieuDe.isBlank()) {
      chooser.setDialogTitle(tieuDe);
    }
    chooser.setFileFilter(new FileNameExtensionFilter("Excel Workbook (*.xlsx)", "xlsx"));
    chooser.setAcceptAllFileFilterUsed(false);
    return chooser;
  }

  private static boolean laBanPhatHanh() {
    return laBanPhatHanh(
        System.getProperty(KEY_MOI_TRUONG, System.getenv(KEY_MOI_TRUONG)),
        AppInfo.version(),
        System.getProperty("jpackage.app-path") != null,
        Path.of(""));
  }

  static boolean laBanPhatHanh(
      String moiTruong, String phienBan, boolean laJpackage, Path thuMucLamViec) {
    if (moiTruong != null) {
      switch (moiTruong.strip().toLowerCase(Locale.ROOT)) {
        case "release", "prod", "production":
          return true;
        case "dev", "test":
          return false;
        default:
          break;
      }
    }

    if (laJpackage || (phienBan != null && !phienBan.isBlank()
        && !phienBan.equalsIgnoreCase("dev") && !phienBan.toUpperCase(Locale.ROOT).endsWith("-SNAPSHOT"))) {
      return true;
    }

    Path thuMuc = thuMucLamViec.toAbsolutePath().normalize();
    return !Files.isRegularFile(thuMuc.resolve("pom.xml"))
        && !Files.isRegularFile(thuMuc.resolve("..").resolve("pom.xml").normalize());
  }

  static Optional<Path> timThuMucDuLieuNhap(Path thuMucLamViec) {
    Path thuMuc = thuMucLamViec.toAbsolutePath().normalize();
    Path cungCap = thuMuc.resolve(THU_MUC_DU_LIEU);
    if (Files.isDirectory(cungCap)) {
      return Optional.of(cungCap);
    }
    Path capCha = thuMuc.resolve("..").resolve(THU_MUC_DU_LIEU).normalize();
    return Files.isDirectory(capCha) ? Optional.of(capCha) : Optional.empty();
  }
}
