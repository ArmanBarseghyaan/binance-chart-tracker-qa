package org.example.binance.client;

import org.example.binance.model.Candle;
import org.example.binance.model.Ticker24hr;
import org.example.binance.model.Timeframe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real-time Binance WebSocket client subscribing to combined {@code @kline_<interval>} and {@code @ticker} streams.
 */
public class BinanceWebSocketClient implements AutoCloseable {

    public static final String DEFAULT_WS_BASE_URL = "wss://stream.binance.com:9443";

    public interface StreamListener {
        void onConnected();
        void onCandleUpdate(Candle candle);
        void onTickerUpdate(Ticker24hr ticker);
        void onDisconnected(Throwable error);
    }

    private final String wsBaseUrl;
    private final HttpClient httpClient;
    private final BinanceJsonParser parser;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private volatile WebSocket activeSocket;

    public BinanceWebSocketClient() {
        this(DEFAULT_WS_BASE_URL);
    }

    public BinanceWebSocketClient(String wsBaseUrl) {
        this.wsBaseUrl = wsBaseUrl.endsWith("/") ? wsBaseUrl.substring(0, wsBaseUrl.length() - 1) : wsBaseUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .sslContext(SslContextProvider.createSystemAwareSslContext())
                .build();
        this.parser = new BinanceJsonParser();
    }

    public void connect(String symbol, Timeframe timeframe, StreamListener listener) {
        closeActiveSocket();
        closed.set(false);

        String lowerSymbol = symbol.toLowerCase(Locale.ROOT);
        String streamUrl = String.format(
                "%s/stream?streams=%s@kline_%s/%s@ticker",
                wsBaseUrl, lowerSymbol, timeframe.getApiValue(), lowerSymbol
        );

        httpClient.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .buildAsync(URI.create(streamUrl), new InternalListener(listener))
                .whenComplete((ws, error) -> {
                    if (error != null) {
                        if (!closed.get()) {
                            listener.onDisconnected(error);
                        }
                        return;
                    }
                    if (closed.get()) {
                        ws.sendClose(WebSocket.NORMAL_CLOSURE, "client closed");
                        return;
                    }
                    activeSocket = ws;
                    listener.onConnected();
                });
    }

    public boolean isConnected() {
        return activeSocket != null && !closed.get();
    }

    private void closeActiveSocket() {
        WebSocket ws = activeSocket;
        activeSocket = null;
        if (ws != null) {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "switching stream");
            } catch (Exception ignored) {
                ws.abort();
            }
        }
    }

    @Override
    public void close() {
        closed.set(true);
        closeActiveSocket();
    }

    private final class InternalListener implements WebSocket.Listener {
        private final StreamListener delegate;
        private final StringBuilder messageBuffer = new StringBuilder();

        private InternalListener(StreamListener delegate) {
            this.delegate = delegate;
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            messageBuffer.append(data);
            if (last) {
                String fullPayload = messageBuffer.toString();
                messageBuffer.setLength(0);
                dispatchPayload(fullPayload);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (activeSocket == webSocket) {
                activeSocket = null;
            }
            if (!closed.get()) {
                delegate.onDisconnected(null);
            }
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            if (activeSocket == webSocket) {
                activeSocket = null;
            }
            if (!closed.get()) {
                delegate.onDisconnected(error);
            }
        }

        private void dispatchPayload(String json) {
            if (closed.get()) {
                return;
            }
            try {
                parser.parseWebSocketKline(json).ifPresent(delegate::onCandleUpdate);
                parser.parseWebSocketTicker(json).ifPresent(delegate::onTickerUpdate);
            } catch (Exception ignored) {
                // Ignore transient malformed stream frames without tearing down the live feed
            }
        }
    }
}
