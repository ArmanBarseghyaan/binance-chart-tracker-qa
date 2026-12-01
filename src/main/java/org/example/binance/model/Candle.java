package org.example.binance.model;

/**
 * Single OHLCV candlestick bar returned by Binance {@code /api/v3/klines} or WebSocket kline stream.
 */
public record Candle(
        long openTime,
        double open,
        double high,
        double low,
        double close,
        double volume,
        long closeTime,
        double quoteVolume,
        long tradeCount
) {
    /**
     * @return {@code true} when closing price is greater than or equal to opening price (bullish).
     */
    public boolean isBullish() {
        return close >= open;
    }
}
