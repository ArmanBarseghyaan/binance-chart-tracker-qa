package org.example.binance.model;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

/**
 * Supported Binance candlestick intervals displayed in the chart toolbar.
 */
public enum Timeframe {
    M1("1m", "1m", Duration.ofMinutes(1)),
    M5("5m", "5m", Duration.ofMinutes(5)),
    M15("15m", "15m", Duration.ofMinutes(15)),
    H1("1h", "1h", Duration.ofHours(1)),
    H4("4h", "4h", Duration.ofHours(4)),
    D1("1d", "1d", Duration.ofDays(1));

    private final String label;
    private final String apiValue;
    private final Duration duration;

    Timeframe(String label, String apiValue, Duration duration) {
        this.label = label;
        this.apiValue = apiValue;
        this.duration = duration;
    }

    public String getLabel() {
        return label;
    }

    public String getApiValue() {
        return apiValue;
    }

    public Duration getDuration() {
        return duration;
    }

    /**
     * Resolves a {@link Timeframe} by its Binance API interval string (e.g. "1m", "1h").
     */
    public static Optional<Timeframe> fromApiValue(String value) {
        if (value == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(tf -> tf.apiValue.equalsIgnoreCase(value.trim()))
                .findFirst();
    }
}
