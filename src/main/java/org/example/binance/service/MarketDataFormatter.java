package org.example.binance.service;

import org.example.binance.model.Timeframe;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formats prices, 24h percentage changes, volumes, and candle timestamps in Binance style.
 */
public final class MarketDataFormatter {

    private static final DecimalFormatSymbols US_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.US);
    private static final DateTimeFormatter INTRADAY_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter CROSS_DAY_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final DateTimeFormatter DAILY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private MarketDataFormatter() {
    }

    public static String formatPrice(double price) {
        if (!Double.isFinite(price)) {
            return "--";
        }
        double abs = Math.abs(price);
        String pattern;
        if (abs >= 1000.0) {
            pattern = "#,##0.00";
        } else if (abs >= 1.0) {
            pattern = "#,##0.00##";
        } else if (abs >= 0.01) {
            pattern = "0.0000";
        } else if (abs > 0.0) {
            pattern = "0.00000000";
        } else {
            pattern = "0.00";
        }
        DecimalFormat df = new DecimalFormat(pattern, US_SYMBOLS);
        return df.format(price);
    }

    public static String formatSignedChange(double priceChange) {
        if (!Double.isFinite(priceChange)) {
            return "--";
        }
        String formatted = formatPrice(Math.abs(priceChange));
        if (priceChange > 0) {
            return "+" + formatted;
        }
        if (priceChange < 0) {
            return "-" + formatted;
        }
        return formatted;
    }

    public static String formatPercent(double percent) {
        if (!Double.isFinite(percent)) {
            return "--";
        }
        DecimalFormat df = new DecimalFormat("0.00", US_SYMBOLS);
        if (percent > 0) {
            return "+" + df.format(percent) + "%";
        }
        if (percent < 0) {
            return "-" + df.format(Math.abs(percent)) + "%";
        }
        return "0.00%";
    }

    public static String formatCompactVolume(double volume) {
        if (!Double.isFinite(volume)) {
            return "--";
        }
        double abs = Math.abs(volume);
        DecimalFormat df = new DecimalFormat("#,##0.00", US_SYMBOLS);
        if (abs >= 1_000_000_000.0) {
            return df.format(volume / 1_000_000_000.0) + "B";
        }
        if (abs >= 1_000_000.0) {
            return df.format(volume / 1_000_000.0) + "M";
        }
        if (abs >= 1_000.0) {
            return df.format(volume / 1_000.0) + "K";
        }
        return df.format(volume);
    }

    public static String formatTimestamp(long epochMillis, Timeframe timeframe, ZoneId zoneId) {
        var zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId);
        return switch (timeframe) {
            case M1, M5, M15 -> INTRADAY_FMT.format(zdt);
            case H1, H4 -> CROSS_DAY_FMT.format(zdt);
            case D1 -> DAILY_FMT.format(zdt);
        };
    }

    public static String formatTooltipTimestamp(long epochMillis, ZoneId zoneId) {
        var zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId);
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(zdt);
    }
}
