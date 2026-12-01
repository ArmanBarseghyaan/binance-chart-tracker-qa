package org.example.binance.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.binance.model.Candle;
import org.example.binance.model.SymbolInfo;
import org.example.binance.model.Ticker24hr;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Parses Binance REST API and WebSocket JSON payloads into strongly typed domain models.
 */
public class BinanceJsonParser {

    private final ObjectMapper mapper;

    public BinanceJsonParser() {
        this.mapper = new ObjectMapper();
    }

    public List<Candle> parseKlines(String json) {
        JsonNode root = readTree(json, "klines");
        if (!root.isArray()) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Expected JSON array for klines response"
            );
        }

        List<Candle> candles = new ArrayList<>(root.size());
        for (JsonNode entry : root) {
            if (!entry.isArray() || entry.size() < 9) {
                throw new BinanceApiException(
                        BinanceApiException.ErrorType.PARSE_ERROR,
                        "Malformed kline entry in Binance response"
                );
            }
            candles.add(new Candle(
                    entry.get(0).asLong(),
                    parseDouble(entry.get(1), "open"),
                    parseDouble(entry.get(2), "high"),
                    parseDouble(entry.get(3), "low"),
                    parseDouble(entry.get(4), "close"),
                    parseDouble(entry.get(5), "volume"),
                    entry.get(6).asLong(),
                    parseDouble(entry.get(7), "quoteVolume"),
                    entry.get(8).asLong()
            ));
        }
        return candles;
    }

    public Ticker24hr parseTicker24hr(String json) {
        JsonNode node = readTree(json, "ticker/24hr");
        if (!node.isObject() || !node.has("symbol") || !node.has("lastPrice")) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Malformed ticker/24hr payload: missing required fields"
            );
        }
        return new Ticker24hr(
                node.get("symbol").asText(),
                parseDouble(node.get("priceChange"), "priceChange"),
                parseDouble(node.get("priceChangePercent"), "priceChangePercent"),
                parseDouble(node.path("weightedAvgPrice"), "weightedAvgPrice", 0.0),
                parseDouble(node.path("prevClosePrice"), "prevClosePrice", 0.0),
                parseDouble(node.get("lastPrice"), "lastPrice"),
                parseDouble(node.path("openPrice"), "openPrice", 0.0),
                parseDouble(node.get("highPrice"), "highPrice"),
                parseDouble(node.get("lowPrice"), "lowPrice"),
                parseDouble(node.get("volume"), "volume"),
                parseDouble(node.path("quoteVolume"), "quoteVolume", 0.0),
                node.path("openTime").asLong(0L),
                node.path("closeTime").asLong(0L),
                node.path("count").asLong(0L)
        );
    }

    public List<SymbolInfo> parseExchangeSymbols(String json) {
        JsonNode root = readTree(json, "exchangeInfo");
        JsonNode symbolsNode = root.get("symbols");
        if (symbolsNode == null || !symbolsNode.isArray()) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Malformed exchangeInfo payload: missing 'symbols' array"
            );
        }

        List<SymbolInfo> result = new ArrayList<>(symbolsNode.size());
        for (JsonNode s : symbolsNode) {
            String status = s.path("status").asText("");
            boolean spotAllowed = s.path("isSpotTradingAllowed").asBoolean(true);
            if ("TRADING".equalsIgnoreCase(status) && spotAllowed) {
                String symbol = s.path("symbol").asText("");
                String base = s.path("baseAsset").asText("");
                String quote = s.path("quoteAsset").asText("");
                if (!symbol.isEmpty() && !base.isEmpty() && !quote.isEmpty()) {
                    result.add(new SymbolInfo(symbol, base, quote, status));
                }
            }
        }
        return result;
    }

    public Optional<Candle> parseWebSocketKline(String json) {
        JsonNode root = readTree(json, "ws-kline");
        JsonNode data = root.has("data") ? root.get("data") : root;
        if (!"kline".equals(data.path("e").asText())) {
            return Optional.empty();
        }
        JsonNode k = data.get("k");
        if (k == null || !k.isObject()) {
            return Optional.empty();
        }
        return Optional.of(new Candle(
                k.get("t").asLong(),
                parseDouble(k.get("o"), "k.o"),
                parseDouble(k.get("h"), "k.h"),
                parseDouble(k.get("l"), "k.l"),
                parseDouble(k.get("c"), "k.c"),
                parseDouble(k.get("v"), "k.v"),
                k.get("T").asLong(),
                parseDouble(k.path("q"), "k.q", 0.0),
                k.path("n").asLong(0L)
        ));
    }

    public Optional<Ticker24hr> parseWebSocketTicker(String json) {
        JsonNode root = readTree(json, "ws-ticker");
        JsonNode data = root.has("data") ? root.get("data") : root;
        if (!"24hrTicker".equals(data.path("e").asText())) {
            return Optional.empty();
        }
        return Optional.of(new Ticker24hr(
                data.get("s").asText(),
                parseDouble(data.get("p"), "p"),
                parseDouble(data.get("P"), "P"),
                parseDouble(data.path("w"), "w", 0.0),
                parseDouble(data.path("x"), "x", 0.0),
                parseDouble(data.get("c"), "c"),
                parseDouble(data.path("o"), "o", 0.0),
                parseDouble(data.get("h"), "h"),
                parseDouble(data.get("l"), "l"),
                parseDouble(data.get("v"), "v"),
                parseDouble(data.path("q"), "q", 0.0),
                data.path("O").asLong(0L),
                data.path("C").asLong(0L),
                data.path("n").asLong(0L)
        ));
    }

    public BinanceApiException parseErrorResponse(int httpStatus, String body) {
        int code = 0;
        String msg = "HTTP " + httpStatus;
        if (body != null && !body.isBlank()) {
            try {
                JsonNode node = mapper.readTree(body);
                if (node.has("code")) {
                    code = node.get("code").asInt(0);
                }
                if (node.has("msg")) {
                    msg = node.get("msg").asText(msg);
                }
            } catch (JsonProcessingException ignored) {
                msg = "HTTP " + httpStatus + ": " + body.substring(0, Math.min(160, body.length()));
            }
        }

        BinanceApiException.ErrorType errorType;
        if (code == -1121) {
            errorType = BinanceApiException.ErrorType.INVALID_SYMBOL;
        } else if (code == -1120) {
            errorType = BinanceApiException.ErrorType.INVALID_INTERVAL;
        } else if (httpStatus == 429 || httpStatus == 418) {
            errorType = BinanceApiException.ErrorType.RATE_LIMIT;
        } else {
            errorType = BinanceApiException.ErrorType.HTTP_ERROR;
        }
        return new BinanceApiException(errorType, httpStatus, code, msg);
    }

    private JsonNode readTree(String json, String context) {
        if (json == null || json.isBlank()) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Empty JSON response for " + context
            );
        }
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Invalid JSON received for " + context,
                    e
            );
        }
    }

    private double parseDouble(JsonNode node, String fieldName) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Missing numeric field: " + fieldName
            );
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        try {
            return Double.parseDouble(node.asText());
        } catch (NumberFormatException e) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.PARSE_ERROR,
                    "Non-numeric value for field " + fieldName + ": " + node.asText(),
                    e
            );
        }
    }

    private double parseDouble(JsonNode node, String fieldName, double defaultValue) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return defaultValue;
        }
        return parseDouble(node, fieldName);
    }
}
