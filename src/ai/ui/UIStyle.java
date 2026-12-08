package ai.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;

// Dark styling shared by the game buttons and difficulty selector.
final class UIStyle {
    private UIStyle() { }

    private static final Color BG = new Color(29, 36, 49);
    private static final Color TEXT = new Color(228, 232, 240);
    private static final Color LOCKED = new Color(181, 191, 207);

    static void styleDifficulty(JComboBox<?> box) {
        box.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                DarkButton arrow = new DarkButton("▾", DarkButton.Style.NORMAL);
                arrow.setBorder(new EmptyBorder(2, 5, 2, 5));
                return arrow;
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean focused) {
                g.setColor(BG);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override
            public void paintCurrentValue(Graphics g, Rectangle bounds, boolean focused) {
                // Paint the text directly; Swing's disabled renderer can turn white.
                paintCurrentValueBackground(g, bounds, focused);
                g.setFont(box.getFont());
                g.setColor(box.isEnabled() ? TEXT : LOCKED);
                FontMetrics fm = g.getFontMetrics();
                int y = bounds.y + (bounds.height - fm.getHeight()) / 2 + fm.getAscent();
                Object value = box.getSelectedItem();
                if (value != null) {
                    g.drawString(value.toString(), bounds.x + 8, y);
                }
            }
        });
        box.setBackground(BG);
        box.setForeground(TEXT);
        box.setOpaque(true);
        box.setPreferredSize(new Dimension(106, 30));
        box.setFocusable(false);
        box.setFont(box.getFont().deriveFont(Font.BOLD, 12f));
        box.setBorder(BorderFactory.createLineBorder(new Color(69, 82, 103)));
        box.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                                                          int index, boolean selected, boolean focused) {
                JLabel item = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
                list.setBackground(BG);
                item.setOpaque(true);
                item.setBackground(selected && index >= 0 ? new Color(45, 91, 143) : BG);
                item.setForeground(TEXT);
                item.setBorder(new EmptyBorder(5, 8, 5, 8));
                return item;
            }
        });
    }

    // Button that paints its own dark surface so Windows look-and-feel cannot turn it white.
    static final class DarkButton extends JButton {
        enum Style { NORMAL, PRIMARY, DANGER }

        private final Style style;

        DarkButton(String text, Style style) {
            super(text);
            this.style = style;
            // Keep buttons from capturing Space; the game maps Space to Hold.
            setFocusable(false);
            setRequestFocusEnabled(false);
            setForeground(new Color(232, 236, 244));
            setFont(getFont().deriveFont(Font.BOLD, 12f));
            setFocusPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setBorder(new EmptyBorder(9, 12, 9, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color fill;
            Color border;
            if (!isEnabled()) {
                fill = new Color(30, 36, 47);
                border = new Color(48, 57, 71);
            } else {
                fill = switch (style) {
                    case PRIMARY -> new Color(40, 101, 183);
                    case DANGER -> new Color(142, 54, 63);
                    case NORMAL -> new Color(37, 45, 59);
                };
                border = switch (style) {
                    case PRIMARY -> new Color(77, 143, 232);
                    case DANGER -> new Color(201, 81, 92);
                    case NORMAL -> new Color(71, 83, 103);
                };
                if (isSelected()) {
                    fill = new Color(40, 101, 183);
                    border = new Color(107, 170, 250);
                }
                if (getModel().isPressed()) fill = fill.darker();
                else if (getModel().isRollover()) fill = fill.brighter();
            }

            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.setColor(border);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            g2.dispose();

            Color old = getForeground();
            if (!isEnabled()) setForeground(new Color(103, 112, 128));
            super.paintComponent(g);
            setForeground(old);
        }
    }
}
