package org.example.binance.service;

import org.example.binance.client.BinanceApiException;
import org.example.binance.client.BinanceRestClient;
import org.example.binance.client.BinanceWebSocketClient;
import org.example.binance.model.Candle;
import org.example.binance.model.MarketSnapshot;
import org.example.binance.model.SymbolInfo;
import org.example.binance.model.Ticker24hr;
import org.example.binance.model.Timeframe;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Coordinates symbol resolution, REST market snapshots, real-time WebSocket updates,
 * and automatic REST polling fallback when WebSocket is unavailable.
 */
public class MarketDataService implements AutoCloseable {

    public enum ConnectionMode {
        CONNECTING("Connecting..."),
        LIVE_WS("LIVE WS"),
        LIVE_REST("LIVE REST"),
        ERROR("Offline / Error");

        private final String label;

        ConnectionMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public interface MarketUpdateListener {
        void onSnapshotLoaded(MarketSnapshot snapshot);
        void onLiveCandle(Candle candle);
        void onLiveTicker(Ticker24hr ticker);
        void onConnectionModeChanged(ConnectionMode mode);
        void onError(String userMessage, Throwable cause);
    }

    private final AppConfig config;
    private final BinanceRestClient restClient;
    private final BinanceWebSocketClient webSocketClient;
    private final ExecutorService ioExecutor;
    private final ScheduledExecutorService scheduler;
    private final CopyOnWriteArrayList<SymbolInfo> cachedSymbols = new CopyOnWriteArrayList<>();
    private final AtomicLong sessionToken = new AtomicLong(0);

    private volatile String activeSymbol;
    private volatile Timeframe activeTimeframe = Timeframe.M1;
    private volatile MarketUpdateListener activeListener;
    private volatile ScheduledFuture<?> pollingTask;
    private volatile boolean wsConnected = false;

    public MarketDataService() {
        this(AppConfig.load());
    }

    public MarketDataService(AppConfig config) {
        this.config = config;
        this.restClient = new BinanceRestClient(config.apiBaseUrl(), config.httpTimeout());
        this.webSocketClient = new BinanceWebSocketClient(config.wsBaseUrl());
        this.ioExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "binance-io");
            t.setDaemon(true);
            return t;
        });
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "binance-poller");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Preloads active spot trading pairs from {@code /api/v3/exchangeInfo} for instant search suggestions.
     */
    public CompletableFuture<List<SymbolInfo>> loadAvailableSymbolsAsync() {
        if (!cachedSymbols.isEmpty()) {
            return CompletableFuture.completedFuture(List.copyOf(cachedSymbols));
        }
        return CompletableFuture.supplyAsync(() -> {
            List<SymbolInfo> fetched = restClient.fetchActiveSymbols();
            List<SymbolInfo> prioritized = fetched.stream()
                    .sorted(Comparator
                            .comparingInt((SymbolInfo s) -> "USDT".equals(s.quoteAsset()) ? 0 : 1)
                            .thenComparing(SymbolInfo::symbol))
                    .toList();
            cachedSymbols.clear();
            cachedSymbols.addAll(prioritized);
            return prioritized;
        }, ioExecutor);
    }

    public List<SymbolInfo> filterCachedSymbols(String query, int maxResults) {
        if (cachedSymbols.isEmpty()) {
            return List.of();
        }
        return cachedSymbols.stream()
                .filter(s -> SymbolValidator.matchesQuery(s, query))
                .limit(maxResults)
                .toList();
    }

    /**
     * Resolves user input, fetches initial klines + 24h ticker from Binance REST API,
     * and starts real-time streaming updates.
     */
    public void subscribe(String rawInput, Timeframe timeframe, MarketUpdateListener listener) {
        String normalizedSymbol = SymbolValidator.normalizeAndValidate(rawInput);
        long token = sessionToken.incrementAndGet();

        stopStreamsOnly();
        this.activeSymbol = normalizedSymbol;
        this.activeTimeframe = timeframe;
        this.activeListener = listener;
        listener.onConnectionModeChanged(ConnectionMode.CONNECTING);

        CompletableFuture.runAsync(() -> {
            try {
                if (token != sessionToken.get()) {
                    return;
                }
                List<Candle> candles = restClient.fetchKlines(normalizedSymbol, timeframe, config.candleLimit());
                Ticker24hr ticker = restClient.fetchTicker24hr(normalizedSymbol);
                if (token != sessionToken.get()) {
                    return;
                }

                MarketSnapshot snapshot = new MarketSnapshot(
                        normalizedSymbol, timeframe, ticker, candles, Instant.now()
                );
                listener.onSnapshotLoaded(snapshot);

                startWebSocket(token, normalizedSymbol, timeframe, listener);
                startFallbackPolling(token, normalizedSymbol, timeframe, listener);
            } catch (Exception ex) {
                if (token == sessionToken.get()) {
                    listener.onConnectionModeChanged(ConnectionMode.ERROR);
                    listener.onError(toUserFriendlyMessage(ex, normalizedSymbol), ex);
                }
            }
        }, ioExecutor);
    }

    public void changeTimeframe(Timeframe newTimeframe) {
        if (activeSymbol != null && activeListener != null) {
            subscribe(activeSymbol, newTimeframe, activeListener);
        }
    }

    public void refreshNow() {
        if (activeSymbol != null && activeListener != null) {
            subscribe(activeSymbol, activeTimeframe, activeListener);
        }
    }

    public void unsubscribe() {
        sessionToken.incrementAndGet();
        stopStreamsOnly();
        activeSymbol = null;
        activeListener = null;
    }

    private void startWebSocket(long token, String symbol, Timeframe timeframe, MarketUpdateListener listener) {
        webSocketClient.connect(symbol, timeframe, new BinanceWebSocketClient.StreamListener() {
            @Override
            public void onConnected() {
                if (token != sessionToken.get()) {
                    return;
                }
                wsConnected = true;
                listener.onConnectionModeChanged(ConnectionMode.LIVE_WS);
            }

            @Override
            public void onCandleUpdate(Candle candle) {
                if (token == sessionToken.get()) {
                    listener.onLiveCandle(candle);
                }
            }

            @Override
            public void onTickerUpdate(Ticker24hr ticker) {
                if (token == sessionToken.get()) {
                    listener.onLiveTicker(ticker);
                }
            }

            @Override
            public void onDisconnected(Throwable error) {
                if (token != sessionToken.get()) {
                    return;
                }
                wsConnected = false;
                listener.onConnectionModeChanged(ConnectionMode.LIVE_REST);
            }
        });
    }

    private void startFallbackPolling(long token, String symbol, Timeframe timeframe, MarketUpdateListener listener) {
        int intervalSec = config.pollingIntervalSeconds();
        pollingTask = scheduler.scheduleAtFixedRate(() -> {
            if (token != sessionToken.get()) {
                return;
            }
            // When WebSocket is healthy, poll only infrequently; when WS is down, poll every cycle
            if (wsConnected) {
                return;
            }
            try {
                List<Candle> latestCandles = restClient.fetchKlines(symbol, timeframe, 3);
                Ticker24hr latestTicker = restClient.fetchTicker24hr(symbol);
                if (token != sessionToken.get()) {
                    return;
                }
                listener.onConnectionModeChanged(ConnectionMode.LIVE_REST);
                for (Candle c : latestCandles) {
                    listener.onLiveCandle(c);
                }
                listener.onLiveTicker(latestTicker);
            } catch (Exception ex) {
                if (token == sessionToken.get()) {
                    listener.onConnectionModeChanged(ConnectionMode.ERROR);
                    listener.onError(toUserFriendlyMessage(ex, symbol), ex);
                }
            }
        }, intervalSec, intervalSec, TimeUnit.SECONDS);
    }

    private void stopStreamsOnly() {
        wsConnected = false;
        ScheduledFuture<?> currentPoll = pollingTask;
        if (currentPoll != null) {
            currentPoll.cancel(false);
            pollingTask = null;
        }
        webSocketClient.close();
    }

    public static String toUserFriendlyMessage(Throwable ex, String symbol) {
        if (ex instanceof BinanceApiException apiEx) {
            return switch (apiEx.getErrorType()) {
                case INVALID_SYMBOL -> "Торговая пара «" + symbol + "» не найдена на Binance. Проверьте тикер (например: BTCUSDT, ETHUSDT).";
                case INVALID_INTERVAL -> "Указан неподдерживаемый таймфрейм.";
                case RATE_LIMIT -> "Превышен лимит запросов Binance API (HTTP " + apiEx.getHttpStatus() + "). Повторите попытку через несколько секунд.";
                case TIMEOUT -> "Превышен таймаут ответа от Binance API. Проверьте соединение и нажмите «Повторить».";
                case NETWORK_ERROR -> "Нет соединения с сервером Binance. Проверьте подключение к интернету.";
                case HTTP_ERROR -> "Ошибка сервера Binance (HTTP " + apiEx.getHttpStatus() + "): " + apiEx.getMessage();
                case PARSE_ERROR -> "Ошибка обработки рыночных данных от Binance API.";
            };
        }
        if (ex instanceof IllegalArgumentException) {
            return ex.getMessage();
        }
        return "Не удалось загрузить рыночные данные: " + ex.getMessage();
    }

    @Override
    public void close() {
        unsubscribe();
        ioExecutor.shutdownNow();
        scheduler.shutdownNow();
    }
}
