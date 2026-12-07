package com.dtaq.retail.ui.page.invoice;

import com.dtaq.retail.controller.BanHangController;
import com.dtaq.retail.dao.HoaDonTamDao.HoaDonTam;
import com.dtaq.retail.entity.ChiTietHoaDon;
import com.dtaq.retail.entity.KhachHang;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.entity.SanPham;
import com.dtaq.retail.exception.DataAccessException;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.ConfirmDialog;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.FormField;
import com.dtaq.retail.ui.component.InfoCallout;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.ShortcutBar;
import com.dtaq.retail.util.TienUtil;
import com.dtaq.retail.ui.component.StatefulView;
import com.dtaq.retail.ui.component.StatusPill;
import com.dtaq.retail.ui.component.Tile;
import com.dtaq.retail.ui.component.Toast;
import com.dtaq.retail.ui.component.ViewportPanel;
import com.dtaq.retail.ui.component.table.RowAction;
import com.dtaq.retail.ui.format.DateFormats;
import com.dtaq.retail.ui.format.MoneyFormat;
import com.dtaq.retail.ui.format.PhoneFormat;
import com.dtaq.retail.ui.page.customer.KhachHangPicker;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqFonts;
import com.dtaq.retail.ui.theme.DtaqIcons;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import java.awt.Color;
import java.awt.Frame;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import net.miginfocom.swing.MigLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Màn hình Lập hóa đơn bán lẻ (UC003, RetailInvoicePage).
 *
 * <p>Trang chỉ hiển thị: tổng tiền, thuế, số hóa đơn và kết quả thanh toán do controller cung cấp
 * qua các hàm {@code set…}/{@code show…}; mọi thao tác của người dùng được chuyển ra qua các
 * callback {@code setOn…}. Chưa gắn callback thì điều khiển tương ứng bị tắt.
 */
public class RetailInvoicePage implements Page {

  private static final Logger log = LoggerFactory.getLogger(RetailInvoicePage.class);

  public record CustomerInfo(String maKH, String hoTen, String sdt, String diaChi) {}

  public record ProductResult(
      String maDongSP, String tenDongSP, int tonKho, String thueSuat, long donGia) {}

  public record CartItem(
      String maDongSP, String tenDongSP, int soLuong, long donGiaTruocThue,
      String thueSuat, long thanhTienSauThue, int tonKho) {}

  private static final String NOT_CONNECTED_TIP = "Tính năng tạm thời chưa khả dụng";
  private static final String DRAFT_PILL_TEXT = "Hóa đơn mới · Bản nháp";
  private static final String PAY_TEXT = "Thanh toán bằng tiền mặt";
  private static final String PAID_TEXT = "Đã thu đủ tiền mặt";
  private static final int RIGHT_COLUMN_WIDTH = 380;
  private static final int WRAP_WIDTH = 300;
  private static final int RESULT_LIST_MAX_HEIGHT = 300;

  private final NhanVien nhanVien;
  private BanHangController banHangController;
  private KhachHangPicker khachHangPicker;
  private final JPanel view;
  private final PageHeader header;
  private final StatusPill invoiceStatusPill = StatusPill.neutral(DRAFT_PILL_TEXT);

  private final FormField phoneLookupField =
      FormField.text("Tìm khách hàng theo số điện thoại", "Nhập số điện thoại khách hàng", "phone");
  private final DtaqButton lookupCustomerBtn = DtaqButton.secondary("Tìm khách hàng", "user-round-search");
  private final JPanel customerLookupStatusPanel = new JPanel(new MigLayout("insets 0, gapx 8", "[][]", "[center]"));

  private final FormField productSearchField = FormField.search("Tìm sản phẩm", "Nhập mã hoặc tên sản phẩm");
  private final JPanel productResultsPanel = new JPanel(new MigLayout("fillx, insets 0, hidemode 3", "[grow]", "[]8[]"));
  private final JPanel productRowsPanel = new JPanel(new MigLayout("fillx, insets 0, gapy 6", "[grow]", "[]"));
  private final JScrollPane productResultsScroll = new JScrollPane(new ViewportPanel(productRowsPanel) {
    { setOpaque(false); }
  });
  private final List<ResultRowView> resultRowViews = new ArrayList<>();

  private final JLabel cartSubtitleLabel = new JLabel("0 sản phẩm · 0 đơn vị");
  private final DefaultTableModel cartTableModel =
      DataTable.readOnlyModel(new String[] {"Mã", "Tên sản phẩm", "SL", "Đơn giá", "Thuế", "Thành tiền", ""}, 6);
  private final DataTable cartTable = new DataTable(cartTableModel, 52);
  private final StatefulView cartState;

  private final JPanel customerInfoContent = new JPanel(new MigLayout("fillx, insets 0, gapy 4", "[grow]", "[]"));

  private final JLabel subtotalLabel = new JLabel("0 VNĐ");
  private final JLabel giamGiaLabel = new JLabel("0 VNĐ");
  private final JLabel taxLabel = new JLabel("0 VNĐ");
  private final JLabel totalAmountLabel = new JLabel("0");
  private final FormField cashField = FormField.money("Tiền khách đưa (VNĐ)", "0");
  private final JLabel changeLabel = new JLabel("0 VNĐ");
  private final JPanel cashSuggestionPanel = new JPanel(
      new MigLayout(
          "insets 0, gapy 4, wrap 3", "[grow,fill]6[grow,fill]6[grow,fill]", "[]"));
  private long suggestionTotal = Long.MIN_VALUE;
  private final DtaqButton payButton = DtaqButton.primary(PAY_TEXT);
  private final DtaqButton saveDraftBtn = DtaqButton.secondary("Lưu hóa đơn tạm", "save");
  private final DtaqButton openDraftBtn = DtaqButton.secondary("Mở hóa đơn tạm", "folder");
  private final DtaqButton cancelInvoiceBtn = DtaqButton.dangerSoft("Hủy hóa đơn");
  private final JLabel conditionLabel = new JLabel();

  private CustomerInfo currentCustomer;
  private String customerLookupMessage;
  private final List<CartItem> cartItems = new ArrayList<>();
  private InvoiceTotals totals = InvoiceTotals.EMPTY;
  private final List<ProductResult> searchResults = new ArrayList<>();
  private boolean resultsVisible;
  private int selectedResultIndex = -1;
  private boolean processing;
  private boolean paid;
  private String paymentError;
  private InvoiceViewState state = InvoiceViewState.NO_CUSTOMER;
  private final javax.swing.Timer timKiemTre =
      new javax.swing.Timer(300, e -> triggerProductSearch());
  private int lanTimKiem;

  private Consumer<String> onCustomerLookup;
  private Consumer<String> onProductSearch;
  private Consumer<ProductResult> onAddToCart;
  private Consumer<CartItem> onRemoveFromCart;
  private java.util.function.BiConsumer<String, Integer> onChangeQuantity;
  private LongConsumer onProcessPayment;
  private Runnable onNewInvoice;

  public RetailInvoicePage(NhanVien nhanVien) {
    this.nhanVien = Objects.requireNonNull(nhanVien, "nhanVien");
    timKiemTre.setRepeats(false);

    view = new JPanel(new MigLayout(
        "fill, insets " + DtaqSpacing.PAGE_PADDING,
        "[grow]",
        "[]" + DtaqSpacing.SECTION_GAP + "[grow]"));
    view.setBackground(DtaqColors.BG_APP);

    header = new PageHeader("Lập hóa đơn bán lẻ", null);
    header.setTrailing(invoiceStatusPill);
    view.add(header, "growx, wrap");

    cartState = new StatefulView(
        buildCartContent(), "shopping-cart", "Chưa có sản phẩm trong giỏ",
        "Nhấn F3 để tìm sản phẩm và bắt đầu lập hóa đơn.");

    JPanel body = new JPanel(new MigLayout(
        "fill, insets 0", "[grow,fill]20[" + RIGHT_COLUMN_WIDTH + "px!,fill]", "[grow,fill]"));
    body.setOpaque(false);
    body.add(scroller(buildLeftColumn()));
    body.add(scroller(buildRightColumn()));
    view.add(body, "grow, push");

    refreshView();
  }

  /**
   * Khởi tạo trang đã nối với bộ điều khiển bán hàng và bộ chọn khách hàng.
   *
   * <p>Hàm dựng một tham số vẫn dùng được độc lập (mọi điều khiển bị tắt); hàm dựng này gắn thêm
   * callback tra cứu khách hàng, tìm sản phẩm, giỏ hàng và thanh toán để trang thao tác được thật.
   *
   * @param nhanVien nhân viên đang lập hóa đơn; không được {@code null}
   * @param banHangController bộ điều khiển bán hàng; không được {@code null}
   * @param khachHangPicker bộ chọn khách hàng theo số điện thoại; không được {@code null}
   */
  public RetailInvoicePage(
      NhanVien nhanVien, BanHangController banHangController, KhachHangPicker khachHangPicker) {
    this(nhanVien);
    this.banHangController = Objects.requireNonNull(banHangController, "banHangController");
    this.khachHangPicker = Objects.requireNonNull(khachHangPicker, "khachHangPicker");

    setOnCustomerLookup(sdt -> this.khachHangPicker.chon(view, sdt).ifPresent(this::hienThiKhach));
    setOnProductSearch(this::timDong);
    setOnAddToCart(r -> thaoTacGio(
        () -> apDungKetQua(banHangController.themDong(r.maDongSP(), 1))));
    setOnChangeQuantity((ma, sl) -> thaoTacGio(
        () -> apDungKetQua(banHangController.datSoLuong(ma, sl))));
    setOnRemoveFromCart(c -> thaoTacGio(
        () -> apDungHoaDon(banHangController.boDong(c.maDongSP()))));
    setOnNewInvoice(banHangController::xoaGio);
    setOnProcessPayment(this::xuLyThanhToan);
    refreshView();
  }

  // ---------------------------------------------------------------- xử lý qua controller

  /** Mất kết nối CSDL khi thao tác giỏ không được làm văng ngoại lệ trên EDT. */
  private void thaoTacGio(Runnable thaoTac) {
    try {
      thaoTac.run();
    } catch (SecurityException e) {
      Toast.error(view, "Bạn không có quyền thực hiện thao tác này");
    } catch (DataAccessException e) {
      log.error("Không thể cập nhật giỏ hàng", e);
      Toast.error(view, "Không thể cập nhật giỏ hàng. Vui lòng thử lại.");
    } catch (IllegalArgumentException e) {
      Toast.error(view, e.getMessage());
    }
  }

  private void hienThiKhach(KhachHang khachHang) {
    setCustomer(new CustomerInfo(
        khachHang.maKH(), khachHang.hoTen(), khachHang.soDienThoai(), khachHang.diaChi()));
  }

  private void timDong(String tuKhoa) {
    int lan = ++lanTimKiem;
    new SwingWorker<List<BanHangController.DongBan>, Void>() {
      @Override
      protected List<BanHangController.DongBan> doInBackground() {
        return banHangController.timDongSanPham(tuKhoa);
      }

      @Override
      protected void done() {
        if (lan != lanTimKiem) {
          return;
        }
        try {
          List<ProductResult> ketQua = get().stream()
              .map(dong -> new ProductResult(
                  dong.maDongSP(), dong.tenDongSP(), dong.tonKho(),
                  dinhDangThue(dong.thueSuat()),
                  TienUtil.lamTron(dong.donGiaTruocThue()).longValueExact()))
              .toList();
          renderSearchResults(ketQua);
        } catch (Exception e) {
          baoLoiTraCuu(e);
          Toast.error(view, "Không thể tra cứu sản phẩm");
        }
      }
    }.execute();
  }

  private void apDungKetQua(BanHangController.KetQuaDoiDong kq) {
    if (!kq.thanhCong()) {
      Toast.error(view, kq.thongBao());
      return;
    }
    apDungHoaDon(kq.hoaDon());
  }

  private void apDungHoaDon(BanHangController.HoaDonTinh hoaDon) {
    List<CartItem> items = hoaDon.dongHang().stream()
        .map(dong -> new CartItem(
            dong.maDongSP(),
            dong.tenDongSP(),
            dong.soLuong(),
            TienUtil.lamTron(dong.donGiaTruocThue()).longValueExact(),
            dinhDangThue(dong.thueSuat()),
            dong.thanhTienSauThue().longValueExact(),
            dong.tonKho()))
        .toList();
    InvoiceTotals invoiceTotals = new InvoiceTotals(
        hoaDon.tongTruocThue().longValueExact(),
        hoaDon.tongThue().longValueExact(),
        hoaDon.tongThanhToan().longValueExact(),
        hoaDon.tongKhuyenMai().longValueExact());
    setCart(items, invoiceTotals);
  }

  private static String dinhDangThue(BigDecimal thueSuat) {
    return thueSuat.stripTrailingZeros().toPlainString() + "%";
  }

  private KhachHang khachHangHienTai() {
    return currentCustomer == null
        ? null
        : new KhachHang(
            currentCustomer.maKH(), currentCustomer.hoTen(),
            currentCustomer.sdt(), currentCustomer.diaChi());
  }

  private static void baoLoiTraCuu(Exception e) {
    if (e instanceof InterruptedException) {
      Thread.currentThread().interrupt();
    }
  }

  private void luuBanTam() {
    if (currentCustomer == null && cartItems.isEmpty()) {
      Toast.error(view, "Chọn khách hàng hoặc thêm sản phẩm trước khi lưu tạm");
      return;
    }
    try {
      HoaDonTam banTam = banHangController.luuBanTam(
          nhanVien.maNV(), nhanVien.hoTen(), khachHangHienTai());
      Toast.success(view, "Đã lưu hóa đơn tạm " + banTam.maTam());
      resetForNewInvoice();
    } catch (RuntimeException e) {
      log.warn("Không thể lưu hóa đơn tạm (exception={})", e.getClass().getName());
      Toast.error(view, "Không thể lưu hóa đơn tạm");
    }
  }

  private void moBanTam() {
    try {
      List<HoaDonTam> danhSach = banHangController.danhSachBanTam(nhanVien.maNV());
      if (danhSach.isEmpty()) {
        Toast.error(view, "Chưa có hóa đơn tạm nào");
        return;
      }
      Optional<String> maDaChon =
          new DraftInvoicesDialog(ownerFrame(), danhSach, banHangController::xoaBanTam).moBanTam();
      if (maDaChon.isEmpty()) {
        return;
      }
      String maTam = maDaChon.get();
      if (currentCustomer != null || !cartItems.isEmpty()) {
        ConfirmDialog.confirm(view, "Mở hóa đơn tạm",
            "Hóa đơn đang lập có dữ liệu chưa lưu. Bạn có muốn thay bằng hóa đơn tạm đã chọn?",
            "Mở hóa đơn tạm", () -> apDungBanTam(maTam));
      } else {
        apDungBanTam(maTam);
      }
    } catch (RuntimeException e) {
      Toast.error(view, "Không thể mở danh sách hóa đơn tạm");
    }
  }

  private void apDungBanTam(String maTam) {
    try {
      BanHangController.KetQuaKhoiPhuc kq =
          banHangController.khoiPhucBanTam(maTam, nhanVien.maNV());
      HoaDonTam banTam = kq.banTam();
      cashField.setText("");
      setCustomer(banTam.maKH() == null
          ? null
          : new CustomerInfo(banTam.maKH(), banTam.tenKhachHang(), banTam.sdtKhachHang(), null));
      apDungHoaDon(kq.hoaDon());
      if (!kq.dongDaDieuChinh().isEmpty()) {
        Toast.show(view, "Tồn kho đã thay đổi, đã giảm số lượng hoặc bỏ dòng: "
            + String.join(", ", kq.dongDaDieuChinh()), Toast.Kind.INFO);
      }
    } catch (IllegalArgumentException e) {
      Toast.error(view, "Hóa đơn tạm đã thay đổi hoặc không còn tồn tại. Vui lòng mở lại danh sách");
    } catch (RuntimeException e) {
      log.warn("Không thể mở hóa đơn tạm", e);
      Toast.error(view, "Không thể mở hóa đơn tạm");
    }
  }

  // ---------------------------------------------------------------- build

  private static JScrollPane scroller(JComponent content) {
    JScrollPane scroll = new JScrollPane(new ViewportPanel(content));
    scroll.setBorder(null);
    scroll.setOpaque(false);
    scroll.getViewport().setOpaque(false);
    scroll.getVerticalScrollBar().setUnitIncrement(16);
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    return scroll;
  }

  private JPanel buildLeftColumn() {
    JPanel leftCol = new JPanel(new MigLayout("fillx, insets 0 0 0 6", "[grow]", "[]16[]16[]14[]"));
    leftCol.setOpaque(false);
    leftCol.add(buildCustomerLookupCard(), "growx, wrap");
    leftCol.add(buildProductSearchCard(), "growx, wrap");
    leftCol.add(buildCartCard(), "growx, wrap");
    leftCol.add(ShortcutBar.invoiceDefaults(), "growx");
    return leftCol;
  }

  private Card buildCustomerLookupCard() {
    // Không thêm khoảng cách: FormField đã chừa dòng thông báo ngay dưới ô nhập.
    Card card = new Card(DtaqSpacing.CARD_PADDING_COMPACT, 0);
    JPanel searchRow = new JPanel(new MigLayout("fillx, insets 0", "[grow]12[]", "[bottom]"));
    searchRow.setOpaque(false);

    phoneLookupField.setShortcut("F2");
    phoneLookupField.getTextField().addActionListener(e -> triggerCustomerLookup());
    searchRow.add(phoneLookupField, "growx");

    lookupCustomerBtn.addActionListener(e -> triggerCustomerLookup());
    // Căn nút với ô nhập: FormField chừa 20px (khoảng cách + dòng thông báo) dưới ô nhập.
    searchRow.add(lookupCustomerBtn, "gapbottom " + DtaqSpacing.FIELD_MESSAGE_H);
    searchRow.addComponentListener(new java.awt.event.ComponentAdapter() {
      @Override
      public void componentResized(java.awt.event.ComponentEvent e) {
        boolean narrow = searchRow.getWidth() < 560;
        MigLayout layout = (MigLayout) searchRow.getLayout();
        layout.setColumnConstraints(narrow ? "[0:pref,grow]" : "[0:pref,grow]12[]");
        layout.setComponentConstraints(phoneLookupField, "cell 0 0, growx");
        layout.setComponentConstraints(lookupCustomerBtn, narrow
            ? "cell 0 1, align right, gaptop 8" : "cell 1 0, aligny bottom, gapbottom " + DtaqSpacing.FIELD_MESSAGE_H);
        searchRow.revalidate();
      }
    });
    card.add(searchRow, "growx, wrap");

    customerLookupStatusPanel.setOpaque(false);
    card.add(customerLookupStatusPanel, "growx");
    return card;
  }

  private Card buildProductSearchCard() {
    Card card = new Card(DtaqSpacing.CARD_PADDING_COMPACT, 0);
    productSearchField.setShortcut("F3 · Enter để thêm");
    JTextField input = productSearchField.getTextField();
    input.addActionListener(e -> onProductEnter());
    input.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        doiTuKhoaSanPham();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        doiTuKhoaSanPham();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        doiTuKhoaSanPham();
      }
    });
    bindKey(input, KeyEvent.VK_DOWN, "dtaq.nextResult", () -> moveSelection(1));
    bindKey(input, KeyEvent.VK_UP, "dtaq.prevResult", () -> moveSelection(-1));
    bindKey(input, KeyEvent.VK_ESCAPE, "dtaq.hideResults", this::hideResults);
    card.add(productSearchField, "growx, wrap");

    productResultsPanel.setOpaque(false);
    productResultsPanel.setVisible(false);
    productRowsPanel.setOpaque(false);
    productResultsScroll.setBorder(null);
    productResultsScroll.setOpaque(false);
    productResultsScroll.getViewport().setOpaque(false);
    productResultsScroll.getVerticalScrollBar().setUnitIncrement(16);
    productResultsScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    card.add(productResultsPanel, "growx, gaptop 12");
    return card;
  }

  private Card buildCartCard() {
    Card card = new Card(DtaqSpacing.CARD_PADDING_COMPACT, 14);
    cartSubtitleLabel.setFont(DtaqFonts.CAPTION);
    cartSubtitleLabel.setForeground(DtaqColors.TEXT_MUTED);
    JPanel actions = new JPanel(new MigLayout("insets 0, gapx 8", "[][]", "[]"));
    actions.setOpaque(false);
    actions.add(cartSubtitleLabel);
    actions.add(cancelInvoiceBtn);
    cancelInvoiceBtn.addActionListener(e -> ConfirmDialog.confirm(view, "Hủy hóa đơn đang lập",
        "Thông tin khách hàng và giỏ hàng của hóa đơn đang lập sẽ bị xóa.",
        "Hủy hóa đơn", this::resetForNewInvoice));
    card.add(Card.buildHeader("Giỏ hàng", null, actions), "growx, wrap");
    card.setBody(cartState);
    return card;
  }

  private JPanel buildCartContent() {
    cartTable.setCodeColumn(0);
    cartTable.setNumberColumn(2);
    cartTable.setMoneyColumn(3);
    cartTable.setMoneyColumn(5);
    cartTable.setCellPadding(10);
    cartTable.setColumnWidths(90, 190, 44, 100, 60, 104, 150);
    cartTable.setVisibleRows(2, 6);
    cartTable.setActionColumn(6,
        RowAction.secondary("−", this::giamSoLuong),
        RowAction.secondary("+", this::tangSoLuong),
        RowAction.danger("Xóa", this::removeCartRow));

    JPanel content = new JPanel(new MigLayout("fillx, insets 0", "[grow]", "[]12[]"));
    content.setOpaque(false);
    content.add(cartTable, "growx, wrap");
    content.add(new InfoCallout(
        "Đơn giá và thuế suất được khóa theo sản phẩm. Không chỉnh giá hoặc áp dụng giảm giá tại quầy."), "growx");
    return content;
  }

  private JPanel buildRightColumn() {
    JPanel rightCol = new JPanel(new MigLayout("fillx, insets 0 6 0 0", "[grow]", "[]12[]"));
    rightCol.setOpaque(false);

    Card customerInfoCard = new Card(12, 8);
    // Lề ngang bằng thẻ cột trái; lề dọc giữ gọn để nút thanh toán luôn thấy ở màn thấp.
    ((MigLayout) customerInfoCard.getLayout()).setLayoutConstraints("fillx, insets 12 16 12 16, hidemode 3");
    customerInfoCard.add(Card.buildHeader("Thông tin khách hàng", null, null), "growx, wrap");
    customerInfoContent.setOpaque(false);
    customerInfoCard.add(customerInfoContent, "growx");
    rightCol.add(buildPaymentCard(), "growx, wrap");
    rightCol.add(customerInfoCard, "growx");
    return rightCol;
  }

  private Card buildPaymentCard() {
    // Lề ngang bằng thẻ cột trái; lề dọc giữ gọn để nút thanh toán luôn thấy ở màn thấp.
    Card card = new Card(12, 8);
    ((MigLayout) card.getLayout()).setLayoutConstraints("fillx, insets 12 16 12 16, hidemode 3");
    card.add(Card.buildHeader("Thanh toán", null, null), "growx, wrap");

    cashSuggestionPanel.setOpaque(false);

    JPanel totalsPanel = new JPanel(new MigLayout(
        "fillx, insets 0, gapy 6, hidemode 3", "[grow][]", "[]"));
    totalsPanel.setOpaque(false);

    addAmountRow(totalsPanel, "Tổng trước thuế:", subtotalLabel);
    addAmountRow(totalsPanel, "Giảm giá:", giamGiaLabel);
    addAmountRow(totalsPanel, "Tổng tiền thuế:", taxLabel);
    totalsPanel.add(new JSeparator(), "growx, span, wrap");

    JLabel totalTitle = new JLabel("Tổng thanh toán:");
    totalTitle.setFont(DtaqFonts.LABEL);
    totalTitle.setForeground(DtaqColors.PRIMARY_STRONG);
    JPanel totalBlock = new com.dtaq.retail.ui.component.Tile(DtaqColors.PRIMARY_SOFT, DtaqSpacing.RADIUS_CARD_SM);
    totalBlock.setLayout(new MigLayout("fillx, insets 10 12", "[grow]", "[]4[]"));
    totalBlock.add(totalTitle, "wrap");
    JPanel totalBig = new JPanel(new MigLayout("insets 0, gapx 4", "[][]", "[baseline]"));
    totalBig.setOpaque(false);
    totalAmountLabel.setFont(DtaqFonts.AMOUNT_XL);
    totalAmountLabel.setForeground(DtaqColors.PRIMARY_STRONG);
    totalBig.add(totalAmountLabel);
    JLabel vnd = new JLabel("VNĐ");
    vnd.setFont(DtaqFonts.CAPTION);
    vnd.setForeground(DtaqColors.TEXT_MUTED);
    totalBig.add(vnd);
    totalBlock.add(totalBig, "align right");
    totalsPanel.add(totalBlock, "growx, span, wrap");

    cashField.getTextField().getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent e) {
        onCashChanged();
      }

      @Override
      public void removeUpdate(DocumentEvent e) {
        onCashChanged();
      }

      @Override
      public void changedUpdate(DocumentEvent e) {
        onCashChanged();
      }
    });
    cashField.getTextField().addActionListener(e -> executePayment());
    totalsPanel.add(cashField, "growx, span, wrap");
    totalsPanel.add(cashSuggestionPanel, "growx, span, wrap");

    addAmountRow(totalsPanel, "Tiền trả lại khách:", changeLabel);

    saveDraftBtn.setEnabled(false);
    saveDraftBtn.setToolTipText("Lưu hóa đơn tạm (Ctrl+S)");
    saveDraftBtn.addActionListener(e -> luuBanTam());
    totalsPanel.add(saveDraftBtn, "growx, span, split 2");
    openDraftBtn.setEnabled(false);
    openDraftBtn.addActionListener(e -> moBanTam());
    totalsPanel.add(openDraftBtn, "growx, wrap");

    payButton.setShortcutKey("F8");
    payButton.setEnabled(false);
    payButton.addActionListener(e -> executePayment());
    totalsPanel.add(payButton, "growx, span, h 44!, wrap");

    conditionLabel.setFont(DtaqFonts.CAPTION);
    totalsPanel.add(conditionLabel, "growx, span");

    card.add(totalsPanel, "growx");
    return card;
  }

  /** Chữ nhiều dòng trong cột phải: đặt độ rộng cố định để HTML tự xuống dòng thay vì bị cắt. */
  private static String wrap(String text) {
    String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    return "<html><table width='" + WRAP_WIDTH + "' cellpadding='0' cellspacing='0'><tr><td>" + safe + "</td></tr></table></html>";
  }

  private static void addAmountRow(JPanel panel, String text, JLabel value) {
    JLabel label = new JLabel(text);
    label.setFont(DtaqFonts.BODY_13);
    label.setForeground(DtaqColors.TEXT_MUTED);
    panel.add(label);
    value.setFont(DtaqFonts.AMOUNT_ROW);
    value.setForeground(DtaqColors.TEXT);
    panel.add(value, "align right, wrap");
  }

  private static void bindKey(JTextField field, int keyCode, String name, Runnable action) {
    field.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(keyCode, 0), name);
    field.getActionMap().put(name, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        action.run();
      }
    });
  }

  // ---------------------------------------------------------------- public API (hiển thị)

  /** Hiển thị khách hàng đã chọn; {@code null} để bỏ chọn. */
  public void setCustomer(CustomerInfo customer) {
    this.currentCustomer = customer;
    this.customerLookupMessage = null;
    refreshView();
  }

  /** Báo không tìm thấy khách hàng theo số điện thoại đã nhập. */
  public void showCustomerNotFound(String phone) {
    this.currentCustomer = null;
    this.customerLookupMessage = "Không tìm thấy khách hàng có số điện thoại " + PhoneFormat.format(phone);
    refreshView();
  }

  /** Hiển thị kết quả tra cứu sản phẩm; {@code null} để ẩn danh sách, danh sách rỗng báo không có kết quả. */
  public void renderSearchResults(List<ProductResult> results) {
    searchResults.clear();
    if (results == null) {
      hideResults();
      return;
    }
    searchResults.addAll(results);
    selectedResultIndex = searchResults.isEmpty() ? -1 : 0;
    resultsVisible = true;
    renderResultRows();
  }

  /** Cập nhật giỏ hàng và tổng tiền (do controller tính). */
  public void setCart(List<CartItem> items, InvoiceTotals invoiceTotals) {
    cartItems.clear();
    if (items != null) {
      cartItems.addAll(items);
    }
    totals = invoiceTotals != null ? invoiceTotals : InvoiceTotals.EMPTY;
    paymentError = null;
    hideResults();
    refreshView();
  }

  /** Đang chờ controller xử lý thanh toán: khóa toàn bộ thao tác. */
  public void showProcessing() {
    processing = true;
    paymentError = null;
    refreshView();
  }

  /** Thanh toán thành công: hiển thị hóa đơn đã lưu; đóng hộp thoại sẽ bắt đầu hóa đơn mới. */
  public void showPaid(InvoiceReceiptDialog.ReceiptData receipt) {
    processing = false;
    paid = true;
    refreshView();
    Frame owner = ownerFrame();
    InvoiceReceiptDialog dialog = new InvoiceReceiptDialog(owner, this::resetForNewInvoice);
    dialog.render(receipt);
    dialog.setVisible(true);
  }

  /** Thanh toán thất bại: mở khóa và hiển thị lý do. */
  public void showPaymentError(String message) {
    processing = false;
    paymentError = (message == null || message.isBlank()) ? "Không thể hoàn tất thanh toán" : message;
    refreshView();
    Toast.error(view, paymentError);
  }

  /** Xóa toàn bộ dữ liệu hóa đơn đang hiển thị để lập hóa đơn mới. */
  public void resetForNewInvoice() {
    timKiemTre.stop();
    currentCustomer = null;
    customerLookupMessage = null;
    cartItems.clear();
    totals = InvoiceTotals.EMPTY;
    searchResults.clear();
    resultRowViews.clear();
    resultsVisible = false;
    selectedResultIndex = -1;
    processing = false;
    paid = false;
    paymentError = null;
    phoneLookupField.setText("");
    productSearchField.setText("");
    // setText("") bắn removeUpdate làm khởi động lại timKiemTre; dừng lại và vô hiệu kết quả cũ.
    timKiemTre.stop();
    lanTimKiem++;
    cashField.setText("");
    productResultsPanel.setVisible(false);
    refreshView();
    if (onNewInvoice != null) {
      onNewInvoice.run();
    }
  }

  public InvoiceViewState getViewState() {
    return state;
  }

  public void setOnCustomerLookup(Consumer<String> listener) {
    this.onCustomerLookup = listener;
    refreshView();
  }

  public void setOnProductSearch(Consumer<String> listener) {
    this.onProductSearch = listener;
    refreshView();
  }

  public void setOnAddToCart(Consumer<ProductResult> listener) {
    this.onAddToCart = listener;
    refreshView();
  }

  public void setOnRemoveFromCart(Consumer<CartItem> listener) {
    this.onRemoveFromCart = listener;
  }

  /**
   * Nhận yêu cầu đổi số lượng của một dòng trong giỏ hàng (mã dòng sản phẩm, số lượng mới).
   *
   * @param listener xử lý đổi số lượng; {@code null} để tắt hai nút tăng/giảm
   */
  public void setOnChangeQuantity(java.util.function.BiConsumer<String, Integer> listener) {
    this.onChangeQuantity = listener;
    refreshView();
  }

  /** Nhận số tiền khách đưa (VNĐ) khi người dùng bấm thanh toán. */
  public void setOnProcessPayment(LongConsumer listener) {
    this.onProcessPayment = listener;
    refreshView();
  }

  /** Gọi sau khi đóng hóa đơn đã thanh toán, để controller xóa giỏ hàng cũ. */
  public void setOnNewInvoice(Runnable listener) {
    this.onNewInvoice = listener;
  }

  // ---------------------------------------------------------------- hành vi

  private void triggerCustomerLookup() {
    if (onCustomerLookup != null && !isLocked()) {
      onCustomerLookup.accept(phoneLookupField.getText().trim());
    }
  }

  private void doiTuKhoaSanPham() {
    hideResults();
    if (!productSearchField.getText().isBlank()) {
      timKiemTre.restart();
    }
  }

  private void triggerProductSearch() {
    String keyword = productSearchField.getText().trim();
    if (onProductSearch != null && !isLocked() && !keyword.isBlank()) {
      onProductSearch.accept(keyword);
    }
  }

  private void onProductEnter() {
    if (resultsVisible && selectedResultIndex >= 0 && selectedResultIndex < searchResults.size()) {
      addResultToCart(searchResults.get(selectedResultIndex));
    } else {
      timKiemTre.stop();
      triggerProductSearch();
    }
  }

  private void moveSelection(int delta) {
    if (!resultsVisible || searchResults.isEmpty()) {
      return;
    }
    selectResult(Math.floorMod(selectedResultIndex + delta, searchResults.size()), true);
  }

  private void hideResults() {
    lanTimKiem++;
    timKiemTre.stop();
    resultsVisible = false;
    selectedResultIndex = -1;
    productResultsPanel.setVisible(false);
    productResultsPanel.revalidate();
    updateStateFlag();
  }

  private void addResultToCart(ProductResult result) {
    if (onAddToCart != null && !isLocked()) {
      onAddToCart.accept(result);
    }
  }

  private void removeCartRow(int modelRow) {
    if (onRemoveFromCart != null && !isLocked() && modelRow >= 0 && modelRow < cartItems.size()) {
      onRemoveFromCart.accept(cartItems.get(modelRow));
    }
  }

  private void giamSoLuong(int modelRow) {
    if (onChangeQuantity != null && !isLocked() && modelRow >= 0 && modelRow < cartItems.size()) {
      CartItem item = cartItems.get(modelRow);
      onChangeQuantity.accept(item.maDongSP(), item.soLuong() - 1);
    }
  }

  private void tangSoLuong(int modelRow) {
    if (onChangeQuantity != null && !isLocked() && modelRow >= 0 && modelRow < cartItems.size()) {
      CartItem item = cartItems.get(modelRow);
      onChangeQuantity.accept(item.maDongSP(), item.soLuong() + 1);
    }
  }

  private void onCashChanged() {
    paymentError = null;
    updatePayment();
  }

  private void executePayment() {
    if (!payButton.isEnabled() || onProcessPayment == null) {
      return;
    }
    long cash = cashField.getMoney();
    showProcessing();
    onProcessPayment.accept(cash);
  }

  /**
   * Gửi yêu cầu thanh toán cho bộ điều khiển ở luồng nền, sau đó cập nhật giao diện trong {@code
   * done()}.
   *
   * @param tienKhachDua số tiền mặt khách đưa (VNĐ)
   */
  private void xuLyThanhToan(long tienKhachDua) {
    if (banHangController == null) {
      showPaymentError(NOT_CONNECTED_TIP);
      return;
    }
    KhachHang khachHang = khachHangHienTai();
    if (khachHang == null) {
      showPaymentError("Vui lòng chọn khách hàng trước khi thanh toán");
      return;
    }
    long tongDangHienThi = totals.tongThanhToan();
    showProcessing();
    new SwingWorker<BanHangController.KetQuaThanhToan, Void>() {
      @Override
      protected BanHangController.KetQuaThanhToan doInBackground() {
        // Tệp hóa đơn tạm chỉ lưu mã, tên và SĐT. Dùng mã để đọc địa chỉ từ hồ sơ
        // chính thức, kể cả khi số điện thoại đã thay đổi hoặc có dữ liệu cũ bị trùng.
        KhachHang hoSo = khachHang.diaChi() == null
            ? khachHangPicker.timTheoMa(khachHang.maKH()).orElse(khachHang)
            : khachHang;
        return banHangController.thanhToan(nhanVien, hoSo, tienKhachDua, tongDangHienThi);
      }

      @Override
      protected void done() {
        try {
          BanHangController.KetQuaThanhToan kq = get();
          if (kq.thanhCong()) {
            showPaid(taoDuLieuHoaDon(kq));
          } else {
            // Vẽ lại giỏ theo giá hiện hành: lỗi có thể do giá hoặc tồn kho vừa thay đổi.
            try {
              apDungHoaDon(banHangController.hoaDonHienTai());
            } catch (RuntimeException khongTaiLaiDuoc) {
              log.warn("Không vẽ lại được giỏ hàng sau khi thanh toán thất bại (exception={})",
                  khongTaiLaiDuoc.getClass().getName());
            }
            showPaymentError(kq.thongBao());
          }
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          showPaymentError("Thanh toán bị gián đoạn");
        } catch (ExecutionException e) {
          log.warn("Không thể thanh toán (exception={})", e.getCause() == null
              ? e.getClass().getName() : e.getCause().getClass().getName());
          showPaymentError(thongBaoLoiThanhToan(e.getCause()));
        }
      }
    }.execute();
  }

  private static String thongBaoLoiThanhToan(Throwable nguyenNhan) {
    if (nguyenNhan instanceof DataAccessException) {
      return "Không thể ghi hóa đơn vào cơ sở dữ liệu";
    }
    if (nguyenNhan instanceof IllegalArgumentException
        || nguyenNhan instanceof IllegalStateException) {
      return "Không thể hoàn tất thanh toán";
    }
    return "Không thể hoàn tất thanh toán";
  }

  /** Chuyển kết quả thanh toán do controller trả về thành dữ liệu hiển thị của phiếu hóa đơn. */
  private InvoiceReceiptDialog.ReceiptData taoDuLieuHoaDon(
      BanHangController.KetQuaThanhToan kq) {
    List<InvoiceReceiptDialog.ReceiptItem> items = new ArrayList<>();
    int stt = 1;
    for (ChiTietHoaDon chiTiet : kq.chiTiet()) {
      SanPham sanPham = chiTiet.sanPham();
      items.add(new InvoiceReceiptDialog.ReceiptItem(
          stt++,
          sanPham.soSerial(),
          sanPham.dongSanPham().tenDongSP(),
          sanPham.dongSanPham().donViTinh(),
          1,
          chiTiet.donGiaBanTaiLucBan().longValueExact(),
          dinhDangThue(chiTiet.thueSuatTaiLucBan()),
          chiTiet.tienSauKhuyenMai().add(chiTiet.tienThue()).longValueExact()));
    }
    KhachHang khachHang = kq.chiTiet().getFirst().hoaDon().khachHang();
    return new InvoiceReceiptDialog.ReceiptData(
        "DTAQ Retail",
        null,
        null,
        kq.maHD(),
        LocalDateTime.now(),
        khachHang == null ? null : khachHang.hoTen(),
        khachHang == null ? null : khachHang.maKH(),
        khachHang == null ? null : khachHang.soDienThoai(),
        khachHang == null ? null : khachHang.diaChi(),
        nhanVien.hoTen(),
        items,
        kq.tongTruocThue(),
        kq.tongThue(),
        kq.tongThanhToan(),
        kq.tienKhachDua(),
        kq.tienTraLai(),
        kq.tongGiamGia());
  }

  private boolean isLocked() {
    return processing || paid;
  }

  private Frame ownerFrame() {
    java.awt.Window window = SwingUtilities.getWindowAncestor(view);
    return window instanceof Frame frame ? frame : null;
  }

  // ---------------------------------------------------------------- render

  private void refreshView() {
    updateStateFlag();
    updateLookupStatus();
    updateCustomerInfo();
    updateCart();
    updatePayment();
    updateControls();
    updateStatusPill();
  }

  private void updateStateFlag() {
    if (paid) {
      state = InvoiceViewState.PAID;
    } else if (processing) {
      state = InvoiceViewState.PROCESSING;
    } else if (currentCustomer == null) {
      state = InvoiceViewState.NO_CUSTOMER;
    } else if (resultsVisible) {
      state = InvoiceViewState.PRODUCT_RESULTS;
    } else if (cartItems.isEmpty()) {
      state = InvoiceViewState.CUSTOMER_SELECTED;
    } else {
      state = InvoiceViewState.READY_TO_PAY;
    }
  }

  private void updateStatusPill() {
    switch (state) {
      case PAID -> {
        invoiceStatusPill.setType(StatusPill.Type.SUCCESS);
        invoiceStatusPill.setText("Đã thanh toán");
      }
      case PROCESSING -> {
        invoiceStatusPill.setType(StatusPill.Type.WARNING);
        invoiceStatusPill.setText("Đang xử lý thanh toán");
      }
      default -> {
        invoiceStatusPill.setType(StatusPill.Type.NEUTRAL);
        invoiceStatusPill.setText(DRAFT_PILL_TEXT);
      }
    }
  }

  private void updateControls() {
    boolean locked = isLocked();
    boolean canLookup = onCustomerLookup != null;
    lookupCustomerBtn.setEnabled(canLookup && !locked);
    lookupCustomerBtn.setToolTipText(canLookup ? null : NOT_CONNECTED_TIP);
    phoneLookupField.getInputComponent().setEnabled(canLookup && !locked);

    boolean canSearch = onProductSearch != null;
    productSearchField.getInputComponent().setEnabled(canSearch && !locked);
    productSearchField.getInputComponent().setToolTipText(canSearch ? null : NOT_CONNECTED_TIP);

    boolean cashEnabled = !locked && !cartItems.isEmpty();
    cashField.getInputComponent().setEnabled(cashEnabled);
    for (java.awt.Component chip : cashSuggestionPanel.getComponents()) {
      chip.setEnabled(cashEnabled);
    }

    boolean canDraft = banHangController != null && !locked;
    boolean coDuLieuDangLap = currentCustomer != null || !cartItems.isEmpty();
    saveDraftBtn.setEnabled(canDraft);
    openDraftBtn.setEnabled(canDraft);
    cancelInvoiceBtn.setEnabled(canDraft && coDuLieuDangLap);
  }

  private void updateLookupStatus() {
    customerLookupStatusPanel.removeAll();
    if (currentCustomer != null) {
      customerLookupStatusPanel.add(new JLabel(DtaqIcons.icon("circle-check", 17, DtaqColors.PRIMARY)));
      JLabel success = new JLabel(currentCustomer.hoTen() + " · " + currentCustomer.maKH());
      success.setFont(DtaqFonts.BODY_13_MEDIUM);
      success.setForeground(DtaqColors.PRIMARY_STRONG);
      customerLookupStatusPanel.add(success);
    } else if (customerLookupMessage != null) {
      customerLookupStatusPanel.add(new JLabel(DtaqIcons.icon("alert-circle", 17, DtaqColors.DANGER)));
      JLabel error = new JLabel(customerLookupMessage);
      error.setFont(DtaqFonts.CAPTION);
      error.setForeground(DtaqColors.DANGER);
      customerLookupStatusPanel.add(error);
    } else {
      JLabel hint = new JLabel("Tra cứu khách hàng có sẵn hoặc thêm mới tại Quản lý khách hàng.");
      hint.setFont(DtaqFonts.CAPTION);
      hint.setForeground(DtaqColors.TEXT_MUTED);
      customerLookupStatusPanel.add(hint, "span 2");
    }
    customerLookupStatusPanel.revalidate();
    customerLookupStatusPanel.repaint();
  }

  private void updateCustomerInfo() {
    customerInfoContent.removeAll();
    if (currentCustomer == null) {
      JLabel notSelected = new JLabel("Chưa chọn khách hàng");
      notSelected.setFont(DtaqFonts.BUTTON);
      notSelected.setForeground(DtaqColors.TEXT_MUTED);
      customerInfoContent.add(notSelected, "wrap");

      JLabel hint = new JLabel(wrap("Tìm theo số điện thoại để tự động điền họ tên và địa chỉ vào hóa đơn."));
      hint.setFont(DtaqFonts.BODY_13);
      hint.setForeground(DtaqColors.TEXT_MUTED);
      customerInfoContent.add(hint, "growx");
    } else {
      JLabel badge = new JLabel(currentCustomer.maKH() + " · Khách hàng hiện có");
      badge.setFont(DtaqFonts.HINT);
      badge.setForeground(DtaqColors.TEXT_MUTED);
      customerInfoContent.add(badge, "wrap");

      JLabel name = new JLabel(currentCustomer.hoTen());
      name.setFont(DtaqFonts.CUSTOMER_NAME);
      name.setForeground(DtaqColors.TEXT);
      customerInfoContent.add(name, "wrap");

      JLabel phone = new JLabel(PhoneFormat.format(currentCustomer.sdt()));
      phone.setFont(DtaqFonts.BODY_14);
      customerInfoContent.add(phone, "wrap");

      String address = currentCustomer.diaChi() != null ? currentCustomer.diaChi() : "";
      JLabel addr = new JLabel(wrap(address));
      addr.setFont(DtaqFonts.BODY_13);
      addr.setForeground(DtaqColors.TEXT_MUTED);
      customerInfoContent.add(addr, "growx");
    }
    customerInfoContent.revalidate();
    customerInfoContent.repaint();
  }

  private void updateCart() {
    int totalUnits = cartItems.stream().mapToInt(CartItem::soLuong).sum();
    cartSubtitleLabel.setText(cartItems.size() + " sản phẩm · " + totalUnits + " đơn vị");
    cartTableModel.setRowCount(0);
    if (cartItems.isEmpty()) {
      cartState.showEmpty();
      return;
    }
    for (CartItem item : cartItems) {
      cartTableModel.addRow(new Object[] {
          item.maDongSP(), item.tenDongSP(), item.soLuong(), item.donGiaTruocThue(),
          item.thueSuat(), item.thanhTienSauThue(), ""});
    }
    cartState.showContent();
  }

  private void updatePayment() {
    long total = totals.tongThanhToan();
    updateCashSuggestions(total);
    subtotalLabel.setText(MoneyFormat.formatVnd(totals.tongTruocThue()));
    giamGiaLabel.setText(MoneyFormat.formatVnd(totals.tongGiamGia()));
    taxLabel.setText(MoneyFormat.formatVnd(totals.tongThue()));
    totalAmountLabel.setText(MoneyFormat.format(total));

    long cash = cashField.getMoney();
    changeLabel.setText(MoneyFormat.formatVnd(Math.max(0, cash - total)));

    boolean hasCart = !cartItems.isEmpty();
    boolean canPay = !isLocked() && currentCustomer != null && hasCart && total > 0
        && cash >= total && onProcessPayment != null;

    if (state == InvoiceViewState.PAID) {
      payButton.setBusy(false);
      payButton.setText(PAID_TEXT);
    } else if (state == InvoiceViewState.PROCESSING) {
      payButton.setBusy(true);
    } else {
      payButton.setBusy(false);
      payButton.setText(PAY_TEXT);
    }
    payButton.setEnabled(canPay);

    Color color = DtaqColors.TEXT_MUTED;
    String message;
    if (state == InvoiceViewState.PAID) {
      message = "Đã thu đủ 100% giá trị hóa đơn và hoàn tất giao dịch.";
    } else if (state == InvoiceViewState.PROCESSING) {
      message = "Đang xử lý thanh toán…";
    } else if (paymentError != null) {
      message = paymentError;
      color = DtaqColors.DANGER;
    } else if (currentCustomer == null) {
      message = "Chọn khách hàng và thêm sản phẩm để thanh toán.";
    } else if (!hasCart) {
      message = "Thêm sản phẩm vào giỏ hàng để tiếp tục.";
    } else if (cash < total) {
      message = "Thu đủ 100% giá trị hóa đơn (còn thiếu " + MoneyFormat.formatVnd(total - cash) + ").";
      color = DtaqColors.DANGER;
    } else if (onProcessPayment == null) {
      message = NOT_CONNECTED_TIP + ".";
    } else {
      message = "Đã nhận đủ tiền mặt. Nhấn F8 để hoàn tất thanh toán.";
      color = DtaqColors.PRIMARY_STRONG;
    }
    conditionLabel.setText(wrap(message));
    conditionLabel.setForeground(color);
  }

  /** Dựng lại hàng chip gợi ý tiền khách đưa; bỏ qua khi tổng thanh toán chưa đổi. */
  private void updateCashSuggestions(long total) {
    if (total == suggestionTotal) {
      return;
    }
    suggestionTotal = total;
    cashSuggestionPanel.removeAll();

    List<Long> amounts = CashSuggestions.forTotal(total);
    if (amounts.isEmpty()) {
      cashSuggestionPanel.setVisible(false);
      cashSuggestionPanel.revalidate();
      cashSuggestionPanel.repaint();
      return;
    }

    JLabel caption = new JLabel("Gợi ý nhanh:");
    caption.setFont(DtaqFonts.HINT);
    caption.setForeground(DtaqColors.TEXT_SUBTLE);
    cashSuggestionPanel.add(caption, "span 3, wrap");

    for (long amount : amounts) {
      DtaqButton chip = DtaqButton.secondarySmall(MoneyFormat.format(amount));
      chip.setToolTipText("Phân rã: " + CashSuggestions.describe(amount));
      chip.addActionListener(e -> applyCashSuggestion(amount));
      cashSuggestionPanel.add(chip, "growx, h 30!");
    }

    cashSuggestionPanel.setVisible(true);
    cashSuggestionPanel.revalidate();
    cashSuggestionPanel.repaint();
  }

  /**
   * Điền số tiền gợi ý vào ô tiền khách đưa. Không gọi lại phần tính toán thanh toán vì
   * {@code DocumentListener} của ô nhập đã tự cập nhật tiền thừa và trạng thái nút thanh toán.
   */
  private void applyCashSuggestion(long amount) {
    if (isLocked() || cartItems.isEmpty()) {
      return;
    }
    cashField.setText(Long.toString(amount));
    cashField.getTextField().requestFocusInWindow();
  }

  private void renderResultRows() {
    productResultsPanel.removeAll();
    productRowsPanel.removeAll();
    resultRowViews.clear();

    JPanel headerRow = new JPanel(new MigLayout("fillx, insets 0", "[grow][]", "[]"));
    headerRow.setOpaque(false);
    JLabel count = new JLabel(searchResults.isEmpty()
        ? "Không tìm thấy sản phẩm phù hợp" : searchResults.size() + " kết quả phù hợp");
    count.setFont(DtaqFonts.CAPTION);
    count.setForeground(DtaqColors.TEXT_MUTED);
    headerRow.add(count, "align left");
    if (!searchResults.isEmpty()) {
      JLabel priceHint = new JLabel("Đơn giá trước thuế · VNĐ");
      priceHint.setFont(DtaqFonts.HINT);
      priceHint.setForeground(DtaqColors.TEXT_SUBTLE);
      headerRow.add(priceHint, "align right");
    }
    productResultsPanel.add(headerRow, "growx, wrap");

    for (int i = 0; i < searchResults.size(); i++) {
      ResultRowView rowView = buildResultRow(i);
      resultRowViews.add(rowView);
      productRowsPanel.add(rowView.row(), "growx, wrap");
    }
    if (!searchResults.isEmpty()) {
      productResultsScroll.getViewport().setViewPosition(new java.awt.Point(0, 0));
      productResultsPanel.add(productResultsScroll, "growx, hmax " + RESULT_LIST_MAX_HEIGHT);
    }

    productResultsPanel.setVisible(true);
    productResultsPanel.revalidate();
    productResultsPanel.repaint();
    updateStateFlag();
  }

  /** Cập nhật trạng thái chọn tại chỗ để giữ nguyên vị trí cuộn của danh sách kết quả. */
  private void selectResult(int index, boolean ensureVisible) {
    if (index < 0 || index >= resultRowViews.size()) {
      return;
    }
    int previous = selectedResultIndex;
    selectedResultIndex = index;
    if (previous != index) {
      if (previous >= 0 && previous < resultRowViews.size()) {
        applyResultRowSelection(resultRowViews.get(previous), false);
      }
      applyResultRowSelection(resultRowViews.get(index), true);
    }
    if (ensureVisible) {
      JPanel row = resultRowViews.get(index).row();
      productRowsPanel.scrollRectToVisible(row.getBounds());
    }
  }

  private static void applyResultRowSelection(ResultRowView rowView, boolean selected) {
    JPanel row = rowView.row();
    row.setBackground(selected ? DtaqColors.PRIMARY_SOFT : DtaqColors.SURFACE);
    row.setBorder(new FlatLineBorder(
        new Insets(1, 1, 1, 1), selected ? DtaqColors.PRIMARY_BORDER_SOFT : DtaqColors.BORDER, 1f, 16));
    DtaqButton addBtn = rowView.addBtn();
    addBtn.setVariant(selected ? DtaqButton.Variant.PRIMARY : DtaqButton.Variant.SECONDARY);
    addBtn.setShortcutKey(selected ? "↵" : null);
    row.repaint();
  }

  private ResultRowView buildResultRow(int index) {
    ProductResult res = searchResults.get(index);
    boolean selected = index == selectedResultIndex;

    JPanel row = new JPanel(new MigLayout("fillx, insets 10 12 10 12", "[]12[grow][]12[]", "[center]"));
    row.setOpaque(true);
    row.putClientProperty(FlatClientProperties.STYLE, "arc: 16");
    row.addMouseListener(new MouseAdapter() {
      @Override
      public void mouseClicked(MouseEvent e) {
        selectResult(index, false);
      }
    });

    row.add(Tile.icon("package", 20, DtaqColors.TEXT_MUTED, DtaqColors.BG_APP, 40, DtaqSpacing.RADIUS_CARD_SM));

    JPanel info = new JPanel(new MigLayout("insets 0, gapy 2", "[]", "[]"));
    info.setOpaque(false);
    JLabel name = new JLabel(res.tenDongSP());
    name.setFont(DtaqFonts.BODY_13_MEDIUM);
    info.add(name, "wrap");
    JLabel sub = new JLabel(
        res.maDongSP() + " · Tồn " + res.tonKho() + " · Thuế " + res.thueSuat());
    sub.setFont(DtaqFonts.HINT);
    sub.setForeground(DtaqColors.TEXT_MUTED);
    info.add(sub);
    row.add(info, "growx");

    JLabel price = new JLabel(MoneyFormat.format(res.donGia()));
    price.setFont(DtaqFonts.MONEY_TABLE);
    row.add(price, "align right");

    DtaqButton addBtn = selected ? DtaqButton.primarySmall("Thêm") : DtaqButton.secondarySmall("Thêm");
    addBtn.setEnabled(onAddToCart != null);
    addBtn.setToolTipText(onAddToCart != null ? null : NOT_CONNECTED_TIP);
    addBtn.addActionListener(e -> addResultToCart(res));
    row.add(addBtn, "align right");

    ResultRowView rowView = new ResultRowView(row, addBtn);
    applyResultRowSelection(rowView, selected);
    return rowView;
  }

  private record ResultRowView(JPanel row, DtaqButton addBtn) {}

  // ---------------------------------------------------------------- Page

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bindSearch(inputMap, actionMap, phoneLookupField.getTextField());
    Shortcuts.bind(inputMap, actionMap, Shortcuts.SEARCH_SECONDARY, "focusProduct", () -> {
      JTextField field = productSearchField.getTextField();
      if (field.isShowing() && field.isEnabled()) {
        field.requestFocusInWindow();
        field.selectAll();
      }
    });
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.SAVE, "saveDraft", saveDraftBtn);
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.COMPLETE, "payInvoice", payButton);
  }

  @Override
  public void onShow() {
  }

  @Override
  public void onHide() {
    hideResults();
  }

  @Override
  public boolean scrollable() {
    return false;
  }

  @Override
  public PageId id() {
    return PageId.RETAIL_INVOICE;
  }

  @Override
  public String title() {
    return "Lập hóa đơn bán lẻ";
  }

  @Override
  public String section() {
    return "Bán hàng";
  }

  @Override
  public JComponent view() {
    return view;
  }
}
