package org.example.binance.ui;

import org.example.binance.model.Candle;
import org.example.binance.model.ChartType;
import org.example.binance.model.MarketSnapshot;
import org.example.binance.model.Ticker24hr;
import org.example.binance.model.Timeframe;
import org.example.binance.service.MarketDataFormatter;
import org.example.binance.service.MarketDataService;
import org.example.binance.service.SymbolValidator;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.EnumMap;
import java.util.Map;

/**
 * Main Binance-inspired market chart screen displaying live price, 24h statistics,
 * timeframe controls, chart mode switch, interactive canvas, and resilient error handling.
 */
public class MarketChartPanel extends JPanel implements MarketDataService.MarketUpdateListener {

    private final MarketDataService marketDataService;
    private final Runnable onBackToSearch;

    private final JTextField topSearchField;
    private final JLabel statusBadge;
    private final JLabel symbolTitleLabel;
    private final JLabel lastPriceLabel;
    private final JLabel change24hValueLabel;
    private final JLabel high24hValueLabel;
    private final JLabel low24hValueLabel;
    private final JLabel volume24hValueLabel;

    private final JPanel errorBanner;
    private final JLabel errorMessageLabel;
    private final CandlestickChartCanvas chartCanvas;

    private final Map<Timeframe, JButton> timeframeButtons = new EnumMap<>(Timeframe.class);
    private final JButton candlesBtn;
    private final JButton lineBtn;

    private Timeframe currentTimeframe = Timeframe.M1;
    private ChartType currentChartType = ChartType.CANDLESTICK;
    private double previousPrice = Double.NaN;

    public MarketChartPanel(MarketDataService marketDataService, Runnable onBackToSearch) {
        this.marketDataService = marketDataService;
        this.onBackToSearch = onBackToSearch;

        setBackground(BinanceTheme.BG_PRIMARY);
        setLayout(new BorderLayout());
        this.chartCanvas = new CandlestickChartCanvas();

        // 1. Top Navigation + Search Bar
        JPanel topNav = new JPanel(new BorderLayout(12, 0));
        topNav.setBackground(BinanceTheme.BG_SECONDARY);
        topNav.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BinanceTheme.BORDER_SUBTLE),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)
        ));

        JButton backButton = BinanceTheme.createSecondaryButton("← Search");
        backButton.addActionListener(e -> {
            marketDataService.unsubscribe();
            onBackToSearch.run();
        });

        JPanel searchCenter = new JPanel(new BorderLayout(8, 0));
        searchCenter.setOpaque(false);
        topSearchField = BinanceTheme.createSearchField("Switch pair (e.g. ETHUSDT, SOL, BTC)...");
        topSearchField.setPreferredSize(new Dimension(320, 36));
        topSearchField.addActionListener(e -> submitInlineSearch());

        JButton goButton = BinanceTheme.createPrimaryButton("Search");
        goButton.setPreferredSize(new Dimension(96, 36));
        goButton.addActionListener(e -> submitInlineSearch());

        searchCenter.add(topSearchField, BorderLayout.CENTER);
        searchCenter.add(goButton, BorderLayout.EAST);

        statusBadge = new JLabel("Connecting...");
        statusBadge.setFont(BinanceTheme.FONT_BOLD_SMALL);
        statusBadge.setForeground(BinanceTheme.ACCENT_GOLD);
        statusBadge.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BinanceTheme.BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)
        ));

        JPanel leftNav = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftNav.setOpaque(false);
        leftNav.add(backButton);
        leftNav.add(searchCenter);

        topNav.add(leftNav, BorderLayout.WEST);
        topNav.add(statusBadge, BorderLayout.EAST);

        // 2. Ticker Stats Header + Toolbar + Error Banner
        JPanel headerStack = new JPanel();
        headerStack.setBackground(BinanceTheme.BG_PRIMARY);
        headerStack.setLayout(new BoxLayout(headerStack, BoxLayout.Y_AXIS));
        headerStack.add(topNav);

        // Ticker Stats Strip
        JPanel statsStrip = new JPanel(new FlowLayout(FlowLayout.LEFT, 24, 10));
        statsStrip.setBackground(BinanceTheme.BG_PRIMARY);
        statsStrip.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BinanceTheme.BORDER_SUBTLE));

        symbolTitleLabel = new JLabel("BTCUSDT");
        symbolTitleLabel.setFont(new java.awt.Font("Segoe UI", java.awt.Font.BOLD, 20));
        symbolTitleLabel.setForeground(BinanceTheme.TEXT_PRIMARY);

        lastPriceLabel = new JLabel("--");
        lastPriceLabel.setFont(BinanceTheme.FONT_PRICE_LARGE);
        lastPriceLabel.setForeground(BinanceTheme.TEXT_PRIMARY);

        change24hValueLabel = new JLabel("--");
        high24hValueLabel = new JLabel("--");
        low24hValueLabel = new JLabel("--");
        volume24hValueLabel = new JLabel("--");

        statsStrip.add(symbolTitleLabel);
        statsStrip.add(lastPriceLabel);
        statsStrip.add(createStatBlock("24h Change", change24hValueLabel));
        statsStrip.add(createStatBlock("24h High", high24hValueLabel));
        statsStrip.add(createStatBlock("24h Low", low24hValueLabel));
        statsStrip.add(createStatBlock("24h Volume", volume24hValueLabel));

        headerStack.add(statsStrip);

        // Timeframe & Chart Mode Toolbar
        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setBackground(BinanceTheme.BG_PRIMARY);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BinanceTheme.BORDER_SUBTLE),
                BorderFactory.createEmptyBorder(6, 16, 6, 16)
        ));

        JPanel tfPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        tfPanel.setOpaque(false);
        JLabel tfTitle = new JLabel("Timeframe:");
        tfTitle.setFont(BinanceTheme.FONT_LABEL);
        tfTitle.setForeground(BinanceTheme.TEXT_SECONDARY);
        tfPanel.add(tfTitle);

        for (Timeframe tf : Timeframe.values()) {
            JButton btn = createTimeframeButton(tf);
            timeframeButtons.put(tf, btn);
            tfPanel.add(btn);
        }

        JPanel rightTools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightTools.setOpaque(false);

        candlesBtn = createModeButton("Candles", ChartType.CANDLESTICK);
        lineBtn = createModeButton("Line", ChartType.LINE);
        JButton resetZoomBtn = BinanceTheme.createSecondaryButton("Reset View");
        resetZoomBtn.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        resetZoomBtn.addActionListener(e -> chartCanvas.resetView());

        JButton refreshBtn = BinanceTheme.createSecondaryButton("Refresh");
        refreshBtn.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        refreshBtn.addActionListener(e -> marketDataService.refreshNow());

        rightTools.add(candlesBtn);
        rightTools.add(lineBtn);
        rightTools.add(resetZoomBtn);
        rightTools.add(refreshBtn);

        toolbar.add(tfPanel, BorderLayout.WEST);
        toolbar.add(rightTools, BorderLayout.EAST);
        headerStack.add(toolbar);

        // Non-blocking Error / Retry Banner
        errorBanner = new JPanel(new BorderLayout(12, 0));
        errorBanner.setBackground(BinanceTheme.ERROR_BG);
        errorBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BinanceTheme.BEAR_RED),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)
        ));
        errorMessageLabel = new JLabel();
        errorMessageLabel.setFont(BinanceTheme.FONT_BOLD_SMALL);
        errorMessageLabel.setForeground(BinanceTheme.BEAR_RED);

        JButton retryBtn = BinanceTheme.createPrimaryButton("Повторить");
        retryBtn.setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 14));
        retryBtn.addActionListener(e -> {
            hideErrorBanner();
            marketDataService.refreshNow();
        });

        errorBanner.add(errorMessageLabel, BorderLayout.CENTER);
        errorBanner.add(retryBtn, BorderLayout.EAST);
        errorBanner.setVisible(false);
        headerStack.add(errorBanner);

        add(headerStack, BorderLayout.NORTH);
        add(chartCanvas, BorderLayout.CENTER);

        updateTimeframeButtonStyles();
        updateModeButtonStyles();
    }

    public void loadSymbol(String rawInput) {
        hideErrorBanner();
        previousPrice = Double.NaN;
        try {
            String normalized = SymbolValidator.normalizeAndValidate(rawInput);
            topSearchField.setText(normalized);
            symbolTitleLabel.setText(normalized);
            lastPriceLabel.setText("Loading...");
            lastPriceLabel.setForeground(BinanceTheme.TEXT_SECONDARY);
            change24hValueLabel.setText("--");
            high24hValueLabel.setText("--");
            low24hValueLabel.setText("--");
            volume24hValueLabel.setText("--");
            chartCanvas.setChartData(null, currentTimeframe);
            chartCanvas.setEmptyStateMessage("Загрузка данных с Binance для " + normalized + "...");
            marketDataService.subscribe(normalized, currentTimeframe, this);
        } catch (IllegalArgumentException ex) {
            showErrorBanner(ex.getMessage());
        }
    }

    private void submitInlineSearch() {
        loadSymbol(topSearchField.getText());
    }

    private JPanel createStatBlock(String label, JLabel valueLabel) {
        JPanel block = new JPanel();
        block.setOpaque(false);
        block.setLayout(new BoxLayout(block, BoxLayout.Y_AXIS));

        JLabel title = new JLabel(label);
        title.setFont(BinanceTheme.FONT_LABEL);
        title.setForeground(BinanceTheme.TEXT_SECONDARY);

        valueLabel.setFont(BinanceTheme.FONT_MONO_BOLD);
        valueLabel.setForeground(BinanceTheme.TEXT_PRIMARY);

        block.add(title);
        block.add(Box.createVerticalStrut(2));
        block.add(valueLabel);
        return block;
    }

    private JButton createTimeframeButton(Timeframe tf) {
        JButton btn = new JButton(tf.getLabel());
        btn.setFocusPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(true);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setFont(BinanceTheme.FONT_BOLD_SMALL);
        btn.addActionListener(e -> {
            if (currentTimeframe != tf) {
                currentTimeframe = tf;
                updateTimeframeButtonStyles();
                hideErrorBanner();
                marketDataService.changeTimeframe(tf);
            }
        });
        return btn;
    }

    private JButton createModeButton(String label, ChartType mode) {
        JButton btn = new JButton(label);
        btn.setFocusPainted(false);
        btn.setContentAreaFilled(false);
        btn.setOpaque(true);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setFont(BinanceTheme.FONT_BOLD_SMALL);
        btn.addActionListener(e -> {
            currentChartType = mode;
            updateModeButtonStyles();
            chartCanvas.setChartType(mode);
        });
        return btn;
    }

    private void updateTimeframeButtonStyles() {
        for (Map.Entry<Timeframe, JButton> entry : timeframeButtons.entrySet()) {
            boolean active = entry.getKey() == currentTimeframe;
            JButton btn = entry.getValue();
            btn.setBackground(active ? BinanceTheme.BG_ELEVATED : BinanceTheme.BG_PRIMARY);
            btn.setForeground(active ? BinanceTheme.ACCENT_GOLD : BinanceTheme.TEXT_SECONDARY);
            btn.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, active ? 2 : 0, 0, BinanceTheme.ACCENT_GOLD),
                    BorderFactory.createEmptyBorder(5, 10, active ? 3 : 5, 10)
            ));
        }
    }

    private void updateModeButtonStyles() {
        styleToggle(candlesBtn, currentChartType == ChartType.CANDLESTICK);
        styleToggle(lineBtn, currentChartType == ChartType.LINE);
    }

    private static void styleToggle(JButton btn, boolean active) {
        btn.setBackground(active ? BinanceTheme.ACCENT_GOLD : BinanceTheme.BG_ELEVATED);
        btn.setForeground(active ? BinanceTheme.ACCENT_GOLD_TEXT : BinanceTheme.TEXT_SECONDARY);
        btn.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
    }

    private void applyTickerToHeader(Ticker24hr ticker) {
        symbolTitleLabel.setText(ticker.symbol());
        double price = ticker.lastPrice();
        lastPriceLabel.setText(MarketDataFormatter.formatPrice(price));

        Color priceColor;
        if (Double.isFinite(previousPrice)) {
            if (price > previousPrice) {
                priceColor = BinanceTheme.BULL_GREEN;
            } else if (price < previousPrice) {
                priceColor = BinanceTheme.BEAR_RED;
            } else {
                priceColor = ticker.isPositiveOrZero() ? BinanceTheme.BULL_GREEN : BinanceTheme.BEAR_RED;
            }
        } else {
            priceColor = ticker.isPositiveOrZero() ? BinanceTheme.BULL_GREEN : BinanceTheme.BEAR_RED;
        }
        previousPrice = price;
        lastPriceLabel.setForeground(priceColor);

        String changeText = MarketDataFormatter.formatSignedChange(ticker.priceChange())
                + "  " + MarketDataFormatter.formatPercent(ticker.priceChangePercent());
        change24hValueLabel.setText(changeText);
        change24hValueLabel.setForeground(
                ticker.isPositiveOrZero() ? BinanceTheme.BULL_GREEN : BinanceTheme.BEAR_RED
        );

        high24hValueLabel.setText(MarketDataFormatter.formatPrice(ticker.highPrice()));
        low24hValueLabel.setText(MarketDataFormatter.formatPrice(ticker.lowPrice()));
        volume24hValueLabel.setText(
                MarketDataFormatter.formatCompactVolume(ticker.volume())
                        + " / $" + MarketDataFormatter.formatCompactVolume(ticker.quoteVolume())
        );
    }

    private void showErrorBanner(String message) {
        errorMessageLabel.setText(message);
        errorBanner.setVisible(true);
        revalidate();
        repaint();
    }

    private void hideErrorBanner() {
        errorBanner.setVisible(false);
        revalidate();
        repaint();
    }

    @Override
    public void onSnapshotLoaded(MarketSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> {
            hideErrorBanner();
            applyTickerToHeader(snapshot.ticker());
            chartCanvas.setChartData(snapshot.candles(), snapshot.timeframe());
            chartCanvas.updateLivePrice(snapshot.ticker().lastPrice());
        });
    }

    @Override
    public void onLiveCandle(Candle candle) {
        SwingUtilities.invokeLater(() -> chartCanvas.upsertLiveCandle(candle));
    }

    @Override
    public void onLiveTicker(Ticker24hr ticker) {
        SwingUtilities.invokeLater(() -> {
            hideErrorBanner();
            applyTickerToHeader(ticker);
            chartCanvas.updateLivePrice(ticker.lastPrice());
        });
    }

    @Override
    public void onConnectionModeChanged(MarketDataService.ConnectionMode mode) {
        SwingUtilities.invokeLater(() -> {
            statusBadge.setText("● " + mode.getLabel());
            Color badgeColor = switch (mode) {
                case LIVE_WS, LIVE_REST -> BinanceTheme.BULL_GREEN;
                case CONNECTING -> BinanceTheme.ACCENT_GOLD;
                case ERROR -> BinanceTheme.BEAR_RED;
            };
            statusBadge.setForeground(badgeColor);
        });
    }

    @Override
    public void onError(String userMessage, Throwable cause) {
        SwingUtilities.invokeLater(() -> {
            showErrorBanner(userMessage);
            chartCanvas.setEmptyStateMessage(userMessage);
        });
    }
}
