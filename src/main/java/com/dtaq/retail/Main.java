package com.dtaq.retail;

import com.dtaq.retail.config.ConnectDB;
import com.dtaq.retail.config.DbMigration;
import com.dtaq.retail.config.HealthConfig;
import com.dtaq.retail.dao.HealthIncidentDao;
import com.dtaq.retail.dao.impl.HealthIncidentDaoImpl;
import com.dtaq.retail.dao.impl.NhanVienDaoImpl;
import com.dtaq.retail.dao.impl.PasswordResetDaoImpl;
import com.dtaq.retail.service.BackupScheduler;
import com.dtaq.retail.service.BackupService;
import com.dtaq.retail.service.DataHealthChecker;
import com.dtaq.retail.service.HealthMonitor;
import com.dtaq.retail.service.HealthStateStore;
import com.dtaq.retail.service.RecoveryCoordinator;
import com.dtaq.retail.service.RestoreService;
import com.dtaq.retail.ui.AppNavigator;
import com.dtaq.retail.util.AppInfo;
import com.dtaq.retail.util.Mailer;
import com.dtaq.retail.util.SmtpMailer;
import com.dtaq.retail.ui.theme.DtaqTheme;
import javax.sql.DataSource;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Application entry point. */
public final class Main {

  private static final Logger log = LoggerFactory.getLogger(Main.class);

  private Main() {
  }

  public static void main(String[] args) {
    DtaqTheme.install();
    log.info("Starting {} version {}", AppInfo.APP_NAME, AppInfo.version());

    DataSource dataSource = ConnectDB.getDataSource();

    try {
      DbMigration.migrate(dataSource);
    } catch (RuntimeException e) {
      if (!thuPhucHoiKhiMatCsdl(e, dataSource)) {
        loiKhoiDong(e);
        return;
      }
    }

    BackupScheduler backupScheduler = null;
    try {
      BackupService backupService = BackupService.macDinh(dataSource);
      RestoreService restoreService = RestoreService.macDinh(dataSource, backupService);
      BackupScheduler khoiTao = new BackupScheduler(backupService, "SYSTEM");
      backupScheduler = khoiTao;

      // Kiểm tra sức khỏe trước khi lịch sao lưu quyết định chạy bù.
      try {
        HealthMonitor healthMonitor = taoGiamSat(backupService, restoreService);
        healthMonitor.kiemTraNgay();
        healthMonitor.start();
        Runtime.getRuntime()
            .addShutdownHook(new Thread(healthMonitor::close, "dtaq-health-shutdown"));
      } catch (RuntimeException e) {
        log.error("Không khởi động được giám sát sức khỏe: {}", e.getMessage());
      }

      khoiTao.start();
      Runtime.getRuntime()
          .addShutdownHook(new Thread(khoiTao::close, "dtaq-backup-shutdown"));
    } catch (RuntimeException e) {
      log.error("Không khởi động được lịch sao lưu: {}", e.getMessage());
    }

    // Nguồn dữ liệu dùng chung luôn chuyển truy vấn tới bể kết nối hiện tại.
    DataSource uiDataSource = ConnectDB.getDataSource();
    final BackupScheduler schedulerChoUi = backupScheduler;

    SwingUtilities.invokeLater(() -> {
      NhanVienDaoImpl nhanVienDao = new NhanVienDaoImpl(uiDataSource);
      PasswordResetDaoImpl passwordResetDao = new PasswordResetDaoImpl(uiDataSource);
      Mailer mailer = new SmtpMailer();
      AppNavigator navigator =
          new AppNavigator(nhanVienDao, passwordResetDao, mailer, uiDataSource, schedulerChoUi);
      navigator.showLogin();
    });
  }

  private static boolean thuPhucHoiKhiMatCsdl(RuntimeException e, DataSource dataSource) {
    if (!HealthConfig.autoRestoreBatTat() || !DataHealthChecker.laLoiMatCsdl(e)) {
      return false;
    }
    try {
      BackupService backup = BackupService.macDinh(dataSource);
      try (HealthMonitor monitor = taoGiamSat(backup, RestoreService.macDinh(dataSource, backup))) {
        monitor.kiemTraNgay();
      }
      DbMigration.migrate(ConnectDB.getDataSource());
      return true;
    } catch (RuntimeException loiPhucHoi) {
      log.warn("Không thể tự động phục hồi cơ sở dữ liệu khi khởi động", loiPhucHoi);
      return false;
    }
  }

  private static HealthMonitor taoGiamSat(BackupService backup, RestoreService restore) {
    HealthStateStore store = new HealthStateStore(HealthConfig.tepTrangThai());
    HealthIncidentDao incidentDao = new HealthIncidentDaoImpl(ConnectDB::getDataSource);
    DataHealthChecker checker = new DataHealthChecker(ConnectDB::getDataSource, store);
    return new HealthMonitor(checker, new RecoveryCoordinator(store, incidentDao, backup, restore));
  }

  private static void loiKhoiDong(RuntimeException e) {
    Throwable cause = e.getCause();
    String causeType = (cause == null) ? "none" : cause.getClass().getName();
    log.error("Database migration failed; application startup aborted (exception={}, cause={})",
        e.getClass().getName(), causeType);
    ConnectDB.close();
    baoLoiKhoiDong();
  }

  /** UC001 7.b: báo cho người dùng thay vì thoát im lặng khi không truy cập được dữ liệu. */
  private static void baoLoiKhoiDong() {
    try {
      SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(null,
          "Không thể đăng nhập lúc này. Vui lòng thử lại sau.\n"
              + "Không thể kết nối dữ liệu cửa hàng. Vui lòng liên hệ người quản lý để kiểm tra.",
          AppInfo.APP_NAME, JOptionPane.ERROR_MESSAGE));
    } catch (Exception e) {
      log.warn("Không hiển thị được thông báo lỗi khởi động (exception={})", e.getClass().getName());
    }
    System.exit(1); // khung chủ ẩn của JOptionPane giữ EDT sống, JVM sẽ không tự thoát
  }
}
