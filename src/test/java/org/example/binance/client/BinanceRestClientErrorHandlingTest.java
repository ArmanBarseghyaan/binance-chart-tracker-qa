package org.example.binance.client;

import com.sun.net.httpserver.HttpServer;
import org.example.binance.model.Timeframe;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Deterministic integration tests for {@link BinanceRestClient} error, rate-limit, and timeout handling
 * using an embedded local {@link HttpServer}.
 */
public class BinanceRestClientErrorHandlingTest {

    private HttpServer server;
    private String baseUrl;

    @BeforeClass
    public void startMockServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);

        server.createContext("/api/v3/klines", exchange -> {
            String query = exchange.getRequestURI().getQuery();
            if (query != null && query.contains("TIMEOUT")) {
                try {
                    Thread.sleep(1200);
                } catch (InterruptedException ignored) {
                }
                sendJson(exchange, 200, "[]");
                return;
            }
            if (query != null && query.contains("RATELIMIT")) {
                sendJson(exchange, 429, "{\"code\":-1003,\"msg\":\"Too many requests.\"}");
                return;
            }
            if (query != null && query.contains("SERVERERR")) {
                sendJson(exchange, 503, "{\"code\":-1000,\"msg\":\"Service unavailable.\"}");
                return;
            }
            sendJson(exchange, 400, "{\"code\":-1121,\"msg\":\"Invalid symbol.\"}");
        });

        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterClass(alwaysRun = true)
    public void stopMockServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    public void testInvalidSymbolMappedCorrectly() {
        BinanceRestClient client = new BinanceRestClient(baseUrl, Duration.ofSeconds(3));
        try {
            client.fetchKlines("BADPAIR", Timeframe.M1, 10);
            Assert.fail("Expected BinanceApiException for invalid symbol");
        } catch (BinanceApiException ex) {
            Assert.assertEquals(ex.getErrorType(), BinanceApiException.ErrorType.INVALID_SYMBOL);
            Assert.assertEquals(ex.getHttpStatus(), 400);
            Assert.assertEquals(ex.getBinanceCode(), -1121);
        }
    }

    @Test
    public void testRateLimitMappedCorrectly() {
        BinanceRestClient client = new BinanceRestClient(baseUrl, Duration.ofSeconds(3));
        try {
            client.fetchKlines("RATELIMIT", Timeframe.M1, 10);
            Assert.fail("Expected BinanceApiException for HTTP 429");
        } catch (BinanceApiException ex) {
            Assert.assertEquals(ex.getErrorType(), BinanceApiException.ErrorType.RATE_LIMIT);
            Assert.assertEquals(ex.getHttpStatus(), 429);
        }
    }

    @Test
    public void testServerErrorMappedCorrectly() {
        BinanceRestClient client = new BinanceRestClient(baseUrl, Duration.ofSeconds(3));
        try {
            client.fetchKlines("SERVERERR", Timeframe.M1, 10);
            Assert.fail("Expected BinanceApiException for HTTP 503");
        } catch (BinanceApiException ex) {
            Assert.assertEquals(ex.getErrorType(), BinanceApiException.ErrorType.HTTP_ERROR);
            Assert.assertEquals(ex.getHttpStatus(), 503);
        }
    }

    @Test
    public void testTimeoutMappedCorrectly() {
        BinanceRestClient client = new BinanceRestClient(baseUrl, Duration.ofMillis(350));
        try {
            client.fetchKlines("TIMEOUT", Timeframe.M1, 10);
            Assert.fail("Expected BinanceApiException for timeout");
        } catch (BinanceApiException ex) {
            Assert.assertEquals(ex.getErrorType(), BinanceApiException.ErrorType.TIMEOUT);
        }
    }

    @Test
    public void testUnreachableHostMappedToNetworkError() {
        BinanceRestClient client = new BinanceRestClient("http://127.0.0.1:1", Duration.ofSeconds(2));
        try {
            client.ping();
            Assert.fail("Expected BinanceApiException for unreachable port");
        } catch (BinanceApiException ex) {
            Assert.assertEquals(ex.getErrorType(), BinanceApiException.ErrorType.NETWORK_ERROR);
        }
    }

    private static void sendJson(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
