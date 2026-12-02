package com.dtaq.retail.ui.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExcelFileChoosersTest {

  @TempDir Path thuMuc;

  @Test
  void moDungThuMucDuLieuKhiChayTuGocDuAn() throws Exception {
    Path mongDoi = Path.of("docs", "test-data").toRealPath();
    SwingUtilities.invokeAndWait(() -> {
      var chooser = ExcelFileChoosers.taoHopThoaiNhap("Chọn tệp kiểm thử", false, Path.of(""));
      assertEquals("Chọn tệp kiểm thử", chooser.getDialogTitle());
      assertEquals(mongDoi.toFile(), chooser.getCurrentDirectory());
      assertTrue(chooser.getFileFilter().accept(mongDoi.resolve("mau.xlsx").toFile()));
      assertFalse(chooser.getFileFilter().accept(mongDoi.resolve("mau.csv").toFile()));
      assertFalse(chooser.isAcceptAllFileFilterUsed());
    });
  }

  @Test
  void coMoiTruongUuTienHonJpackagePhienBanVaThuMuc() throws Exception {
    Path dev = Files.createDirectory(thuMuc.resolve("dev"));
    Files.createFile(dev.resolve("pom.xml"));
    for (String moiTruong : new String[] {"release", " PROD ", "Production"}) {
      assertTrue(ExcelFileChoosers.laBanPhatHanh(moiTruong, "1.0.0-SNAPSHOT", false, dev));
    }
    for (String moiTruong : new String[] {"dev", "TEST"}) {
      assertFalse(ExcelFileChoosers.laBanPhatHanh(moiTruong, "1.0.0", true, thuMuc));
    }
  }

  @Test
  void nhanDienPhatHanhTuJpackageHoacPhienBanChinhThuc() throws Exception {
    Path dev = Files.createDirectory(thuMuc.resolve("dev"));
    Files.createFile(dev.resolve("pom.xml"));
    assertTrue(ExcelFileChoosers.laBanPhatHanh(null, "1.0.0-SNAPSHOT", true, dev));
    assertTrue(ExcelFileChoosers.laBanPhatHanh(null, "1.0.0", false, dev));
    assertFalse(ExcelFileChoosers.laBanPhatHanh(null, "dev", false, dev));
    assertFalse(ExcelFileChoosers.laBanPhatHanh("khong-hop-le", "1.0.0-snapshot", false, dev));
  }

  @Test
  void duAnCoTheChayTuThuMucConCuaPom() throws Exception {
    Path con = Files.createDirectory(thuMuc.resolve("target"));
    assertTrue(ExcelFileChoosers.laBanPhatHanh(null, "1.0.0-SNAPSHOT", false, con));
    Files.createDirectory(thuMuc.resolve("pom.xml"));
    assertTrue(ExcelFileChoosers.laBanPhatHanh(null, "dev", false, con));
    Files.delete(thuMuc.resolve("pom.xml"));
    Files.createFile(thuMuc.resolve("pom.xml"));
    assertFalse(ExcelFileChoosers.laBanPhatHanh(null, "1.0.0-SNAPSHOT", false, con));
  }

  @Test
  void nhapBanPhatHanhGiuThuMucMacDinhDuCoDuLieuMau() throws Exception {
    var duLieu = Files.createDirectories(thuMuc.resolve("docs/test-data")).toFile();
    SwingUtilities.invokeAndWait(() -> {
      var macDinh = new JFileChooser().getCurrentDirectory();
      assertEquals(macDinh, ExcelFileChoosers.taoHopThoaiNhap("Nhập Excel", true, thuMuc)
          .getCurrentDirectory());
      assertEquals(duLieu, ExcelFileChoosers.taoHopThoaiNhap("Nhập Excel", false, thuMuc)
          .getCurrentDirectory());
    });
  }

  @Test
  void xuatCaHaiMoiTruongDatTenTepTrongThuMucMacDinh() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      var macDinh = new JFileChooser().getCurrentDirectory();
      for (boolean release : new boolean[] {false, true}) {
        var chooser = ExcelFileChoosers.taoHopThoaiXuat("Xuất Excel", "bao-cao.xlsx", release);
        assertEquals("Xuất Excel", chooser.getDialogTitle());
        assertEquals(macDinh, chooser.getCurrentDirectory());
        assertEquals(macDinh, chooser.getSelectedFile().getParentFile());
        assertEquals("bao-cao.xlsx", chooser.getSelectedFile().getName());
        assertFalse(chooser.isAcceptAllFileFilterUsed());

        var khongDatTen = ExcelFileChoosers.taoHopThoaiXuat(null, null, release);
        assertEquals(macDinh, khongDatTen.getCurrentDirectory());
        assertNull(khongDatTen.getSelectedFile());
      }
    });
  }

  @Test
  void uuTienThuMucDuLieuTrongThuMucLamViec() throws Exception {
    var con = Files.createDirectory(thuMuc.resolve("target"));
    Files.createDirectories(thuMuc.resolve("docs/test-data"));
    var cungCap = Files.createDirectories(con.resolve("docs/test-data"));
    assertEquals(Optional.of(cungCap), ExcelFileChoosers.timThuMucDuLieuNhap(con));
  }

  @Test
  void timThuMucDuLieuOCapCha() throws Exception {
    var con = Files.createDirectory(thuMuc.resolve("target"));
    var capCha = Files.createDirectories(thuMuc.resolve("docs/test-data"));
    assertEquals(Optional.of(capCha), ExcelFileChoosers.timThuMucDuLieuNhap(con));
  }

  @Test
  void boQuaTepCungTenVaThuMucKhongTonTai() throws Exception {
    var con = Files.createDirectory(thuMuc.resolve("target"));
    var docs = Files.createDirectory(con.resolve("docs"));
    Files.createFile(docs.resolve("test-data"));
    assertTrue(ExcelFileChoosers.timThuMucDuLieuNhap(con).isEmpty());
  }
}
