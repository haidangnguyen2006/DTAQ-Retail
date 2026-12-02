package com.dtaq.retail.ui.component;

import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import com.dtaq.retail.ui.theme.DtaqFonts;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.miginfocom.swing.MigLayout;

/**
 * Khối hiển thị trạng thái rỗng (Empty State): icon, tiêu đề, gợi ý và (tuỳ chọn) một nút hành động.
 */
public class EmptyState extends JPanel {

  public EmptyState(String iconName, String titleText, String hintText) {
    this(iconName, titleText, hintText, null);
  }

  public EmptyState(String iconName, String titleText, String hintText, DtaqButton action) {
    // Căn cả cụm vào giữa; nhãn dùng growx + căn giữa để chữ tiếng Việt không bị cắt 2-3px mép phải.
    super(new MigLayout("fillx, insets 28 32 28 32, align 50% 50%", "[center, grow]", "[]12[]4[]"));
    setOpaque(false);

    add(Tile.icon(iconName, 23, DtaqColors.TEXT_MUTED, DtaqColors.DISABLED_BG, 46, DtaqSpacing.RADIUS_L), "center, wrap");

    JLabel title = new JLabel(titleText, javax.swing.SwingConstants.CENTER);
    title.setFont(DtaqFonts.EMPTY_TITLE);
    title.setForeground(DtaqColors.TEXT);
    add(title, "growx, wrap");

    if (hintText != null && !hintText.trim().isEmpty()) {
      JLabel hint = new JLabel(hintText, javax.swing.SwingConstants.CENTER);
      hint.setFont(DtaqFonts.CAPTION);
      hint.setForeground(DtaqColors.TEXT_MUTED);
      add(hint, "growx, wrap");
    }

    if (action != null) {
      add(action, "center, gaptop 12");
    }
  }
}
