package org.example.binance.ui;

import org.example.binance.model.SymbolInfo;
import org.example.binance.service.MarketDataService;
import org.example.binance.service.SymbolValidator;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/**
 * Startup Search screen (#181A20 background, #F0B90B accent) allowing users to type a ticker
 * or trading pair, pick from live Binance symbols, and open the interactive chart.
 */
public class SearchStartPanel extends JPanel {

    private static final List<String> QUICK_PAIRS = List.of(
            "BTCUSDT", "ETHUSDT", "SOLUSDT", "BNBUSDT", "XRPUSDT", "DOGEUSDT"
    );

    private final MarketDataService marketDataService;
    private final Consumer<String> onPairSelected;

    private final JTextField searchField;
    private final JButton searchButton;
    private final DefaultListModel<SymbolInfo> suggestionModel;
    private final JList<SymbolInfo> suggestionList;
    private final JScrollPane suggestionScroll;
    private final JLabel feedbackLabel;

    public SearchStartPanel(MarketDataService marketDataService, Consumer<String> onPairSelected) {
        this.marketDataService = marketDataService;
        this.onPairSelected = onPairSelected;

        setBackground(BinanceTheme.BG_PRIMARY);
        setLayout(new GridBagLayout());

        JPanel card = createCardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setPreferredSize(new Dimension(620, 470));
        card.setMaximumSize(new Dimension(640, 520));

        // Logo + Title row
        JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brandRow.setOpaque(false);
        brandRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        brandRow.add(new BinanceDiamondIcon());

        JLabel titleLabel = new JLabel("Binance Market Tracker");
        titleLabel.setFont(BinanceTheme.FONT_TITLE);
        titleLabel.setForeground(BinanceTheme.TEXT_PRIMARY);
        brandRow.add(titleLabel);

        JLabel subtitleLabel = new JLabel("Введите тикер или торговую пару (например: BTC, BTCUSDT, ETH, SOL)");
        subtitleLabel.setFont(BinanceTheme.FONT_SUBTITLE);
        subtitleLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Search input + #F0B90B Search button
        JPanel searchRow = new JPanel(new BorderLayout(10, 0));
        searchRow.setOpaque(false);
        searchRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        searchRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        searchField = BinanceTheme.createSearchField("Search (e.g. BTC, BTCUSDT, ETH, SOL)...");
        searchField.setName("searchField");
        searchField.addActionListener(e -> submitSearch());

        searchButton = BinanceTheme.createPrimaryButton("Search");
        searchButton.setName("searchButton");
        searchButton.setPreferredSize(new Dimension(112, 42));
        searchButton.addActionListener(e -> submitSearch());

        searchRow.add(searchField, BorderLayout.CENTER);
        searchRow.add(searchButton, BorderLayout.EAST);

        // Feedback / validation label
        feedbackLabel = new JLabel(" ");
        feedbackLabel.setFont(BinanceTheme.FONT_LABEL);
        feedbackLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
        feedbackLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Quick pairs section
        JLabel quickTitle = new JLabel("Популярные пары:");
        quickTitle.setFont(BinanceTheme.FONT_BOLD_SMALL);
        quickTitle.setForeground(BinanceTheme.TEXT_SECONDARY);
        quickTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel quickBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        quickBar.setOpaque(false);
        quickBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        quickBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        for (String pair : QUICK_PAIRS) {
            JButton pill = BinanceTheme.createSecondaryButton(pair);
            pill.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            pill.addActionListener(e -> triggerSymbol(pair));
            quickBar.add(pill);
        }

        // Live Binance pairs list
        JLabel listHeader = new JLabel("Активные пары Binance Spot:");
        listHeader.setFont(BinanceTheme.FONT_BOLD_SMALL);
        listHeader.setForeground(BinanceTheme.TEXT_SECONDARY);
        listHeader.setAlignmentX(Component.LEFT_ALIGNMENT);

        suggestionModel = new DefaultListModel<>();
        suggestionList = new JList<>(suggestionModel);
        suggestionList.setName("suggestionsList");
        suggestionList.setBackground(BinanceTheme.BG_PRIMARY);
        suggestionList.setForeground(BinanceTheme.TEXT_PRIMARY);
        suggestionList.setSelectionBackground(BinanceTheme.BG_ELEVATED);
        suggestionList.setSelectionForeground(BinanceTheme.ACCENT_GOLD);
        suggestionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestionList.setFixedCellHeight(34);
        suggestionList.setCellRenderer(new SymbolCellRenderer());
        suggestionList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                SymbolInfo selected = suggestionList.getSelectedValue();
                if (selected != null && e.getClickCount() >= 1) {
                    triggerSymbol(selected.symbol());
                }
            }
        });

        suggestionScroll = new JScrollPane(suggestionList);
        suggestionScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        suggestionScroll.setBorder(BorderFactory.createLineBorder(BinanceTheme.BORDER_SUBTLE));
        suggestionScroll.getViewport().setBackground(BinanceTheme.BG_PRIMARY);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refreshSuggestions();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refreshSuggestions();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refreshSuggestions();
            }
        });

        card.add(brandRow);
        card.add(Box.createVerticalStrut(8));
        card.add(subtitleLabel);
        card.add(Box.createVerticalStrut(18));
        card.add(searchRow);
        card.add(Box.createVerticalStrut(6));
        card.add(feedbackLabel);
        card.add(Box.createVerticalStrut(10));
        card.add(quickTitle);
        card.add(Box.createVerticalStrut(4));
        card.add(quickBar);
        card.add(Box.createVerticalStrut(10));
        card.add(listHeader);
        card.add(Box.createVerticalStrut(6));
        card.add(suggestionScroll);

        add(card);
        preloadSymbols();
    }

    public void focusSearchField() {
        SwingUtilities.invokeLater(() -> searchField.requestFocusInWindow());
    }

    public void showValidationError(String message) {
        feedbackLabel.setForeground(BinanceTheme.BEAR_RED);
        feedbackLabel.setText(message);
    }

    public void clearFeedback() {
        feedbackLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
        feedbackLabel.setText(" ");
    }

    private void preloadSymbols() {
        feedbackLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
        feedbackLabel.setText("Загрузка списка торговых пар с Binance...");
        marketDataService.loadAvailableSymbolsAsync().whenComplete((symbols, err) ->
                SwingUtilities.invokeLater(() -> {
                    if (err != null) {
                        feedbackLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
                        feedbackLabel.setText("Список автоподсказок недоступен оффлайн — можно ввести пару вручную (например, BTCUSDT).");
                    } else {
                        feedbackLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
                        feedbackLabel.setText("Загружено активных пар Binance: " + symbols.size());
                        refreshSuggestions();
                    }
                })
        );
    }

    private void refreshSuggestions() {
        String query = searchField.getText();
        List<SymbolInfo> matches = marketDataService.filterCachedSymbols(query, 25);
        suggestionModel.clear();
        for (SymbolInfo s : matches) {
            suggestionModel.addElement(s);
        }
    }

    private void submitSearch() {
        String raw = searchField.getText();
        try {
            String normalized = SymbolValidator.normalizeAndValidate(raw);
            clearFeedback();
            triggerSymbol(normalized);
        } catch (IllegalArgumentException ex) {
            showValidationError(ex.getMessage());
        }
    }

    private void triggerSymbol(String symbol) {
        searchField.setText(symbol);
        clearFeedback();
        onPairSelected.accept(symbol);
    }

    private JPanel createCardPanel() {
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(BinanceTheme.BG_SECONDARY);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.setColor(BinanceTheme.BORDER_SUBTLE);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(26, 28, 24, 28));
        return panel;
    }

    private static final class BinanceDiamondIcon extends JComponent {
        private BinanceDiamondIcon() {
            setPreferredSize(new Dimension(28, 28));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BinanceTheme.ACCENT_GOLD);
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            int r = 11;
            int[] xs = {cx, cx + r, cx, cx - r};
            int[] ys = {cy - r, cy, cy + r, cy};
            g2.fillPolygon(xs, ys, 4);
            g2.setColor(BinanceTheme.BG_PRIMARY);
            int ir = 4;
            int[] ixs = {cx, cx + ir, cx, cx - ir};
            int[] iys = {cy - ir, cy, cy + ir, cy};
            g2.fillPolygon(ixs, iys, 4);
            g2.dispose();
        }
    }

    private static final class SymbolCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(
                JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus
        ) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof SymbolInfo info) {
                label.setText("  " + info.symbol() + "   (" + info.displayPair() + ")");
            }
            label.setFont(BinanceTheme.FONT_MONO);
            label.setBackground(isSelected ? BinanceTheme.BG_ELEVATED : BinanceTheme.BG_PRIMARY);
            label.setForeground(isSelected ? BinanceTheme.ACCENT_GOLD : BinanceTheme.TEXT_PRIMARY);
            label.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BinanceTheme.BORDER_SUBTLE));
            return label;
        }
    }
}
