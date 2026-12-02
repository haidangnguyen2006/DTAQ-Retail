package com.dtaq.retail.ui.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqLightLaf;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Color;
import java.awt.event.FocusEvent;
import java.awt.image.BufferedImage;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import org.junit.jupiter.api.Test;

class DialogButtonContrastTest {

  @Test
  void swingDefaultButtonUsesDarkTextOnHoverAndKeyboardFocus() throws Exception {
    withDtaqTheme(() -> {
      JButton ok = new JButton("OK");
      JRootPane root = new JRootPane();
      root.getContentPane().add(ok);
      root.setDefaultButton(ok);

      ok.getModel().setRollover(true);
      assertPaintedColors(ok, DtaqColors.TEXT, DtaqColors.PRIMARY_SOFT);

      ok.getModel().setRollover(false);
      ok.putClientProperty(FlatClientProperties.COMPONENT_FOCUS_OWNER,
          (Predicate<JComponent>) component -> true);
      assertPaintedColors(ok, DtaqColors.TEXT, DtaqColors.PRIMARY_SOFT_2);

      ok.getModel().setPressed(true);
      assertPaintedColors(ok, DtaqColors.SURFACE, DtaqColors.PRIMARY_STRONG);
    });
  }

  @Test
  void modalButtonsUseDarkTextAndRestoreTheirPaletteAfterFocusLeaves() throws Exception {
    withDtaqTheme(() -> {
      FocusTestButton confirm = new FocusTestButton("Xác nhận", DtaqButton.Variant.PRIMARY);
      FocusTestButton cancel = new FocusTestButton("Hủy", DtaqButton.Variant.SECONDARY);
      JRootPane root = new JRootPane();
      root.getContentPane().add(confirm);
      root.getContentPane().add(cancel);
      root.setDefaultButton(confirm);
      confirm.useDialogInteractionStyle();
      cancel.useDialogInteractionStyle();

      confirm.getModel().setRollover(true);
      assertPaintedColors(confirm, DtaqColors.TEXT, DtaqColors.PRIMARY_SOFT);
      confirm.getModel().setRollover(false);
      confirm.simulateFocus(true);
      assertPaintedColors(confirm, DtaqColors.TEXT, DtaqColors.PRIMARY_SOFT_2);
      confirm.simulateFocus(false);
      assertPaintedColors(confirm, DtaqColors.SURFACE, DtaqColors.PRIMARY);

      cancel.getModel().setRollover(true);
      assertPaintedColors(cancel, DtaqColors.TEXT, DtaqColors.BG_APP);
      cancel.getModel().setRollover(false);
      cancel.simulateFocus(true);
      assertPaintedColors(cancel, DtaqColors.TEXT, DtaqColors.PRIMARY_SOFT_2);
      cancel.simulateFocus(false);
      assertPaintedColors(cancel, DtaqColors.TEXT, DtaqColors.SURFACE);
    });
  }

  private static void withDtaqTheme(Runnable test) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      LookAndFeel previous = UIManager.getLookAndFeel();
      try {
        assertTrue(DtaqLightLaf.setup());
        test.run();
      } finally {
        try {
          UIManager.setLookAndFeel(previous);
        } catch (UnsupportedLookAndFeelException e) {
          throw new AssertionError(e);
        }
      }
    });
  }

  private static void assertPaintedColors(JButton button, Color foreground, Color background) {
    button.setSize(150, 40);
    BufferedImage image = new BufferedImage(150, 40, BufferedImage.TYPE_INT_ARGB);
    var graphics = image.createGraphics();
    button.paint(graphics);
    graphics.dispose();

    assertEquals(background.getRGB(), image.getRGB(16, 20), button.getText());
    int[] textArea = image.getRGB(30, 10, 90, 20, null, 0, 90);
    assertTrue(java.util.Arrays.stream(textArea).anyMatch(color -> color == foreground.getRGB()),
        "Màu chữ của nút " + button.getText());
  }

  private static final class FocusTestButton extends DtaqButton {
    private boolean focused;

    FocusTestButton(String text, Variant variant) {
      super(text, variant);
    }

    @Override
    public boolean isFocusOwner() {
      return focused;
    }

    void simulateFocus(boolean hasFocus) {
      focused = hasFocus;
      processFocusEvent(new FocusEvent(this, hasFocus ? FocusEvent.FOCUS_GAINED : FocusEvent.FOCUS_LOST));
    }
  }
}
