package org.example.binance.model;

/**
 * 24-hour rolling market statistics from Binance {@code /api/v3/ticker/24hr} or WebSocket {@code @ticker}.
 */
public record Ticker24hr(
        String symbol,
        double priceChange,
        double priceChangePercent,
        double weightedAvgPrice,
        double prevClosePrice,
        double lastPrice,
        double openPrice,
        double highPrice,
        double lowPrice,
        double volume,
        double quoteVolume,
        long openTime,
        long closeTime,
        long tradeCount
) {
    /**
     * @return {@code true} if 24h percentage change is zero or positive.
     */
    public boolean isPositiveOrZero() {
        return priceChangePercent >= 0.0;
    }
}
