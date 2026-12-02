package com.dtaq.retail.ui.component;

import com.dtaq.retail.ui.theme.DtaqColors;
import com.dtaq.retail.ui.theme.DtaqFonts;
import com.dtaq.retail.ui.theme.DtaqIcons;
import com.dtaq.retail.ui.theme.DtaqSpacing;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import net.miginfocom.swing.MigLayout;

/**
 * Hộp thoại modal chuẩn, với lớp làm tối được vẽ trong cửa sổ chính bằng Swing.
 */
public class ModalDialog extends JDialog {

  private static final int CONTENT_PADDING = 24;
  private static final int ACTION_GAP = 8;

  private final JPanel bodyPanel;
  private final JPanel footerPanel;
  private final JPanel contentPanel;
  private final JPanel actionRow;
  private final int preferredWidth;

  public ModalDialog(Frame parent, String titleText, String subtitleText, int width) {
    super(parent, titleText, true);
    preferredWidth = width;
    setUndecorated(true);
    setResizable(false);
    setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
    addWindowListener(new WindowAdapter() {
      @Override
      public void windowClosing(WindowEvent e) {
        requestClose();
      }
    });

    contentPanel = new JPanel(new MigLayout("fill, insets " + CONTENT_PADDING, "[grow]", "[]16[0:pref,grow]20[]"));
    contentPanel.setOpaque(true);
    contentPanel.setBackground(DtaqColors.SURFACE);
    contentPanel.setBorder(BorderFactory.createLineBorder(DtaqColors.BORDER));

    contentPanel.add(buildHeader(titleText, subtitleText), "growx, wrap");

    bodyPanel = new JPanel(new MigLayout("fillx, insets 0", "[grow]", "[]"));
    bodyPanel.setOpaque(false);
    ViewportPanel viewport = new ViewportPanel(bodyPanel);
    viewport.setOpaque(false);
    JScrollPane bodyScroll = new JScrollPane(viewport);
    bodyScroll.setBorder(null);
    bodyScroll.setOpaque(false);
    bodyScroll.getViewport().setOpaque(false);
    bodyScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    contentPanel.add(bodyScroll, "grow, hmin 0, wrap");

    footerPanel = new JPanel(new MigLayout("fillx, insets 0", "[grow]", "[]16[]"));
    footerPanel.setOpaque(false);
    actionRow = new JPanel(new MigLayout("", "[]", "[]"));
    actionRow.setOpaque(false);
    contentPanel.add(footerPanel, "growx");
    setContentPane(contentPanel);

    getRootPane().registerKeyboardAction(
        e -> requestClose(),
        KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
        JComponent.WHEN_IN_FOCUSED_WINDOW);
  }

  private JPanel buildHeader(String titleText, String subtitleText) {
    JPanel header = new JPanel(new MigLayout("fillx, insets 0", "[grow][]", "[]"));
    header.setOpaque(false);

    JPanel titleBlock = new JPanel(new MigLayout("insets 0", "[]", "[]6[]"));
    titleBlock.setOpaque(false);

    JLabel titleLabel = new JLabel(titleText);
    titleLabel.setFont(DtaqFonts.DIALOG_TITLE);
    titleLabel.setForeground(DtaqColors.TEXT);
    titleBlock.add(titleLabel, "wrap");

    if (subtitleText != null && !subtitleText.trim().isEmpty()) {
      JLabel subLabel = new JLabel(subtitleText);
      subLabel.setFont(DtaqFonts.BODY_13);
      subLabel.setForeground(DtaqColors.TEXT_MUTED);
      titleBlock.add(subLabel, "wrap");
    }
    header.add(titleBlock, "align left");

    JButton closeBtn = new JButton(DtaqIcons.icon("x", 20, DtaqColors.TEXT_MUTED));
    closeBtn.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
    closeBtn.setFocusable(false);
    closeBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    closeBtn.setToolTipText("Đóng (Esc)");
    closeBtn.getAccessibleContext().setAccessibleName("Đóng (Esc)");
    closeBtn.addActionListener(e -> requestClose());
    header.add(closeBtn, "align right, top");
    return header;
  }

  /** Yêu cầu đóng hộp thoại bằng nút ×, phím Esc hoặc lệnh đóng cửa sổ của hệ điều hành. */
  protected void requestClose() {
    dispose();
  }

  public JPanel getBody() {
    return bodyPanel;
  }

  public void setActions(JComponent... actions) {
    footerPanel.removeAll();
    footerPanel.add(new JSeparator(), "growx, wrap");
    actionRow.removeAll();
    for (JComponent action : actions) {
      if (action instanceof DtaqButton button) {
        button.useDialogInteractionStyle();
      }
      actionRow.add(action);
    }
    footerPanel.add(actionRow, "growx");
    if (isShowing()) {
      fitToOwner();
    }
    footerPanel.revalidate();
    footerPanel.repaint();
  }

  /** Nút mặc định: được kích hoạt khi nhấn Enter. */
  public void setPrimaryAction(JButton button) {
    getRootPane().setDefaultButton(button);
  }

  @Override
  public void setVisible(boolean visible) {
    if (!visible || isVisible()) {
      super.setVisible(visible);
      return;
    }

    var owner = getOwner();
    fitToOwner();
    OwnerOverlay overlay = owner instanceof RootPaneContainer root && owner.isShowing()
        ? OwnerOverlay.install(root.getLayeredPane()) : null;
    try {
      SwingUtilities.invokeLater(this::focusFirstInput);
      super.setVisible(true);
    } finally {
      if (overlay != null) {
        overlay.release();
      }
    }
  }

  private void fitToOwner() {
    var owner = getOwner();
    var config = owner != null && owner.isShowing()
        ? owner.getGraphicsConfiguration() : getGraphicsConfiguration();
    Rectangle area = config.getBounds();
    Insets screen = Toolkit.getDefaultToolkit().getScreenInsets(config);
    area.setBounds(area.x + screen.left, area.y + screen.top,
        area.width - screen.left - screen.right, area.height - screen.top - screen.bottom);
    if (owner != null && owner.isShowing()) {
      Rectangle visibleOwner = area.intersection(owner.getBounds());
      if (!visibleOwner.isEmpty()) {
        area = visibleOwner;
      }
    }

    int margin = DtaqSpacing.DIALOG_MARGIN;
    int width = Math.min(preferredWidth, Math.max(1, area.width - 2 * margin));
    wrapActions(width);
    contentPanel.setSize(width, contentPanel.getHeight());
    Dimension preferred = contentPanel.getPreferredSize();
    int height = Math.min(preferred.height, Math.max(1, area.height - 2 * margin));
    setBounds(area.x + (area.width - width) / 2, area.y + (area.height - height) / 2, width, height);
  }

  private void wrapActions(int width) {
    Insets border = contentPanel.getInsets();
    int available = width - 2 * CONTENT_PADDING - border.left - border.right;
    int widestAction = 1;
    for (Component action : actionRow.getComponents()) {
      widestAction = Math.max(widestAction, action.getPreferredSize().width + ACTION_GAP);
    }
    int columns = Math.max(1, Math.min(actionRow.getComponentCount(), (available + ACTION_GAP) / widestAction));
    ((MigLayout) actionRow.getLayout()).setLayoutConstraints(
        "insets 0, gap " + ACTION_GAP + ", alignx right, wrap " + columns);
  }

  private void focusFirstInput() {
    Component target = findFirstInput(bodyPanel);
    if (target != null) {
      target.requestFocusInWindow();
    }
  }

  private static Component findFirstInput(Container container) {
    for (Component child : container.getComponents()) {
      if ((child instanceof JTextComponent text && text.isEditable() && text.isEnabled())
          || (child instanceof JComboBox<?> combo && combo.isEnabled())) {
        return child;
      }
      if (child instanceof Container nested) {
        Component found = findFirstInput(nested);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static final class OwnerOverlay extends JComponent {
    private final JLayeredPane host;
    private final ComponentAdapter resizeListener;
    // Hộp thoại lồng nhau dùng cùng một lớp phủ cho tới khi hộp thoại cuối cùng đóng.
    private int users = 1;

    private OwnerOverlay(JLayeredPane host) {
      this.host = host;
      setOpaque(false);
      resizeListener = new ComponentAdapter() {
        @Override
        public void componentResized(ComponentEvent e) {
          fitHost();
        }
      };
      host.add(this, JLayeredPane.DRAG_LAYER);
      host.addComponentListener(resizeListener);
      fitHost();
      host.repaint();
    }

    private static OwnerOverlay install(JLayeredPane host) {
      for (Component component : host.getComponentsInLayer(JLayeredPane.DRAG_LAYER)) {
        if (component instanceof OwnerOverlay overlay) {
          overlay.users++;
          return overlay;
        }
      }
      return new OwnerOverlay(host);
    }

    private void fitHost() {
      setBounds(0, 0, host.getWidth(), host.getHeight());
    }

    private void release() {
      if (--users == 0) {
        host.removeComponentListener(resizeListener);
        host.remove(this);
        host.repaint();
      }
    }

    @Override
    protected void paintComponent(Graphics g) {
      g.setColor(DtaqColors.OVERLAY);
      g.fillRect(0, 0, getWidth(), getHeight());
    }
  }
}
