package com.dtaq.retail.ui.page.home;

import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.ui.component.Card;
import com.dtaq.retail.ui.component.DataTable;
import com.dtaq.retail.ui.component.DtaqButton;
import com.dtaq.retail.ui.component.KpiCard;
import com.dtaq.retail.ui.component.PageHeader;
import com.dtaq.retail.ui.component.StatefulView;
import com.dtaq.retail.ui.format.MoneyFormat;
import com.dtaq.retail.ui.format.PersonNames;
import com.dtaq.retail.ui.shell.Page;
import com.dtaq.retail.ui.shell.PageId;
import com.dtaq.retail.ui.shell.Shortcuts;
import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.table.DefaultTableModel;
import net.miginfocom.swing.MigLayout;

/**
 * Trang chủ dành cho Nhân viên bán hàng (SalesHomePage, Figma frame 1:1380).
 *
 * <p>Chỉ hiển thị số liệu do controller cung cấp qua {@link #render}; khi chưa có dữ liệu các chỉ số
 * hiện "—" và danh sách hóa đơn ở trạng thái rỗng.
 */
public class SalesHomePage implements Page {

  public record RecentInvoiceRow(String maHD, String khachHang, long tongThanhToan, String trangThai) {}

  /** Số liệu hôm nay của nhân viên đang đăng nhập; tiền là VND đã làm tròn. */
  public record SalesHomeData(
      long invoicesCount,
      long cashCollected,
      long taxIncluded,
      long customersServed,
      List<RecentInvoiceRow> recentInvoices
  ) {}

  private final NhanVien nhanVien;
  private final JPanel view;
  private final KpiCard kpiInvoices =
      new KpiCard("Hóa đơn hôm nay", "—", "Hóa đơn đã thanh toán đủ").withIcon("receipt-text", com.dtaq.retail.ui.theme.DtaqColors.CHART_1);
  private final KpiCard kpiCash =
      new KpiCard("Tiền mặt đã thu hôm nay", "—", "Bao gồm tiền thuế").withIcon("banknote", com.dtaq.retail.ui.theme.DtaqColors.CHART_3);
  private final KpiCard kpiCustomers =
      new KpiCard("Khách đã phục vụ hôm nay", "—", "Khách hàng có hóa đơn hôm nay").withIcon("users", com.dtaq.retail.ui.theme.DtaqColors.CHART_5);
  private final DefaultTableModel tableModel =
      DataTable.readOnlyModel(new String[] {"Hóa đơn", "Khách hàng", "Tổng thanh toán", "Trạng thái"});
  private final DataTable dataTable = new DataTable(tableModel, 48);
  private final StatefulView tableState;
  private final DtaqButton invoiceBtn = DtaqButton.primary("Lập hóa đơn", "receipt-text");

  private Consumer<PageId> onNavigateListener;
  private Runnable onShowListener;

  public SalesHomePage(NhanVien nhanVien) {
    this.nhanVien = Objects.requireNonNull(nhanVien, "nhanVien");

    view = new JPanel(new MigLayout(
        "fillx, insets " + DtaqSpacing.PAGE_PADDING,
        "[grow]",
        "[]" + DtaqSpacing.SECTION_GAP + "[]" + DtaqSpacing.SECTION_GAP + "[]"));
    view.setBackground(DtaqColors.BG_APP);

    PageHeader header = new PageHeader(
        getGreetingTime() + ", " + PersonNames.shortName(nhanVien.hoTen()),
        null);
    DtaqButton customersBtn = DtaqButton.secondary("Quản lý khách hàng", "users");
    customersBtn.addActionListener(e -> navigate(PageId.CUSTOMERS));
    invoiceBtn.setShortcutKey("F4");
    invoiceBtn.addActionListener(e -> navigate(PageId.RETAIL_INVOICE));
    header.setTrailing(customersBtn, invoiceBtn);
    view.add(header, "growx, wrap");

    JPanel kpiRow = new JPanel(new MigLayout(
        "fillx, insets 0", "[grow,fill]" + DtaqSpacing.KPI_GAP + "[grow,fill]" + DtaqSpacing.KPI_GAP + "[grow,fill]", "[]"));
    kpiRow.setOpaque(false);
    com.dtaq.retail.ui.component.Responsive.grid(kpiRow, 240, 3);
    kpiRow.add(kpiInvoices);
    kpiRow.add(kpiCash);
    kpiRow.add(kpiCustomers);
    view.add(kpiRow, "growx, wrap");

    dataTable.setCodeColumn(0);
    dataTable.setMoneyColumn(2);
    dataTable.setColumnWidths(140, 520, 160, 140);
    tableState = new StatefulView(
        dataTable, "receipt-text", "Chưa có dữ liệu hóa đơn", "Các hóa đơn vừa lập sẽ hiển thị tại đây.");
    Card tableCard = Card.titled("Hóa đơn gần đây", "Hôm nay");
    tableCard.setBody(tableState);
    view.add(tableCard, "growx");
  }

  /** Hiển thị dữ liệu trang chủ; {@code null} đưa trang về trạng thái rỗng. */
  public void render(SalesHomeData data) {
    tableModel.setRowCount(0);
    if (data == null) {
      kpiInvoices.setValue(null);
      kpiCash.setValue(null);
      kpiCustomers.setValue(null);
      tableState.showEmpty();
      return;
    }
    kpiInvoices.setValue(String.valueOf(data.invoicesCount()));
    kpiInvoices.setCaption(data.invoicesCount() + " hóa đơn đã thanh toán đủ");
    kpiCash.setValue(MoneyFormat.format(data.cashCollected()));
    kpiCash.setCaption("Bao gồm " + MoneyFormat.formatVnd(data.taxIncluded()) + " tiền thuế");
    kpiCustomers.setValue(String.valueOf(data.customersServed()));
    kpiCustomers.setCaption("Khách hàng có hóa đơn hôm nay");

    if (data.recentInvoices() == null || data.recentInvoices().isEmpty()) {
      tableState.showEmpty("receipt-text", "Chưa có hóa đơn hôm nay", "Các hóa đơn vừa lập sẽ hiển thị tại đây.");
      return;
    }
    for (RecentInvoiceRow row : data.recentInvoices()) {
      tableModel.addRow(new Object[] {row.maHD(), row.khachHang(), row.tongThanhToan(), row.trangThai()});
    }
    tableState.showContent();
  }

  public void showLoading() {
    kpiInvoices.setLoading();
    kpiCash.setLoading();
    kpiCustomers.setLoading();
    tableState.showLoading();
  }

  public void showError(String message) {
    kpiInvoices.setValue(null);
    kpiCash.setValue(null);
    kpiCustomers.setValue(null);
    tableState.showError(message);
  }

  /** Nhận yêu cầu nạp lại số liệu mỗi khi trang được mở. */
  public void setOnShow(Runnable listener) {
    this.onShowListener = listener;
  }

  @Override
  public void installShortcuts(InputMap inputMap, ActionMap actionMap) {
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.ADD, "quickInvoice", invoiceBtn);
    Shortcuts.bind(inputMap, actionMap, Shortcuts.REFRESH, "refreshSalesHome", this::onShow);
  }

  @Override
  public void onShow() {
    if (onShowListener != null) {
      onShowListener.run();
    }
  }

  /** Nhận yêu cầu chuyển trang từ các nút tắt ở tiêu đề. */
  public void setOnNavigate(Consumer<PageId> listener) {
    this.onNavigateListener = listener;
  }

  private void navigate(PageId target) {
    if (onNavigateListener != null) {
      onNavigateListener.accept(target);
    }
  }

  private static String getGreetingTime() {
    int hour = LocalTime.now().getHour();
    if (hour >= 5 && hour < 11) {
      return "Chào buổi sáng";
    } else if (hour >= 11 && hour < 13) {
      return "Chào buổi trưa";
    } else if (hour >= 13 && hour < 18) {
      return "Chào buổi chiều";
    }
    return "Chào buổi tối";
  }

  @Override
  public PageId id() {
    return PageId.SALES_HOME;
  }

  @Override
  public String title() {
    return "Trang chủ";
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
