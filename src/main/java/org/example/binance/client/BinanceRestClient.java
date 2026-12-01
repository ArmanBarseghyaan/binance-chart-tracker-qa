package org.example.binance.client;

import org.example.binance.model.Candle;
import org.example.binance.model.SymbolInfo;
import org.example.binance.model.Ticker24hr;
import org.example.binance.model.Timeframe;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Lightweight HTTP/1.1+2 client for Binance public market data REST endpoints.
 */
public class BinanceRestClient {

    public static final String DEFAULT_BASE_URL = "https://api.binance.com";

    private final String baseUrl;
    private final Duration requestTimeout;
    private final HttpClient httpClient;
    private final BinanceJsonParser parser;

    public BinanceRestClient() {
        this(DEFAULT_BASE_URL, Duration.ofSeconds(10));
    }

    public BinanceRestClient(String baseUrl, Duration requestTimeout) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.requestTimeout = requestTimeout;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(requestTimeout)
                .sslContext(SslContextProvider.createSystemAwareSslContext())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.parser = new BinanceJsonParser();
    }

    public boolean ping() {
        get("/api/v3/ping");
        return true;
    }

    public List<Candle> fetchKlines(String symbol, Timeframe timeframe, int limit) {
        String encodedSymbol = encode(symbol);
        String encodedInterval = encode(timeframe.getApiValue());
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        String path = String.format(
                "/api/v3/klines?symbol=%s&interval=%s&limit=%d",
                encodedSymbol, encodedInterval, safeLimit
        );
        return parser.parseKlines(get(path));
    }

    public Ticker24hr fetchTicker24hr(String symbol) {
        String path = "/api/v3/ticker/24hr?symbol=" + encode(symbol);
        return parser.parseTicker24hr(get(path));
    }

    public List<SymbolInfo> fetchActiveSymbols() {
        String path = "/api/v3/exchangeInfo";
        return parser.parseExchangeSymbols(get(path));
    }

    private String get(String path) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(requestTimeout)
                .header("Accept", "application/json")
                .header("User-Agent", "BinanceChartTrackerQA/1.0")
                .GET()
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }
            throw parser.parseErrorResponse(status, response.body());
        } catch (HttpTimeoutException e) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.TIMEOUT,
                    "Превышен таймаут ожидания ответа от Binance API (" + requestTimeout.toSeconds() + " сек.)",
                    e
            );
        } catch (IOException e) {
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.NETWORK_ERROR,
                    "Ошибка сети при подключении к Binance API: " + e.getMessage(),
                    e
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BinanceApiException(
                    BinanceApiException.ErrorType.NETWORK_ERROR,
                    "Запрос к Binance API был прерван",
                    e
            );
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
