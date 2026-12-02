package com.dtaq.retail.ui.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.ui.component.MultiYearChartPanel.YearBarPoint;
import com.dtaq.retail.ui.component.MultiYearChartPanel.YearSeries;
import com.dtaq.retail.ui.theme.DtaqColors;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class MultiYearChartPanelTest {

  @Test
  void rendersYearBarsAndReportsTooltipsWithYoYDelta() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      MultiYearChartPanel chart = new MultiYearChartPanel();
      chart.setSize(680, 270);
      chart.setYearComparison(List.of(
          new YearBarPoint(2022, "T12/2022", "Tháng 12/2022", BigDecimal.ZERO, null, false),
          new YearBarPoint(2023, "T12/2023", "Tháng 12/2023", new BigDecimal("80000000"), null, false),
          new YearBarPoint(2024, "T12/2024", "Tháng 12/2024", new BigDecimal("100000000"), new BigDecimal("25.0"), false),
          new YearBarPoint(2025, "T12/2025", "Tháng 12/2025", new BigDecimal("90000000"), new BigDecimal("-10.0"), false),
          new YearBarPoint(2026, "T12/2026", "Tháng 12/2026", new BigDecimal("117000000"), new BigDecimal("30.0"), true)));

      paintToImage(chart);

      assertEquals("Tháng 12/2022: 0 VND (chưa phát sinh)", tooltipAt(chart, 80, 140));
      assertEquals("Tháng 12/2026: 117.000.000 VND (+30% so với 2025)", tooltipAt(chart, 620, 140));
      assertNull(tooltipAt(chart, 10, 140));
    });
  }

  @Test
  void rendersSeasonalLinesAndReportsMultiYearTooltipForMonth() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      MultiYearChartPanel chart = new MultiYearChartPanel();
      chart.setSize(680, 270);
      BigDecimal[] y2025 = new BigDecimal[12];
      BigDecimal[] y2026 = new BigDecimal[12];
      Arrays.fill(y2025, BigDecimal.ZERO);
      Arrays.fill(y2026, BigDecimal.ZERO);
      y2025[11] = new BigDecimal("95000000");
      y2026[11] = new BigDecimal("125000000");

      chart.setSeasonalSeries(List.of(
          new YearSeries(2025, DtaqColors.CHART_2, y2025, false),
          new YearSeries(2026, DtaqColors.CHART_1, y2026, true)));

      paintToImage(chart);

      String tipDec = tooltipAt(chart, 650, 140);
      assertNotNull(tipDec);
      assertTrue(tipDec.contains("Tháng 12"));
      assertTrue(tipDec.contains("125.000.000 VND"));
      assertTrue(tipDec.contains("95.000.000 VND"));
      assertNull(tooltipAt(chart, 650, 10));
    });
  }

  private static void paintToImage(MultiYearChartPanel chart) {
    BufferedImage image = new BufferedImage(chart.getWidth(), chart.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      graphics.setColor(Color.WHITE);
      graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
      chart.paint(graphics);
    } finally {
      graphics.dispose();
    }
  }

  private static String tooltipAt(MultiYearChartPanel chart, int x, int y) {
    MouseEvent event = new MouseEvent(chart, MouseEvent.MOUSE_MOVED, 0, 0, x, y, 0, false);
    return chart.getToolTipText(event);
  }
}
