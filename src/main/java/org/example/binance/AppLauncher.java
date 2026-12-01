package org.example.binance;

import org.example.binance.service.MarketDataService;
import org.example.binance.ui.BinanceTheme;
import org.example.binance.ui.BinanceTrackerFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point for the Binance Chart Tracker desktop application.
 */
public final class AppLauncher {

    private AppLauncher() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            UIManager.put("Panel.background", BinanceTheme.BG_PRIMARY);
            UIManager.put("ScrollPane.background", BinanceTheme.BG_PRIMARY);
        } catch (Exception ignored) {
            // Proceed with default look and feel
        }

        SwingUtilities.invokeLater(() -> {
            MarketDataService service = new MarketDataService();
            BinanceTrackerFrame frame = new BinanceTrackerFrame(service);
            frame.setVisible(true);
        });
    }
}
