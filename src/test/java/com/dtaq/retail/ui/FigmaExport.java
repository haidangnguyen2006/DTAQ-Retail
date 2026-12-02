package com.dtaq.retail.ui;

import com.dtaq.retail.config.ConnectDB;
import com.dtaq.retail.controller.AuthController;
import com.dtaq.retail.controller.BanHangController;
import com.dtaq.retail.controller.KhachHangController;
import com.dtaq.retail.controller.PasswordResetController;
import com.dtaq.retail.dao.HoaDonTamDao;
import com.dtaq.retail.dao.KhachHangDao;
import com.dtaq.retail.dao.impl.NhanVienDaoImpl;
import com.dtaq.retail.dao.impl.PasswordResetDaoImpl;
import com.dtaq.retail.dao.impl.SanPhamImpl;
import com.dtaq.retail.entity.KhachHang;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.ui.shell.AppShellFrame;
import com.dtaq.retail.ui.shell.ChangePasswordDialog;
import com.dtaq.retail.ui.page.customer.KhachHangPicker;
import com.dtaq.retail.ui.page.home.SalesHomePage;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.page.invoice.InvoiceReceiptDialog;
import com.dtaq.retail.ui.page.invoice.InvoiceTotals;
import com.dtaq.retail.ui.page.invoice.RetailInvoicePage;
import com.dtaq.retail.ui.theme.DtaqTheme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JRootPane;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;
import javax.sql.DataSource;

/**
 * Xuất ảnh mọi màn hình (2x) và vùng bấm (menu, nút mở/đóng hộp thoại) ra {@code screens.json} để plugin
 * Figma trong {@code tools/figma-plugin} dựng frame và luồng prototype. Chỉ đọc dữ liệu, không lưu gì.
 *
 * <p>Chạy: {@code java -cp target/test-classes:target/dtaq-retail-1.0.0-SNAPSHOT.jar
 * com.dtaq.retail.ui.FigmaExport tools/figma-plugin/screens [rộng cao]} (cần CSDL và màn hình).
 */
public final class FigmaExport {

  private static final float SCALE = Float.parseFloat(System.getProperty("dtaq.figma.scale", "2"));
  /** Thời gian chờ trang tải dữ liệu nền trước khi chụp. */
  private static final long LOAD_WAIT_MS = 2200;
  private static final String SALE = "BH-RETAIL_INVOICE";
  private static final String SALES_FLOW = "UC003 – Bán hàng";
  private static final String PAY = "Thanh toán bằng tiền mặt";
  private static final String CASH = "Tiền khách đưa (VNĐ)";
  private static final KhachHang DEMO_CUSTOMER = new KhachHang(
      "KH-2026-000001", "Nguyễn Văn An", "0902100001", "Địa chỉ minh họa, TP.HCM");

  private record Hotspot(Rectangle box, String target, String label) {
  }

  private record Screen(String id, String title, String group, int width, int height, List<Hotspot> hotspots) {
  }

  private FigmaExport() {
  }

  public static void main(String[] args) {
    try {
      export(args);
    } catch (Exception e) {
      e.printStackTrace();
      System.exit(1);
    }
    System.exit(0);
  }

  private static void export(String[] args) throws Exception {
    Path dir = Path.of(args.length > 0 ? args[0] : "tools/figma-plugin/screens");
    int width = args.length > 2 ? Integer.parseInt(args[1]) : 1440;
    int height = args.length > 2 ? Integer.parseInt(args[2]) : 900;
    Files.createDirectories(dir);
    SwingUtilities.invokeAndWait(DtaqTheme::install);
    var ds = ConnectDB.getDataSource();
    var staff = new NhanVienDaoImpl(ds);
    var reset = new PasswordResetDaoImpl(ds);
    AppNavigator nav = new AppNavigator(staff, reset, (to, code) -> { }, ds);
    boolean salesOnly = Boolean.getBoolean("dtaq.figma.salesOnly");
    List<Screen> screens = new ArrayList<>();

    // --- Xác thực
    Window[] auth = new Window[1];
    SwingUtilities.invokeAndWait(() -> auth[0] = open(new LoginFrame(new AuthController(staff), nav), width, height));
    settle();
    screens.add(capture(auth[0], null, dir, "login", "Đăng nhập", "Xác thực", List.of()));
    click(auth[0], "Đăng nhập");
    awaitUi(auth[0], c -> button("Đăng nhập").test(c) && c.isEnabled());
    screens.add(capture(auth[0], null, dir, "login-required", "Đăng nhập – Thiếu thông tin",
        "Xác thực", List.of()));
    SwingUtilities.invokeAndWait(() -> {
      auth[0].dispose();
      auth[0] = open(new ForgotPasswordFrame(new PasswordResetController(
          staff, reset, (to, c) -> { }, Clock.systemDefaultZone()), nav), width, height);
    });
    settle();
    screens.add(capture(auth[0], null, dir, "forgot", "Quên mật khẩu", "Xác thực", List.of()));
    click(auth[0], "Gửi mã xác nhận");
    screens.add(capture(auth[0], null, dir, "forgot-required", "Quên mật khẩu – Thiếu tên đăng nhập",
        "Xác thực", List.of()));
    Window forgot = auth[0];
    SwingUtilities.invokeAndWait(() -> {
      try {
        var showStep = ForgotPasswordFrame.class.getDeclaredMethod("showStep", int.class);
        showStep.setAccessible(true);
        showStep.invoke(forgot, 2);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("Không thể dựng bước nhập mã xác nhận", e);
      }
    });
    screens.add(capture(forgot, null, dir, "forgot-step-2", "Quên mật khẩu – Nhập mã và mật khẩu mới",
        "Xác thực", List.of()));
    SwingUtilities.invokeAndWait(auth[0]::dispose);

    // --- Từng vai trò
    List<LoaiQuyen> roles = salesOnly ? List.of(LoaiQuyen.NHAN_VIEN_BAN_HANG)
        : List.of(LoaiQuyen.NHAN_VIEN_QUAN_LY, LoaiQuyen.NHAN_VIEN_BAN_HANG);
    for (LoaiQuyen role : roles) {
      boolean manager = role == LoaiQuyen.NHAN_VIEN_QUAN_LY;
      String prefix = manager ? "QL-" : "BH-";
      String group = manager ? "Quản lý" : "Nhân viên bán hàng";
      NhanVien nv = salesOnly
          ? new NhanVien("NVBANHANG-2026-000001", "Nhân viên bán hàng", null, null,
              LocalDate.of(2026, 1, 1), "NVBH2026001", null, role, true)
          : staff.findByTenDangNhap(manager ? "NVQL2026001" : "NVBH2026001")
          .orElseGet(() -> staff.findAll().stream().filter(n -> n.loaiQuyen() == role).findFirst().orElseThrow());

      AppShellFrame[] frame = new AppShellFrame[1];
      List<Page> pages = new ArrayList<>();
      SwingUtilities.invokeAndWait(() -> {
        CurrentSession.set(nv);
        frame[0] = new AppShellFrame(nv, () -> { });
        if (salesOnly) {
          var home = new SalesHomePage(nv);
          home.render(new SalesHomePage.SalesHomeData(1, 1_100_000L, 100_000L, 1,
              List.of(new SalesHomePage.RecentInvoiceRow("HD-2026-000002",
                  DEMO_CUSTOMER.hoTen(), 1_100_000L, "Đã thanh toán"))));
          pages.add(home);
          pages.add(demoInvoice(nv, ds));
        } else if (manager) {
          pages.addAll(AppNavigator.managerPages(nv, ds, frame[0]::showPage));
        } else {
          for (Page page : AppNavigator.salesPages(nv, ds, frame[0]::showPage)) {
            pages.add(page instanceof RetailInvoicePage ? demoInvoice(nv, ds) : page);
          }
        }
        pages.forEach(frame[0]::registerPage);
        frame[0].setExtendedState(JFrame.NORMAL);
        open(frame[0], width, height);
      });
      for (Page page : pages) {
        String id = prefix + page.id().name();
        SwingUtilities.invokeAndWait(() -> frame[0].showPage(page.id()));
        Thread.sleep(LOAD_WAIT_MS);
        settle();
        if (page instanceof RetailInvoicePage invoice) {
          captureSale(frame[0], invoice, nv, dir, screens);
          continue;
        }
        boolean start = id.equals("BH-SALES_HOME");
        screens.add(capture(frame[0], null, dir, id, page.title(), start ? SALES_FLOW : group,
            start ? hotspot(frame[0], button("Lập hóa đơn"), SALE, "Lập hóa đơn") : List.of()));
        System.out.println("đã chụp " + id);
        if (start || id.equals("QL-MANAGER_HOME")) {
          captureShellStates(frame[0], staff, nv, prefix, group, dir, screens);
        }
        String dialogText = switch (page.id()) {
          case CUSTOMERS -> "Thêm khách hàng";
          case EMPLOYEES -> "Thêm nhân viên";
          case CATEGORIES -> "Thêm danh mục";
          case DEFECTIVE_PRODUCTS -> "Ghi nhận máy lỗi";
          case PROMOTIONS -> "Thêm khuyến mãi";
          case REVENUE_STATS -> "Chọn kỳ báo cáo";
          default -> null;
        };
        if (dialogText != null) {
          JDialog dialog = openDialog(frame[0], button(dialogText), false);
          if (dialog != null) {
            screens.add(capture(frame[0], dialog, dir, id + "-dialog", dialogText, "Hộp thoại", List.of()));
            SwingUtilities.invokeAndWait(dialog::dispose);
          }
        }
      }
      SwingUtilities.invokeAndWait(() -> {
        pages.forEach(Page::onHide);
        frame[0].dispose();
        CurrentSession.clear();
      });
    }

    Files.writeString(dir.resolve("screens.json"), json(screens, width, height), StandardCharsets.UTF_8);
    System.out.println("Xong: " + screens.size() + " màn hình → " + dir.toAbsolutePath());
    ConnectDB.close();
  }

  private static void captureShellStates(AppShellFrame frame, NhanVienDaoImpl staff, NhanVien nv,
      String prefix, String group, Path dir, List<Screen> screens) throws Exception {
    Runnable toggle = () -> {
      AbstractButton button = find(frame, c -> c instanceof AbstractButton
          && "Thu gọn / mở rộng menu".equals(c.getAccessibleContext().getAccessibleName()));
      if (button == null) throw new IllegalStateException("Không tìm thấy nút thu gọn menu");
      button.doClick(0);
    };
    SwingUtilities.invokeAndWait(toggle);
    screens.add(capture(frame, null, dir, prefix + "SIDEBAR-COLLAPSED", "Thu gọn menu", group, List.of()));
    SwingUtilities.invokeAndWait(toggle);
    SwingUtilities.invokeLater(() -> new ChangePasswordDialog(frame, staff, nv).setVisible(true));
    JDialog dialog = awaitDialog(frame, null);
    try {
      screens.add(capture(frame, dialog, dir, prefix + "CHANGE-PASSWORD", "Đổi mật khẩu", "Hộp thoại", List.of()));
      click(dialog, "Đổi mật khẩu");
      screens.add(capture(frame, dialog, dir, prefix + "CHANGE-PASSWORD-REQUIRED",
          "Đổi mật khẩu – Thiếu mật khẩu hiện tại", "Hộp thoại", List.of()));
    } finally {
      SwingUtilities.invokeAndWait(dialog::dispose);
    }
  }

  /** Fixtures hiển thị biệt lập. Mọi yêu cầu ghi đều bị từ chối, kể cả nếu bấm nhầm khi chụp. */
  private static RetailInvoicePage demoInvoice(NhanVien staff, DataSource unusedDataSource) {
    KhachHangDao customers = new KhachHangDao() {
      @Override public Optional<KhachHang> findBySdt(String sdt) {
        return DEMO_CUSTOMER.soDienThoai().equals(sdt) ? Optional.of(DEMO_CUSTOMER) : Optional.empty();
      }
      @Override public List<KhachHang> findAll() { return List.of(DEMO_CUSTOMER); }
      @Override public void insert(KhachHang customer) { throw new UnsupportedOperationException(); }
      @Override public void insert(java.sql.Connection connection, KhachHang customer) {
        throw new UnsupportedOperationException();
      }
      @Override public void update(KhachHang customer) { throw new UnsupportedOperationException(); }
    };
    HoaDonTamDao drafts = new HoaDonTamDao() {
      private final HoaDonTam sample = new HoaDonTam("HDT-DEMO-01", staff.maNV(), staff.hoTen(),
          DEMO_CUSTOMER.maKH(), DEMO_CUSTOMER.hoTen(), DEMO_CUSTOMER.soDienThoai(),
          LocalDateTime.of(2026, 12, 1, 9, 30), List.of());
      @Override public HoaDonTam luu(HoaDonTam draft) { throw new UnsupportedOperationException(); }
      @Override public List<HoaDonTam> findByNhanVien(String id) { return List.of(sample); }
      @Override public Optional<HoaDonTam> findById(String id) { return Optional.empty(); }
      @Override public void xoa(String id) { throw new UnsupportedOperationException(); }
    };
    return new RetailInvoicePage(staff, new BanHangController(new SanPhamImpl(unusedDataSource), drafts),
        new KhachHangPicker(new KhachHangController(customers, unusedDataSource)));
  }

  private static void captureSale(AppShellFrame frame, RetailInvoicePage invoice, NhanVien staff,
      Path dir, List<Screen> screens) throws Exception {
    String phone = DEMO_CUSTOMER.soDienThoai();
    String pick = SALE + "-pick";
    String lookup = SALE + "-pick-search";
    String found = SALE + "-pick-found";
    String customer = SALE + "-customer";
    String results = SALE + "-results";
    String cart = SALE + "-cart";
    String cash = SALE + "-cash";
    String processing = SALE + "-processing";
    String receipt = SALE + "-receipt";
    String phoneLabel = "Số điện thoại";
    String searchLabel = "Tìm sản phẩm";
    String choose = "Chọn khách hàng";
    screens.add(capture(frame, null, dir, SALE, "01. Hóa đơn mới", SALES_FLOW,
        hotspot(frame, button("Tìm khách hàng"), pick, "Tìm khách hàng")));

    JDialog picker = openDialog(frame, button("Tìm khách hàng"), true);
    try {
      screens.add(capture(frame, picker, dir, pick, "02. Tìm khách hàng", SALES_FLOW,
          hotspot(picker, field(phoneLabel), lookup, "Nhập số điện thoại mẫu")));
      setField(picker, phoneLabel, phone);
      screens.add(capture(frame, picker, dir, lookup, "03. Nhập số điện thoại", SALES_FLOW,
          hotspot(picker, button("Tìm"), found, "Tìm")));
      click(picker, "Tìm");
      awaitUi(picker, c -> button(choose).test(c) && c.isEnabled());
      screens.add(capture(frame, picker, dir, found, "04. Hồ sơ khách hàng", SALES_FLOW,
          hotspot(picker, button(choose), customer, choose)));
      click(picker, choose);
    } finally {
      SwingUtilities.invokeAndWait(picker::dispose);
    }
    settle();
    screens.add(capture(frame, null, dir, customer, "05. Đã chọn khách hàng", SALES_FLOW,
        hotspot(frame, field(searchLabel), results, "Tìm sản phẩm mẫu")));

    var product = new RetailInvoicePage.ProductResult("DSP-DEMO-01", "Nồi chiên không dầu 5 lít",
        8, "10%", 1_000_000L);
    SwingUtilities.invokeAndWait(() -> {
      invoice.setOnProductSearch(query -> invoice.renderSearchResults(query.equals("DEMO_KHONG_CO")
          ? List.of() : List.of(product)));
    });
    setField(frame, searchLabel, "DEMO_KHONG_CO");
    awaitUi(frame, c -> c instanceof javax.swing.JLabel label
        && "Không tìm thấy sản phẩm phù hợp".equals(label.getText()));
    screens.add(capture(frame, null, dir, SALE + "-product-empty", "Không có sản phẩm phù hợp",
        "Trạng thái bán hàng", List.of()));
    setField(frame, searchLabel, "Nồi chiên");
    awaitUi(frame, button("Thêm"));
    screens.add(capture(frame, null, dir, results, "06. Kết quả tìm sản phẩm", SALES_FLOW,
        hotspot(frame, button("Thêm"), cart, "Thêm sản phẩm")));

    var item = new RetailInvoicePage.CartItem(product.maDongSP(), product.tenDongSP(),
        1, 1_000_000L, "10%", 1_100_000L, 8);
    SwingUtilities.invokeAndWait(() -> {
      invoice.setOnAddToCart(ignored -> invoice.setCart(List.of(item),
          new InvoiceTotals(1_000_000L, 100_000L, 1_100_000L)));
    });
    click(frame, "Thêm");
    screens.add(capture(frame, null, dir, cart, "07. Giỏ hàng và tổng tiền", SALES_FLOW,
        hotspot(frame, field(CASH), cash, "Nhập tiền mặt mẫu")));
    setField(frame, CASH, "1000000");
    screens.add(capture(frame, null, dir, SALE + "-cash-short", "Tiền khách đưa chưa đủ",
        "Trạng thái bán hàng", List.of()));
    captureSaleDialog(frame, dir, screens, "Hủy hóa đơn", "cancel", "Xác nhận hủy hóa đơn");
    captureSaleDialog(frame, dir, screens, "Mở hóa đơn tạm", "drafts", "Danh sách hóa đơn tạm");
    setField(frame, CASH, "1200000");
    screens.add(capture(frame, null, dir, cash, "08. Đủ tiền mặt", SALES_FLOW,
        hotspot(frame, button(PAY), processing, PAY)));
    SwingUtilities.invokeAndWait(invoice::showProcessing);
    screens.add(capture(frame, null, dir, processing, "09. Đang xử lý thanh toán", SALES_FLOW, List.of()));

    var data = new InvoiceReceiptDialog.ReceiptData("DTAQ Retail", null, null, "HD-2026-000001",
        LocalDateTime.of(2026, 12, 1, 10, 0), DEMO_CUSTOMER.hoTen(), DEMO_CUSTOMER.maKH(), phone,
        DEMO_CUSTOMER.diaChi(),
        staff.hoTen(), List.of(new InvoiceReceiptDialog.ReceiptItem(1, "SN-DEMO-0001",
            product.tenDongSP(), "Cái", 1, 1_000_000L, "10%", 1_100_000L)),
        1_000_000L, 100_000L, 1_100_000L, 1_200_000L, 100_000L, 0);
    SwingUtilities.invokeLater(() -> invoice.showPaid(data));
    JDialog paid = awaitDialog(frame, null);
    screens.add(capture(frame, paid, dir, receipt, "10. Hóa đơn đã thanh toán", SALES_FLOW,
        hotspot(paid, button("Đóng hóa đơn"), SALE, "Đóng hóa đơn")));
    click(paid, "Đóng hóa đơn");
    captureCustomerNotFound(frame, dir, screens);
    SwingUtilities.invokeAndWait(() -> {
      invoice.setCustomer(new RetailInvoicePage.CustomerInfo(DEMO_CUSTOMER.maKH(), DEMO_CUSTOMER.hoTen(),
          phone, DEMO_CUSTOMER.diaChi()));
      invoice.setCart(List.of(item), new InvoiceTotals(1_000_000L, 100_000L, 1_100_000L));
    });
    setField(frame, CASH, "1200000");
    SwingUtilities.invokeAndWait(() -> invoice.showPaymentError("Không thể ghi hóa đơn vào cơ sở dữ liệu"));
    Thread.sleep(250); // Chờ hiệu ứng Toast xuất hiện đầy đủ trong ảnh.
    screens.add(capture(frame, null, dir, SALE + "-payment-error", "Thanh toán thất bại",
        "Trạng thái bán hàng", List.of()));
  }

  private static void captureCustomerNotFound(AppShellFrame frame, Path dir, List<Screen> screens)
      throws Exception {
    JDialog picker = openDialog(frame, button("Tìm khách hàng"), true);
    try {
      setField(picker, "Số điện thoại", "0000000000");
      click(picker, "Tìm");
      awaitUi(picker, c -> c instanceof javax.swing.JLabel label
          && "Không tìm thấy khách hàng".equals(label.getText()));
      screens.add(capture(frame, picker, dir, SALE + "-pick-empty", "Không tìm thấy khách hàng",
          "Trạng thái bán hàng", List.of()));
      SwingUtilities.invokeLater(() -> clickOnEdt(picker, "Tạo nhanh"));
      JDialog quick = awaitDialog(frame, picker);
      try {
        screens.add(capture(frame, quick, dir, SALE + "-customer-create", "Tạo nhanh khách hàng",
            "Trạng thái bán hàng", List.of()));
      } finally {
        SwingUtilities.invokeAndWait(quick::dispose);
      }
    } finally {
      SwingUtilities.invokeAndWait(picker::dispose);
    }
  }

  private static void captureSaleDialog(AppShellFrame frame, Path dir, List<Screen> screens,
      String button, String suffix, String title) throws Exception {
    JDialog dialog = openDialog(frame, button(button), true);
    try {
      screens.add(capture(frame, dialog, dir, SALE + "-" + suffix, title, "Trạng thái bán hàng", List.of()));
    } finally {
      SwingUtilities.invokeAndWait(dialog::dispose);
    }
  }

  private static Predicate<JComponent> button(String label) {
    return c -> text(c, label);
  }

  private static Predicate<JComponent> field(String label) {
    return c -> c instanceof JTextField && label.equals(c.getAccessibleContext().getAccessibleName());
  }

  private static void setField(Window window, String label, String value) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      JTextField input = find(window, field(label));
      if (input == null) throw new IllegalStateException("Không tìm thấy ô " + label);
      input.setText(value);
    });
  }

  private static void click(Window window, String label) throws Exception {
    SwingUtilities.invokeAndWait(() -> clickOnEdt(window, label));
  }

  private static void clickOnEdt(Window window, String label) {
    AbstractButton control = find(window, button(label));
    if (control == null || !control.isEnabled()) throw new IllegalStateException("Không bấm được " + label);
    control.doClick(0);
  }

  private static List<Hotspot> hotspot(Window window, Predicate<JComponent> control, String target, String label)
      throws Exception {
    List<Hotspot> spots = new ArrayList<>();
    spot(spots, window, control, target, label);
    if (spots.isEmpty()) throw new IllegalStateException("Không thấy vùng bấm " + label + " → " + target);
    return spots;
  }

  private static JDialog openDialog(Window owner, Predicate<JComponent> control, boolean required) throws Exception {
    AbstractButton[] button = new AbstractButton[1];
    SwingUtilities.invokeAndWait(() -> button[0] = find(owner, c -> control.test(c) && c.isEnabled()));
    if (button[0] == null) {
      if (!required) return null;
      throw new IllegalStateException("Không tìm thấy nút mở hộp thoại");
    }
    SwingUtilities.invokeLater(() -> button[0].doClick(0));
    return awaitDialog(owner, null);
  }

  private static JDialog awaitDialog(Window owner, Window exclude) throws Exception {
    JDialog[] dialog = new JDialog[1];
    for (int attempt = 0; attempt < 80 && dialog[0] == null; attempt++) {
      Thread.sleep(50);
      SwingUtilities.invokeAndWait(() -> {
        for (Window window : Window.getWindows()) {
          if (window instanceof JDialog candidate && window != exclude && window.isShowing()
              && (window.getOwner() == owner || (exclude != null && window.getOwner() == exclude))) {
            dialog[0] = candidate;
          }
        }
      });
    }
    if (dialog[0] == null) throw new IllegalStateException("Hộp thoại không mở");
    return dialog[0];
  }

  private static void awaitUi(Window window, Predicate<JComponent> control) throws Exception {
    boolean[] ready = new boolean[1];
    for (int attempt = 0; attempt < 100 && !ready[0]; attempt++) {
      Thread.sleep(50);
      SwingUtilities.invokeAndWait(() -> ready[0] = find(window, control) != null);
    }
    if (!ready[0]) throw new IllegalStateException("Không thấy trạng thái mong đợi trên " + window.getClass());
  }

  private static <W extends Window> W open(W window, int width, int height) {
    window.setSize(width, height);
    window.setLocation(0, 0);
    window.setVisible(true);
    return window;
  }

  private static boolean text(Component c, String text) {
    return c instanceof AbstractButton b && text.equals(b.getText()) && b.isShowing();
  }

  private static void spot(List<Hotspot> out, Window window, Predicate<JComponent> match, String target, String label)
      throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      JComponent c = find(window, match);
      if (c != null) {
        add(out, window, c, target, label);
      }
    });
  }

  /** Vùng bấm theo toạ độ logic của root pane, chỉ phần đang nhìn thấy. */
  private static void add(List<Hotspot> out, Window window, JComponent c, String target, String label) {
    Rectangle visible = c.getVisibleRect();
    if (visible.isEmpty()) {
      return;
    }
    JRootPane root = ((RootPaneContainer) window).getRootPane();
    out.add(new Hotspot(SwingUtilities.convertRectangle(c, visible, root), target, label));
  }

  @SuppressWarnings("unchecked")
  private static <T extends JComponent> T find(Window window, Predicate<JComponent> match) {
    List<JComponent> found = new ArrayList<>();
    collect(((RootPaneContainer) window).getRootPane(), match, found::add);
    return found.isEmpty() ? null : (T) found.get(0);
  }

  private static void collect(Container root, Predicate<JComponent> match, java.util.function.Consumer<JComponent> sink) {
    for (Component child : root.getComponents()) {
      if (child instanceof JComponent c && c.isShowing() && match.test(c)) {
        sink.accept(c);
      }
      if (child instanceof Container nested) {
        collect(nested, match, sink);
      }
    }
  }

  /** Chụp root pane (không viền cửa sổ) ở tỉ lệ {@link #SCALE}; có hộp thoại thì vẽ chồng lên khung chính. */
  private static Screen capture(Window base, JDialog dialog, Path dir, String id, String title, String group,
      List<Hotspot> spots) throws Exception {
    Screen[] result = new Screen[1];
    SwingUtilities.invokeAndWait(() -> {
      JRootPane root = ((RootPaneContainer) base).getRootPane();
      base.validate();
      BufferedImage image = new BufferedImage(Math.round(root.getWidth() * SCALE),
          Math.round(root.getHeight() * SCALE), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = image.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.scale(SCALE, SCALE);
      root.paint(g);
      List<Hotspot> positioned = new ArrayList<>(spots);
      if (dialog != null) {
        dialog.validate();
        JRootPane top = dialog.getRootPane();
        Point a = root.getLocationOnScreen();
        Point b = top.getLocationOnScreen();
        Graphics2D d = (Graphics2D) g.create();
        d.translate(b.x - a.x, b.y - a.y);
        top.paint(d);
        d.dispose();
        // Toạ độ vùng bấm của hộp thoại tính theo root pane hộp thoại; dời về hệ toạ độ khung chính.
        positioned.replaceAll(s -> new Hotspot(new Rectangle(s.box().x + b.x - a.x, s.box().y + b.y - a.y,
            s.box().width, s.box().height), s.target(), s.label()));
      }
      g.dispose();
      try {
        ImageIO.write(image, "png", dir.resolve(id + ".png").toFile());
      } catch (java.io.IOException e) {
        throw new java.io.UncheckedIOException(e);
      }
      result[0] = new Screen(id, title, group, root.getWidth(), root.getHeight(), List.copyOf(positioned));
    });
    return result[0];
  }

  private static void settle() throws Exception {
    for (int i = 0; i < 6; i++) {
      SwingUtilities.invokeAndWait(() -> {
        for (Window w : Window.getWindows()) {
          if (w.isShowing()) {
            w.validate();
          }
        }
      });
    }
  }

  private static String json(List<Screen> screens, int width, int height) {
    StringBuilder sb = new StringBuilder("{\n  \"app\": \"DTAQ\",\n  \"salesFlow\": {"
        + "\"start\":\"BH-SALES_HOME\",\"processing\":\"" + SALE + "-processing\",\"receipt\":\"" + SALE
        + "-receipt\"},\n  \"scale\": ").append(SCALE)
        .append(",\n  \"window\": [").append(width).append(", ").append(height).append("],\n  \"screens\": [\n");
    for (int i = 0; i < screens.size(); i++) {
      Screen s = screens.get(i);
      sb.append("    {\"id\": ").append(q(s.id())).append(", \"file\": ").append(q(s.id() + ".png"))
          .append(", \"title\": ").append(q(s.title())).append(", \"group\": ").append(q(s.group()))
          .append(", \"width\": ").append(s.width()).append(", \"height\": ").append(s.height())
          .append(", \"hotspots\": [");
      for (int j = 0; j < s.hotspots().size(); j++) {
        Hotspot h = s.hotspots().get(j);
        sb.append(j == 0 ? "\n" : ",\n").append("      {\"x\": ").append(h.box().x).append(", \"y\": ")
            .append(h.box().y).append(", \"w\": ").append(h.box().width).append(", \"h\": ")
            .append(h.box().height).append(", \"target\": ").append(q(h.target())).append(", \"label\": ")
            .append(q(h.label())).append("}");
      }
      sb.append(s.hotspots().isEmpty() ? "]}" : "\n    ]}").append(i < screens.size() - 1 ? ",\n" : "\n");
    }
    return sb.append("  ]\n}\n").toString();
  }

  private static String q(String s) {
    StringBuilder sb = new StringBuilder("\"");
    for (char ch : s.toCharArray()) {
      switch (ch) {
        case '"' -> sb.append("\\\"");
        case '\\' -> sb.append("\\\\");
        case '\n' -> sb.append("\\n");
        default -> sb.append(ch < 0x20 ? String.format("\\u%04x", (int) ch) : String.valueOf(ch));
      }
    }
    return sb.append('"').toString();
  }
}
