package org.example.binance.ui;

import org.example.binance.service.MarketDataService;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Top-level application frame managing the Search start screen and Live Chart screen.
 */
public class BinanceTrackerFrame extends JFrame {

    private static final String CARD_SEARCH = "SEARCH";
    private static final String CARD_CHART = "CHART";

    private final MarketDataService marketDataService;
    private final CardLayout cardLayout;
    private final JPanel cardContainer;
    private final SearchStartPanel searchStartPanel;
    private final MarketChartPanel marketChartPanel;

    public BinanceTrackerFrame(MarketDataService marketDataService) {
        super("Binance Chart Tracker");
        this.marketDataService = marketDataService;

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(960, 640));
        setSize(new Dimension(1280, 820));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BinanceTheme.BG_PRIMARY);

        cardLayout = new CardLayout();
        cardContainer = new JPanel(cardLayout);
        cardContainer.setBackground(BinanceTheme.BG_PRIMARY);

        marketChartPanel = new MarketChartPanel(marketDataService, this::showSearchScreen);
        searchStartPanel = new SearchStartPanel(marketDataService, this::openChartForSymbol);

        cardContainer.add(searchStartPanel, CARD_SEARCH);
        cardContainer.add(marketChartPanel, CARD_CHART);
        setContentPane(cardContainer);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                marketDataService.close();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                marketDataService.close();
            }
        });

        showSearchScreen();
    }

    public void showSearchScreen() {
        cardLayout.show(cardContainer, CARD_SEARCH);
        searchStartPanel.focusSearchField();
    }

    public void openChartForSymbol(String rawInput) {
        cardLayout.show(cardContainer, CARD_CHART);
        marketChartPanel.loadSymbol(rawInput);
    }
}
