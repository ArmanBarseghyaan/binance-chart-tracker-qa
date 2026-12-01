package org.example.binance.model;

import java.time.Instant;
import java.util.List;

/**
 * Combined market state for a symbol and timeframe fetched from Binance.
 */
public record MarketSnapshot(
        String symbol,
        Timeframe timeframe,
        Ticker24hr ticker,
        List<Candle> candles,
        Instant fetchedAt
) {
    public MarketSnapshot {
        candles = candles == null ? List.of() : List.copyOf(candles);
    }
}
