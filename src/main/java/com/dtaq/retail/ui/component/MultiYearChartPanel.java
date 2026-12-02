package com.dtaq.retail.ui.component;

import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqFonts;
import com.dtaq.retail.util.TienUtil;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JPanel;
import javax.swing.ToolTipManager;

/**
 * Biểu đồ so sánh doanh thu nhiều năm (Java2D) với hai chế độ hiển thị:
 *
 * <ul>
 *   <li>So cùng thời điểm qua nhiều năm: các cột năm đặt sát cạnh nhau kèm biến động YoY.
 *   <li>Mùa vụ 12 tháng (T1–T12): các đường năm chồng trên chung trục tháng để đối chiếu trực tiếp.
 * </ul>
 */
public class MultiYearChartPanel extends JPanel {

  public enum Mode {
    YEAR_BARS,
    SEASONAL_LINES
  }

  /** Một cột đại diện cho một năm tại cùng mốc thời điểm (ví dụ Tháng 12 qua 5 năm). */
  public record YearBarPoint(
      int nam,
      String label,
      String tooltipLabel,
      BigDecimal amountVnd,
      BigDecimal phanTramSoNamTruoc,
      boolean noiBat) {}

  /** Một chuỗi đường 12 tháng (chỉ số 0..11 tương ứng T1..T12) của một năm. */
  public record YearSeries(
      int nam,
      Color color,
      BigDecimal[] thang1Den12,
      boolean noiBat) {}

  private static final Locale VI = Locale.of("vi", "VN");
  private static final int AXIS_STEPS = 4;
  private static final int LEFT_MARGIN = 58;
  private static final int RIGHT_MARGIN = 24;
  private static final int TOP_MARGIN_BAR = 44;
  private static final int TOP_MARGIN_LINE = 38;
  private static final int BOTTOM_MARGIN = 36;
  private static final String[] MONTH_LABELS = {
      "T1", "T2", "T3", "T4", "T5", "T6", "T7", "T8", "T9", "T10", "T11", "T12"};

  private Mode mode = Mode.YEAR_BARS;
  private final List<YearBarPoint> barPoints = new ArrayList<>();
  private final List<YearSeries> seasonalSeries = new ArrayList<>();
  private double axisMax = AXIS_STEPS;
  private int hoveredIndex = -1;
  private String emptyText = "Chưa có dữ liệu nhiều năm để so sánh";

  public MultiYearChartPanel() {
    setOpaque(false);
    setPreferredSize(new Dimension(320, 270));
    ToolTipManager.sharedInstance().registerComponent(this);
    addMouseMotionListener(new MouseMotionAdapter() {
      @Override
      public void mouseMoved(MouseEvent e) {
        int next = hitIndex(e.getX(), e.getY());
        if (next != hoveredIndex) {
          hoveredIndex = next;
          repaint();
        }
      }
    });
    addMouseListener(new MouseAdapter() {
      @Override
      public void mouseExited(MouseEvent e) {
        if (hoveredIndex != -1) {
          hoveredIndex = -1;
          repaint();
        }
      }
    });
  }

  public void setEmptyText(String emptyText) {
    this.emptyText = emptyText;
    repaint();
  }

  public void setYearComparison(List<YearBarPoint> points) {
    this.mode = Mode.YEAR_BARS;
    this.barPoints.clear();
    if (points != null) {
      this.barPoints.addAll(points);
    }
    double maxVal = 0;
    for (YearBarPoint p : barPoints) {
      maxVal = Math.max(maxVal, toMillions(p.amountVnd()));
    }
    this.axisMax = BarChartPanel.niceAxisMax(maxVal);
    this.hoveredIndex = -1;
    repaint();
  }

  public void setSeasonalSeries(List<YearSeries> series) {
    this.mode = Mode.SEASONAL_LINES;
    this.seasonalSeries.clear();
    if (series != null) {
      this.seasonalSeries.addAll(series);
    }
    double maxVal = 0;
    for (YearSeries s : seasonalSeries) {
      if (s.thang1Den12() == null) {
        continue;
      }
      for (BigDecimal v : s.thang1Den12()) {
        maxVal = Math.max(maxVal, toMillions(v));
      }
    }
    this.axisMax = BarChartPanel.niceAxisMax(maxVal);
    this.hoveredIndex = -1;
    repaint();
  }

  private int topMargin() {
    return mode == Mode.YEAR_BARS ? TOP_MARGIN_BAR : TOP_MARGIN_LINE;
  }

  private boolean hasAnyPositiveData() {
    if (mode == Mode.YEAR_BARS) {
      for (YearBarPoint p : barPoints) {
        if (p.amountVnd() != null && p.amountVnd().signum() > 0) {
          return true;
        }
      }
      return false;
    }
    for (YearSeries s : seasonalSeries) {
      if (s.thang1Den12() == null) {
        continue;
      }
      for (BigDecimal v : s.thang1Den12()) {
        if (v != null && v.signum() > 0) {
          return true;
        }
      }
    }
    return false;
  }

  private int hitIndex(int mouseX, int mouseY) {
    int chartWidth = getWidth() - LEFT_MARGIN - RIGHT_MARGIN;
    int top = topMargin();
    int bottom = getHeight() - BOTTOM_MARGIN;
    if (chartWidth <= 0 || mouseX < LEFT_MARGIN || mouseX >= LEFT_MARGIN + chartWidth
        || mouseY < top || mouseY > bottom) {
      return -1;
    }
    int count = mode == Mode.YEAR_BARS ? barPoints.size() : (seasonalSeries.isEmpty() ? 0 : 12);
    if (count <= 0) {
      return -1;
    }
    int x = mouseX - LEFT_MARGIN;
    if (mode == Mode.YEAR_BARS) {
      return Math.min(count - 1, (int) ((long) x * count / chartWidth));
    }
    double step = chartWidth / 11.0;
    return Math.max(0, Math.min(11, (int) Math.round(x / step)));
  }

  @Override
  public String getToolTipText(MouseEvent event) {
    if (!hasAnyPositiveData()) {
      return null;
    }
    int index = hitIndex(event.getX(), event.getY());
    if (index < 0) {
      return null;
    }
    if (mode == Mode.YEAR_BARS) {
      YearBarPoint p = barPoints.get(index);
      BigDecimal amt = p.amountVnd() == null ? BigDecimal.ZERO : p.amountVnd();
      if (amt.signum() == 0 && p.phanTramSoNamTruoc() == null) {
        return p.tooltipLabel() + ": 0 VND (chưa phát sinh)";
      }
      StringBuilder sb = new StringBuilder(p.tooltipLabel())
          .append(": ")
          .append(TienUtil.dinhDang(amt));
      if (p.phanTramSoNamTruoc() != null) {
        sb.append(" (")
            .append(formatSignedPercent(p.phanTramSoNamTruoc()))
            .append(" so với ")
            .append(p.nam() - 1)
            .append(")");
      }
      return sb.toString();
    }
    StringBuilder html = new StringBuilder("<html><b>Tháng ")
        .append(index + 1)
        .append(" qua các năm</b>");
    for (int i = seasonalSeries.size() - 1; i >= 0; i--) {
      YearSeries s = seasonalSeries.get(i);
      BigDecimal v = (s.thang1Den12() != null && index < s.thang1Den12().length && s.thang1Den12()[index] != null)
          ? s.thang1Den12()[index] : BigDecimal.ZERO;
      String hex = String.format("#%06X", s.color().getRGB() & 0xFFFFFF);
      html.append("<br><span style='color:").append(hex).append("'>&#9679;</span> ")
          .append(s.noiBat() ? "<b>" : "")
          .append("Năm ").append(s.nam()).append(": ").append(TienUtil.dinhDang(v))
          .append(s.noiBat() ? "</b>" : "");
    }
    html.append("</html>");
    return html.toString();
  }

  @Override
  protected void paintComponent(Graphics g) {
    super.paintComponent(g);
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

    int width = getWidth();
    int height = getHeight();
    if (!hasAnyPositiveData()) {
      g2.setFont(DtaqFonts.BODY_13);
      g2.setColor(DtaqColors.TEXT_MUTED);
      FontMetrics fm = g2.getFontMetrics();
      g2.drawString(emptyText, (width - fm.stringWidth(emptyText)) / 2, height / 2);
      g2.dispose();
      return;
    }

    int top = topMargin();
    int chartHeight = height - top - BOTTOM_MARGIN;
    int chartWidth = width - LEFT_MARGIN - RIGHT_MARGIN;
    if (chartWidth <= 0 || chartHeight <= 0) {
      g2.dispose();
      return;
    }

    g2.setFont(DtaqFonts.HINT);
    g2.setColor(DtaqColors.CHART_AXIS);
    g2.drawString("Triệu ₫", 16, 20);

    // Trục tung + lưới ngang
    for (int i = 0; i <= AXIS_STEPS; i++) {
      double stepVal = (axisMax / AXIS_STEPS) * i;
      int y = top + chartHeight - (int) ((stepVal / axisMax) * chartHeight);
      g2.setColor(DtaqColors.CHART_GRID);
      g2.drawLine(LEFT_MARGIN, y, LEFT_MARGIN + chartWidth, y);
      g2.setFont(DtaqFonts.HINT);
      g2.setColor(DtaqColors.CHART_AXIS);
      String label = formatValue(stepVal);
      g2.drawString(label, LEFT_MARGIN - g2.getFontMetrics().stringWidth(label) - 12, y + 4);
    }

    if (mode == Mode.YEAR_BARS) {
      paintYearBars(g2, top, chartWidth, chartHeight, height);
    } else {
      paintSeasonalLines(g2, top, chartWidth, chartHeight, height, width);
    }

    g2.dispose();
  }

  private void paintYearBars(Graphics2D g2, int top, int chartWidth, int chartHeight, int height) {
    int n = barPoints.size();
    if (n == 0) {
      return;
    }
    double slotWidth = (double) chartWidth / n;
    double barWidth = Math.min(64, Math.max(24, slotWidth * 0.44));

    for (int i = 0; i < n; i++) {
      YearBarPoint pt = barPoints.get(i);
      double slotLeft = LEFT_MARGIN + i * slotWidth;
      double slotCenterX = slotLeft + slotWidth / 2.0;

      if (i == hoveredIndex) {
        g2.setColor(DtaqColors.ROW_HOVER);
        g2.fill(new RoundRectangle2D.Double(slotLeft + 4, top, slotWidth - 8, chartHeight, 8, 8));
      }

      double millions = toMillions(pt.amountVnd());
      int barH = millions > 0 ? Math.max(2, (int) ((millions / axisMax) * chartHeight)) : 0;
      int barY = top + chartHeight - barH;
      double barX = slotCenterX - barWidth / 2.0;

      if (barH > 0) {
        g2.setColor(pt.noiBat() ? DtaqColors.CHART_1 : DtaqColors.BRAND_400);
        g2.fill(new RoundRectangle2D.Double(barX, barY, barWidth, barH, 8, 8));
        int flat = barH / 2;
        g2.fill(new Rectangle2D.Double(barX, barY + barH - flat, barWidth, flat));

        String valStr = formatValue(millions) + " tr";
        g2.setFont(DtaqFonts.NUMERIC_12);
        g2.setColor(DtaqColors.TEXT);
        g2.drawString(valStr, (float) (slotCenterX - g2.getFontMetrics().stringWidth(valStr) / 2.0), barY - 6);

        if (pt.phanTramSoNamTruoc() != null) {
          String deltaStr = formatSignedPercent(pt.phanTramSoNamTruoc());
          g2.setFont(DtaqFonts.HINT);
          int sign = pt.phanTramSoNamTruoc().signum();
          g2.setColor(sign > 0 ? DtaqColors.SUCCESS : sign < 0 ? DtaqColors.DANGER : DtaqColors.TEXT_MUTED);
          g2.drawString(deltaStr,
              (float) (slotCenterX - g2.getFontMetrics().stringWidth(deltaStr) / 2.0),
              barY - 20);
        }
      } else {
        g2.setFont(DtaqFonts.HINT);
        g2.setColor(DtaqColors.TEXT_SUBTLE);
        String zeroStr = "0";
        g2.drawString(zeroStr,
            (float) (slotCenterX - g2.getFontMetrics().stringWidth(zeroStr) / 2.0),
            top + chartHeight - 6);
      }

      g2.setFont(pt.noiBat() ? DtaqFonts.SMALL_BUTTON : DtaqFonts.HINT);
      g2.setColor(pt.noiBat() ? DtaqColors.TEXT : DtaqColors.TEXT_MUTED);
      g2.drawString(pt.label(),
          (float) (slotCenterX - g2.getFontMetrics().stringWidth(pt.label()) / 2.0), height - 12);
    }
  }

  private void paintSeasonalLines(
      Graphics2D g2, int top, int chartWidth, int chartHeight, int height, int width) {
    // Chú giải các năm ở góc trên bên phải
    int legendX = width - RIGHT_MARGIN;
    g2.setFont(DtaqFonts.CAPTION);
    for (int i = seasonalSeries.size() - 1; i >= 0; i--) {
      YearSeries s = seasonalSeries.get(i);
      String txt = String.valueOf(s.nam());
      g2.setFont(s.noiBat() ? DtaqFonts.SMALL_BUTTON : DtaqFonts.CAPTION);
      int txtW = g2.getFontMetrics().stringWidth(txt);
      legendX -= txtW;
      g2.setColor(s.noiBat() ? DtaqColors.TEXT : DtaqColors.TEXT_MUTED);
      g2.drawString(txt, legendX, 20);
      legendX -= 16;
      g2.setColor(s.color());
      g2.fill(new Ellipse2D.Double(legendX, 11, 10, 10));
      legendX -= 14;
    }

    double stepX = chartWidth / 11.0;

    // Đường dóng dọc tại tháng đang rê chuột
    if (hoveredIndex >= 0 && hoveredIndex < 12) {
      double hx = LEFT_MARGIN + hoveredIndex * stepX;
      g2.setColor(DtaqColors.BORDER_STRONG);
      g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[] {4f, 4f}, 0));
      g2.draw(new Line2D.Double(hx, top, hx, top + chartHeight));
    }

    // Nhãn trục X (T1..T12)
    for (int m = 0; m < 12; m++) {
      double x = LEFT_MARGIN + m * stepX;
      g2.setFont(m == hoveredIndex ? DtaqFonts.SMALL_BUTTON : DtaqFonts.HINT);
      g2.setColor(m == hoveredIndex ? DtaqColors.TEXT : DtaqColors.TEXT_MUTED);
      String lbl = MONTH_LABELS[m];
      g2.drawString(lbl, (float) (x - g2.getFontMetrics().stringWidth(lbl) / 2.0), height - 12);
    }

    // Vẽ đường các năm (năm không nổi bật vẽ trước, năm nổi bật vẽ sau để đè lên trên)
    for (int pass = 0; pass < 2; pass++) {
      boolean wantHighlight = (pass == 1);
      for (YearSeries s : seasonalSeries) {
        if (s.noiBat() != wantHighlight || s.thang1Den12() == null) {
          continue;
        }
        Path2D path = new Path2D.Double();
        double[] xs = new double[12];
        double[] ys = new double[12];
        for (int m = 0; m < 12; m++) {
          double val = Math.max(0, toMillions(s.thang1Den12()[m]));
          xs[m] = LEFT_MARGIN + m * stepX;
          ys[m] = top + chartHeight - (val / axisMax) * chartHeight;
          if (m == 0) {
            path.moveTo(xs[m], ys[m]);
          } else {
            path.lineTo(xs[m], ys[m]);
          }
        }
        g2.setColor(s.color());
        g2.setStroke(new BasicStroke(s.noiBat() ? 2.6f : 1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(path);

        for (int m = 0; m < 12; m++) {
          double r = (m == hoveredIndex) ? (s.noiBat() ? 5.0 : 4.2) : (s.noiBat() ? 3.5 : 2.6);
          g2.setColor(DtaqColors.SURFACE);
          g2.fill(new Ellipse2D.Double(xs[m] - r - 1, ys[m] - r - 1, (r + 1) * 2, (r + 1) * 2));
          g2.setColor(s.color());
          g2.fill(new Ellipse2D.Double(xs[m] - r, ys[m] - r, r * 2, r * 2));
        }
      }
    }
  }

  private static double toMillions(BigDecimal amountVnd) {
    if (amountVnd == null || amountVnd.signum() <= 0) {
      return 0;
    }
    return amountVnd.movePointLeft(6).doubleValue();
  }

  private static String formatValue(double v) {
    return v == Math.rint(v) ? String.valueOf((long) v) : String.format(VI, "%.1f", v);
  }

  private static String formatSignedPercent(BigDecimal pct) {
    String raw = pct.abs().stripTrailingZeros().toPlainString().replace('.', ',');
    if (pct.signum() > 0) {
      return "+" + raw + "%";
    }
    if (pct.signum() < 0) {
      return "-" + raw + "%";
    }
    return "0%";
  }
}
