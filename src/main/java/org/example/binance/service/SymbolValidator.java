package org.example.binance.service;

import org.example.binance.model.SymbolInfo;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validates, normalizes, and filters user-entered cryptocurrency tickers and trading pairs.
 */
public final class SymbolValidator {

    private static final Pattern ALPHANUMERIC_PATTERN = Pattern.compile("^[A-Z0-9]{2,20}$");
    private static final List<String> KNOWN_QUOTES = List.of(
            "USDT", "FDUSD", "USDC", "BUSD", "TUSD", "BTC", "ETH", "BNB", "EUR", "TRY"
    );

    private SymbolValidator() {
    }

    /**
     * Cleans raw input by trimming whitespace, removing {@code /}, {@code -}, and spaces,
     * and uppercasing using {@link Locale#ROOT}.
     */
    public static String cleanRawInput(String rawInput) {
        if (rawInput == null) {
            return "";
        }
        return rawInput.trim()
                .replace("/", "")
                .replace("-", "")
                .replace(" ", "")
                .toUpperCase(Locale.ROOT);
    }

    /**
     * Validates and normalizes user input into a Binance trading pair symbol.
     * Examples: {@code "btc"} -> {@code "BTCUSDT"}, {@code "eth/usdt"} -> {@code "ETHUSDT"},
     * {@code "ETHBTC"} -> {@code "ETHBTC"}.
     *
     * @throws IllegalArgumentException if the input is blank or contains unsupported characters/length
     */
    public static String normalizeAndValidate(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            throw new IllegalArgumentException("Введите тикер или торговую пару (например, BTC, BTCUSDT, ETH, SOL).");
        }

        String cleaned = cleanRawInput(rawInput);
        if (!ALPHANUMERIC_PATTERN.matcher(cleaned).matches()) {
            throw new IllegalArgumentException(
                    "Некорректный формат тикера: допустимы только латинские буквы и цифры (2–20 символов)."
            );
        }

        for (String quote : KNOWN_QUOTES) {
            if (cleaned.length() > quote.length() && cleaned.endsWith(quote)) {
                return cleaned;
            }
        }
        return cleaned + "USDT";
    }

    /**
     * Checks whether a {@link SymbolInfo} matches a user's partial search query.
     */
    public static boolean matchesQuery(SymbolInfo info, String rawQuery) {
        if (info == null) {
            return false;
        }
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        String q = cleanRawInput(rawQuery);
        return info.symbol().contains(q)
                || info.baseAsset().contains(q)
                || (info.baseAsset() + info.quoteAsset()).contains(q);
    }
}
