package org.example.binance.service;

import org.example.binance.client.BinanceRestClient;
import org.example.binance.client.BinanceWebSocketClient;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Properties;

/**
 * Loads application configuration from {@code application.properties} with safe defaults.
 */
public record AppConfig(
        String apiBaseUrl,
        String wsBaseUrl,
        Duration httpTimeout,
        int candleLimit,
        int pollingIntervalSeconds
) {
    public static AppConfig load() {
        Properties props = new Properties();
        try (InputStream is = AppConfig.class.getResourceAsStream("/application.properties")) {
            if (is != null) {
                props.load(is);
            }
        } catch (IOException ignored) {
            // Fall back to defaults below
        }

        String apiBase = props.getProperty("binance.api.base-url", BinanceRestClient.DEFAULT_BASE_URL).trim();
        String wsBase = props.getProperty("binance.ws.base-url", BinanceWebSocketClient.DEFAULT_WS_BASE_URL).trim();
        int timeoutSec = parsePositiveInt(props.getProperty("binance.http.timeout-seconds"), 10);
        int limit = parsePositiveInt(props.getProperty("binance.chart.candle-limit"), 120);
        int pollSec = parsePositiveInt(props.getProperty("binance.chart.polling-interval-seconds"), 3);

        return new AppConfig(apiBase, wsBase, Duration.ofSeconds(timeoutSec), limit, pollSec);
    }

    private static int parsePositiveInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
