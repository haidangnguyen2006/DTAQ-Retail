package com.dtaq.retail.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.dtaq.retail.controller.KhuyenMaiController;
import com.dtaq.retail.dao.DanhMucSanPhamDao;
import com.dtaq.retail.dao.DongSanPhamDao;
import com.dtaq.retail.dao.KhuyenMaiDao;
import com.dtaq.retail.entity.LoaiQuyen;
import com.dtaq.retail.entity.NhanVien;
import com.dtaq.retail.session.CurrentSession;
import com.dtaq.retail.ui.page.promotion.PromotionsPage;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.Action;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Kiểm tra hệ thống phím tắt thống nhất Shortcuts")
class ShortcutsTest {

  private static final NhanVien BAN_HANG = new NhanVien(
      "NVBH-2026-001", "Nguyễn Văn Bán", "0901234567", "ban@dtaq.vn",
      LocalDate.of(2026, 1, 1), "banhang", "hash", LoaiQuyen.NHAN_VIEN_BAN_HANG, true);

  @Test
  @DisplayName("bindButton chỉ kích hoạt nút khi nút đang hiển thị và khả dụng")
  void bindButtonRespectsShowingAndEnabled() {
    AtomicInteger clicks = new AtomicInteger();
    boolean[] showing = {true};
    JButton button = new JButton("Lưu") {
      @Override
      public boolean isShowing() {
        return showing[0];
      }
    };
    button.addActionListener(e -> clicks.incrementAndGet());

    InputMap inputMap = new InputMap();
    ActionMap actionMap = new ActionMap();
    Shortcuts.bindButton(inputMap, actionMap, Shortcuts.SAVE, "save", button);

    Action action = actionMap.get(inputMap.get(Shortcuts.SAVE));
    assertNotNull(action);

    action.actionPerformed(new ActionEvent(button, ActionEvent.ACTION_PERFORMED, ""));
    assertEquals(1, clicks.get(), "Nút đang hiện và bật phải được bấm");

    button.setEnabled(false);
    action.actionPerformed(new ActionEvent(button, ActionEvent.ACTION_PERFORMED, ""));
    assertEquals(1, clicks.get(), "Nút bị tắt không được bấm qua phím tắt");

    button.setEnabled(true);
    showing[0] = false;
    action.actionPerformed(new ActionEvent(button, ActionEvent.ACTION_PERFORMED, ""));
    assertEquals(1, clicks.get(), "Nút đang ẩn không được bấm qua phím tắt");
  }

  @Test
  @DisplayName("bindSearch gắn đồng thời cả F2 và Ctrl+F vào cùng một hành động")
  void bindSearchRegistersBothF2AndCtrlF() {
    JTextField field = new JTextField();
    InputMap inputMap = new InputMap();
    ActionMap actionMap = new ActionMap();

    Shortcuts.bindSearch(inputMap, actionMap, field);

    Object f2Key = inputMap.get(Shortcuts.SEARCH);
    Object ctrlFKey = inputMap.get(Shortcuts.SEARCH_ALT);
    assertNotNull(f2Key);
    assertEquals(f2Key, ctrlFKey);
    assertNotNull(actionMap.get(f2Key));
  }

  @Test
  @DisplayName("bindClearOnEscape chỉ xóa và gọi lại khi ô tìm kiếm đang có chữ")
  void bindClearOnEscapeClearsNonEmptyOnly() {
    JTextField field = new JTextField();
    AtomicInteger cleared = new AtomicInteger();
    Shortcuts.bindClearOnEscape(field, cleared::incrementAndGet);

    var listener = field.getActionForKeyStroke(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
    assertNotNull(listener);

    listener.actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
    assertEquals(0, cleared.get(), "Ô đã rỗng không gọi lại tìm kiếm");

    field.setText("Samsung");
    listener.actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
    assertEquals("", field.getText());
    assertEquals(1, cleared.get(), "Ô có chữ phải được xóa và gọi lại tìm kiếm");
  }

  @Test
  @DisplayName("AppShellFrame cài và gỡ sạch phím tắt trang mà vẫn giữ phím tắt toàn cục Ctrl+B và F1")
  void appShellInstallsAndUninstallsPageShortcutsSafely() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      AppShellFrame frame = new AppShellFrame(BAN_HANG, () -> {});
      try {
        AtomicInteger pageOneCalls = new AtomicInteger();
        AtomicInteger pageTwoCalls = new AtomicInteger();
        Page p1 = simplePage(PageId.SALES_HOME, (in, act) ->
            Shortcuts.bind(in, act, Shortcuts.ADD, "addOne", pageOneCalls::incrementAndGet));
        Page p2 = simplePage(PageId.PRODUCT_LOOKUP, (in, act) ->
            Shortcuts.bind(in, act, Shortcuts.REFRESH, "refreshTwo", pageTwoCalls::incrementAndGet));

        frame.registerPage(p1);
        frame.registerPage(p2);

        InputMap rootIn = frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap rootAct = frame.getRootPane().getActionMap();

        assertNotNull(rootIn.get(Shortcuts.TOGGLE_SIDEBAR), "Phím toàn cục Ctrl+B phải tồn tại");
        assertNotNull(rootIn.get(Shortcuts.HELP), "Phím toàn cục F1 phải tồn tại");

        frame.showPage(PageId.SALES_HOME);
        Object f4Key = rootIn.get(Shortcuts.ADD);
        assertNotNull(f4Key);
        rootAct.get(f4Key).actionPerformed(new ActionEvent(frame, ActionEvent.ACTION_PERFORMED, ""));
        assertEquals(1, pageOneCalls.get());

        frame.showPage(PageId.PRODUCT_LOOKUP);
        assertNull(rootIn.get(Shortcuts.ADD), "Phím tắt F4 của trang cũ phải được gỡ sạch");
        Object f5Key = rootIn.get(Shortcuts.REFRESH);
        assertNotNull(f5Key);
        rootAct.get(f5Key).actionPerformed(new ActionEvent(frame, ActionEvent.ACTION_PERFORMED, ""));
        assertEquals(1, pageTwoCalls.get());

        assertNotNull(rootIn.get(Shortcuts.TOGGLE_SIDEBAR), "Ctrl+B vẫn còn sau khi chuyển trang");
        assertNotNull(rootIn.get(Shortcuts.HELP), "F1 vẫn còn sau khi chuyển trang");
      } finally {
        frame.dispose();
      }
    });
  }

  @Test
  @DisplayName("Nhân viên bán hàng nhấn F4 trên PromotionsPage không thể mở hộp thoại tạo khuyến mãi")
  void salesStaffCannotTriggerPromotionsF4() throws Exception {
    KhuyenMaiDao kmDao = stubDao(KhuyenMaiDao.class);
    DongSanPhamDao dspDao = stubDao(DongSanPhamDao.class);
    DanhMucSanPhamDao dmDao = stubDao(DanhMucSanPhamDao.class);
    javax.sql.DataSource ds = stubDao(javax.sql.DataSource.class);
    KhuyenMaiController controller = new KhuyenMaiController(kmDao, dspDao, dmDao, ds);

    CurrentSession.set(BAN_HANG);
    try {
      SwingUtilities.invokeAndWait(() -> {
        PromotionsPage page = new PromotionsPage(controller);
        InputMap in = new InputMap();
        ActionMap act = new ActionMap();
        page.installShortcuts(in, act);

        Object f4 = in.get(Shortcuts.ADD);
        assertNotNull(f4);
        // Nếu F4 bỏ qua kiểm tra nút ẩn/khóa, lệnh này sẽ mở modal dialog và treo bài kiểm thử.
        act.get(f4).actionPerformed(new ActionEvent(page.view(), ActionEvent.ACTION_PERFORMED, ""));
      });
    } finally {
      CurrentSession.clear();
    }
  }

  private static Page simplePage(
      PageId id, java.util.function.BiConsumer<InputMap, ActionMap> shortcutInstaller) {
    JPanel panel = new JPanel();
    return new Page() {
      @Override public PageId id() { return id; }
      @Override public String title() { return id.name(); }
      @Override public String section() { return "Test"; }
      @Override public JComponent view() { return panel; }
      @Override public void installShortcuts(InputMap in, ActionMap act) {
        shortcutInstaller.accept(in, act);
      }
    };
  }

  @SuppressWarnings("unchecked")
  private static <T> T stubDao(Class<T> type) {
    return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, args) -> {
      if (m.getReturnType().equals(List.class)) {
        return List.of();
      }
      if (m.getReturnType().equals(boolean.class)) {
        return false;
      }
      return null;
    });
  }
}
