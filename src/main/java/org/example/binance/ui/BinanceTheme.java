package org.example.binance.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JTextField;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Binance-inspired dark UI palette (#181A20 background, #F0B90B accent) and styled component factories.
 */
public final class BinanceTheme {

    public static final Color BG_PRIMARY = Color.decode("#181A20");
    public static final Color BG_SECONDARY = Color.decode("#1E2329");
    public static final Color BG_ELEVATED = Color.decode("#2B3139");
    public static final Color BG_HOVER = Color.decode("#363D47");
    public static final Color BORDER_SUBTLE = Color.decode("#2B3139");
    public static final Color GRID_LINE = new Color(43, 49, 57, 150);

    public static final Color ACCENT_GOLD = Color.decode("#F0B90B");
    public static final Color ACCENT_GOLD_HOVER = Color.decode("#F8D12F");
    public static final Color ACCENT_GOLD_TEXT = Color.decode("#181A20");

    public static final Color BULL_GREEN = Color.decode("#0ECB81");
    public static final Color BULL_GREEN_ALPHA = new Color(14, 203, 129, 95);
    public static final Color BEAR_RED = Color.decode("#F6465D");
    public static final Color BEAR_RED_ALPHA = new Color(246, 70, 93, 95);

    public static final Color ERROR_BG = new Color(246, 70, 93, 28);
    public static final Color TEXT_PRIMARY = Color.decode("#EAECEF");
    public static final Color TEXT_SECONDARY = Color.decode("#848E9C");

    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 24);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 14);
    public static final Font FONT_PRICE_LARGE = new Font("Segoe UI", Font.BOLD, 24);
    public static final Font FONT_LABEL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_BOLD_SMALL = new Font("Segoe UI", Font.BOLD, 12);
    public static final Font FONT_MONO = new Font("Consolas", Font.PLAIN, 12);
    public static final Font FONT_MONO_BOLD = new Font("Consolas", Font.BOLD, 12);

    private BinanceTheme() {
    }

    public static JButton createPrimaryButton(String text) {
        RoundedButton button = new RoundedButton(text, ACCENT_GOLD, ACCENT_GOLD_HOVER, ACCENT_GOLD_TEXT, 8);
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        return button;
    }

    public static JButton createSecondaryButton(String text) {
        RoundedButton button = new RoundedButton(text, BG_ELEVATED, BG_HOVER, TEXT_PRIMARY, 8);
        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        return button;
    }

    public static JTextField createSearchField(String placeholder) {
        PlaceholderTextField field = new PlaceholderTextField(placeholder);
        field.setBackground(BG_ELEVATED);
        field.setForeground(TEXT_PRIMARY);
        field.setCaretColor(ACCENT_GOLD);
        field.setSelectionColor(new Color(240, 185, 11, 70));
        field.setSelectedTextColor(TEXT_PRIMARY);
        field.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        Border normalBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
        );
        Border focusBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACCENT_GOLD, 1, true),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
        );
        field.setBorder(normalBorder);
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                field.setBorder(focusBorder);
            }

            @Override
            public void focusLost(FocusEvent e) {
                field.setBorder(normalBorder);
            }
        });
        return field;
    }

    private static final class RoundedButton extends JButton {
        private final Color normalBg;
        private final Color hoverBg;
        private final int radius;
        private boolean hovered = false;

        private RoundedButton(String text, Color normalBg, Color hoverBg, Color fg, int radius) {
            super(text);
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            this.radius = radius;
            setForeground(fg);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = !isEnabled()
                    ? BG_ELEVATED
                    : (hovered ? hoverBg : normalBg);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class PlaceholderTextField extends JTextField {
        private final String placeholder;

        private PlaceholderTextField(String placeholder) {
            this.placeholder = placeholder;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && placeholder != null) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(TEXT_SECONDARY);
                g2.setFont(getFont());
                int y = (getHeight() + g2.getFontMetrics().getAscent() - g2.getFontMetrics().getDescent()) / 2;
                g2.drawString(placeholder, getInsets().left, y);
                g2.dispose();
            }
        }
    }
}
