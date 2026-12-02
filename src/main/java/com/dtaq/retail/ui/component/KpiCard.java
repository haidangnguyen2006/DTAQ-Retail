package com.dtaq.retail.ui.component;

import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqFonts;
import com.dtaq.retail.ui.theme.DtaqIcons;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.JLabel;
import net.miginfocom.swing.MigLayout;

/**
 * Thẻ hiển thị chỉ số quan trọng (KPI Card). Chưa có dữ liệu thì hiện "—".
 */
public class KpiCard extends Card {

  /** Xu hướng so với kỳ trước; quyết định màu và mũi tên của chú thích. */
  public enum Trend {
    UP("trending-up", DtaqColors.SUCCESS),
    DOWN("trending-down", DtaqColors.DANGER),
    NEUTRAL(null, DtaqColors.TEXT_MUTED);

    /** Tên icon Lucide (thay cho ký tự mũi tên); null nếu không có icon. */
    private final String iconName;
    private final Color color;

    Trend(String iconName, Color color) {
      this.iconName = iconName;
      this.color = color;
    }
  }

  private static final String EMPTY_VALUE = "—";

  private final JLabel labelTitle = new JLabel();
  private final JLabel valueLabel = new JLabel();
  private final JLabel captionLabel = new JLabel();

  public KpiCard(String labelText, String initialValue, String captionText) {
    super(DtaqSpacing.CARD_PADDING_KPI, 10, DtaqSpacing.RADIUS_L);
    // Cột chữ cho phép co (0:pref,grow) để icon góc phải không bao giờ bị đẩy tràn khỏi thẻ.
    setLayout(new MigLayout("fillx, insets " + DtaqSpacing.CARD_PADDING_KPI, "[0:pref,grow][]", "[]6[]6[]"));
    setMinimumSize(new Dimension(0, 112));

    labelTitle.setText(labelText);
    labelTitle.setFont(DtaqFonts.LABEL);
    labelTitle.setForeground(DtaqColors.TEXT_MUTED);
    add(labelTitle, "growx, wmin 0, wrap");

    valueLabel.setFont(DtaqFonts.KPI_VALUE);
    valueLabel.setForeground(DtaqColors.TEXT);
    setValue(initialValue);
    add(valueLabel, "growx, wmin 0, wrap");

    captionLabel.setFont(DtaqFonts.CAPTION);
    setCaption(captionText);
    // Luôn giữ chỗ một dòng chú thích trải hết bề ngang thẻ để chữ dài không bị cắt cứng ở mép.
    add(captionLabel, "spanx 2, growx, wmin 0, wrap, hmin 16");
  }

  /**
   * Gắn icon nhận diện ở góc phải thẻ (ô bo góc nền nhạt cùng tông). Chỉ là trang trí, không đổi số liệu.
   *
   * @return chính thẻ này để viết liền khi khởi tạo
   */
  public KpiCard withIcon(String iconName, Color tint) {
    add(Tile.icon(iconName, 18, tint, DtaqColors.alpha(tint, 0.11f), 36, DtaqSpacing.RADIUS_L),
        "cell 1 0 1 2, aligny top, gapleft 8");
    return this;
  }

  public void setValue(String value) {
    String text = value == null || value.isBlank() ? EMPTY_VALUE : value;
    valueLabel.setText(text);
    valueLabel.setToolTipText(EMPTY_VALUE.equals(text) ? null : text);
    // Giá trị dài thì hạ cỡ chữ theo bậc để hiển thị trọn vẹn trong lưới 3-4 thẻ.
    int len = text.length();
    valueLabel.setFont(len > 18 ? DtaqFonts.numeric(true, 17f, -0.2f)
        : len > 13 ? DtaqFonts.numeric(true, 19f, -0.3f)
        : len > 10 ? DtaqFonts.numeric(true, 21f, -0.3f) : DtaqFonts.KPI_VALUE);
  }

  public void setCaption(String caption) {
    // Chú thích rỗng vẫn giữ một dấu cách để dòng không co về 0.
    boolean co = caption != null && !caption.isEmpty();
    captionLabel.setText(co ? caption : " ");
    captionLabel.setToolTipText(co ? caption : null);
    captionLabel.setIcon(null);
    captionLabel.setForeground(Trend.NEUTRAL.color);
  }

  public void setTrend(Trend trend, String text) {
    captionLabel.setText(text != null ? text : "");
    captionLabel.setToolTipText(text != null && !text.isBlank() ? text : null);
    captionLabel.setIcon(trend.iconName == null ? null : DtaqIcons.icon(trend.iconName, 14, trend.color));
    captionLabel.setIconTextGap(4);
    captionLabel.setForeground(trend.color);
  }

  /** Trạng thái đang tải: giá trị "—" và bỏ chú thích. */
  public void setLoading() {
    valueLabel.setText(EMPTY_VALUE);
    captionLabel.setText("Đang tải…");
    captionLabel.setIcon(null);
    captionLabel.setForeground(Trend.NEUTRAL.color);
  }
}
