package org.example.binance.model;

/**
 * Visualization mode for the price chart canvas.
 */
public enum ChartType {
    CANDLESTICK("Candles"),
    LINE("Line");

    private final String label;

    ChartType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
