package org.example.binance.model;

/**
 * Trading pair metadata from Binance {@code /api/v3/exchangeInfo}.
 */
public record SymbolInfo(
        String symbol,
        String baseAsset,
        String quoteAsset,
        String status
) {
    public String displayPair() {
        return baseAsset + "/" + quoteAsset;
    }
}
