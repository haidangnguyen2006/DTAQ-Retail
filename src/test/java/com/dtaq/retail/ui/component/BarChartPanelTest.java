package com.dtaq.retail.ui.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.ui.component.BarChartPanel.BarPoint;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class BarChartPanelTest {

  @Test
  void paintsValuesForThirtyColumnsButHidesThemForThirtyOne() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      BarChartPanel chart = new BarChartPanel();
      chart.setSize(1800, 240);
      BarPoint point = new BarPoint("01/12", 100);

      chart.setData(Collections.nCopies(30, point));
      assertTrue(hasValueLabelInk(chart));

      chart.setData(Collections.nCopies(31, point));
      assertFalse(hasValueLabelInk(chart));
    });
  }

  @Test
  void hoverReportsExactAmountForDenseColumnsIncludingZeroAndSurvivesResize() throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      BarChartPanel chart = new BarChartPanel();
      chart.setSize(480, 240);
      List<BarPoint> points = IntStream.range(0, 350)
          .mapToObj(i -> BarPoint.fromVnd("Ngày " + i, "Kỳ " + i, BigDecimal.valueOf(i * 123_457L)))
          .toList();
      chart.setData(points);

      assertEquals("Kỳ 0: 0 VND", tooltipAt(chart, 56, 130));
      assertEquals("Kỳ 349: 43.086.493 VND", tooltipAt(chart, 455, 130));
      assertNull(tooltipAt(chart, 456, 130));
      assertNull(tooltipAt(chart, 56, 220));

      chart.setSize(880, 240);
      assertEquals("Kỳ 349: 43.086.493 VND", tooltipAt(chart, 855, 130));
      chart.setData(List.of());
      assertNull(tooltipAt(chart, 855, 130));
    });
  }

  private static boolean hasValueLabelInk(BarChartPanel chart) {
    BufferedImage image = new BufferedImage(chart.getWidth(), chart.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      graphics.setColor(Color.WHITE);
      graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
      chart.paint(graphics);
    } finally {
      graphics.dispose();
    }
    // Với giá trị bằng đỉnh trục, nhãn số nằm phía trên vùng vẽ và bên phải nhãn đơn vị.
    for (int y = 6; y < 28; y++) {
      for (int x = 80; x < image.getWidth() - 24; x++) {
        if (image.getRGB(x, y) != Color.WHITE.getRGB()) {
          return true;
        }
      }
    }
    return false;
  }

  private static String tooltipAt(BarChartPanel chart, int x, int y) {
    MouseEvent event = new MouseEvent(chart, MouseEvent.MOUSE_MOVED, 0, 0, x, y, 0, false);
    return chart.getToolTipText(event);
  }
}
