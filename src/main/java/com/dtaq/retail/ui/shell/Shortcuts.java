package com.dtaq.retail.ui.shell;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Objects;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.KeyStroke;

/**
 * Quy ước phím tắt thống nhất toàn hệ thống DTAQ.
 *
 * <ul>
 *   <li>{@code F1} — Xem bảng phím tắt hệ thống.
 *   <li>{@code F2} / {@code Ctrl+F} — Đưa con trỏ vào ô tìm kiếm chính của màn hình.
 *   <li>{@code F3} — Ô tìm kiếm phụ (tìm sản phẩm trên màn hình lập hóa đơn).
 *   <li>{@code F4} — Thao tác tạo mới / lập hóa đơn nhanh.
 *   <li>{@code F5} — Làm mới dữ liệu của màn hình hiện tại.
 *   <li>{@code F8} — Hoàn tất giao dịch chính (thanh toán, đổi/trả, sao lưu ngay).
 *   <li>{@code Ctrl+S} — Lưu biểu mẫu / lưu hóa đơn tạm / lưu cấu hình.
 *   <li>{@code Ctrl+E} — Xuất báo cáo Excel.
 *   <li>{@code Ctrl+B} — Thu gọn hoặc mở rộng menu điều hướng.
 *   <li>{@code Esc} — Đóng hộp thoại hoặc xóa nhanh từ khóa đang nhập trong ô tìm kiếm.
 * </ul>
 */
public final class Shortcuts {

  public static final KeyStroke HELP = KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0);
  public static final KeyStroke SEARCH = KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0);
  public static final KeyStroke SEARCH_ALT =
      KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK);
  public static final KeyStroke SEARCH_SECONDARY = KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0);
  public static final KeyStroke ADD = KeyStroke.getKeyStroke(KeyEvent.VK_F4, 0);
  public static final KeyStroke REFRESH = KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0);
  public static final KeyStroke COMPLETE = KeyStroke.getKeyStroke(KeyEvent.VK_F8, 0);
  public static final KeyStroke SAVE =
      KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK);
  public static final KeyStroke EXPORT =
      KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK);
  public static final KeyStroke TOGGLE_SIDEBAR =
      KeyStroke.getKeyStroke(KeyEvent.VK_B, InputEvent.CTRL_DOWN_MASK);

  private Shortcuts() {}

  /** Gắn một phím tắt với hành động bất kỳ. */
  public static void bind(
      InputMap inputMap, ActionMap actionMap, KeyStroke key, String actionName, Runnable action) {
    Objects.requireNonNull(inputMap, "inputMap");
    Objects.requireNonNull(actionMap, "actionMap");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(actionName, "actionName");
    Objects.requireNonNull(action, "action");
    inputMap.put(key, actionName);
    actionMap.put(actionName, new AbstractAction() {
      @Override
      public void actionPerformed(ActionEvent e) {
        action.run();
      }
    });
  }

  /**
   * Gắn cả {@code F2} và {@code Ctrl+F} để đưa con trỏ vào ô tìm kiếm (chọn sẵn chữ để gõ đè ngay).
   */
  public static void bindSearch(InputMap inputMap, ActionMap actionMap, JTextField field) {
    Objects.requireNonNull(field, "field");
    Runnable focus = () -> {
      if (field.isShowing() && field.isEnabled()) {
        field.requestFocusInWindow();
        field.selectAll();
      }
    };
    bind(inputMap, actionMap, SEARCH, "focusSearch", focus);
    inputMap.put(SEARCH_ALT, "focusSearch");
  }

  /** Gắn cả {@code F2} và {@code Ctrl+F} để đưa con trỏ vào một thành phần lọc (ví dụ JComboBox). */
  public static void bindFocus(InputMap inputMap, ActionMap actionMap, Component target) {
    Objects.requireNonNull(target, "target");
    Runnable focus = () -> {
      if (target.isShowing() && target.isEnabled()) {
        target.requestFocusInWindow();
      }
    };
    bind(inputMap, actionMap, SEARCH, "focusSearch", focus);
    inputMap.put(SEARCH_ALT, "focusSearch");
  }

  /**
   * Gắn phím tắt kích hoạt một nút bấm; chỉ thực thi khi nút đang hiển thị và khả dụng để không bao
   * giờ vượt qua phân quyền hay trạng thái đang xử lý.
   */
  public static void bindButton(
      InputMap inputMap, ActionMap actionMap, KeyStroke key, String actionName,
      AbstractButton button) {
    Objects.requireNonNull(button, "button");
    bind(inputMap, actionMap, key, actionName, () -> {
      if (button.isShowing() && button.isEnabled()) {
        button.doClick();
      }
    });
  }

  /** Gắn phím {@code Esc} ngay trên ô tìm kiếm để xóa nhanh từ khóa và chạy lại tìm kiếm/duyệt. */
  public static void bindClearOnEscape(JTextField field, Runnable onClear) {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(onClear, "onClear");
    field.registerKeyboardAction(e -> {
      if (!field.getText().isEmpty()) {
        field.setText("");
        onClear.run();
      }
    }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_FOCUSED);
  }
}
