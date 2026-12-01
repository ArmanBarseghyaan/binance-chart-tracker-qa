package org.example.binance.client;

import org.example.binance.model.Candle;
import org.example.binance.model.SymbolInfo;
import org.example.binance.model.Ticker24hr;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Optional;

/**
 * Unit tests for {@link BinanceJsonParser} covering REST, WebSocket, and error payloads.
 */
public class BinanceJsonParserTest {

    private BinanceJsonParser parser;

    @BeforeClass
    public void setUp() {
        parser = new BinanceJsonParser();
    }

    @Test
    public void testParseKlines() {
        String json = """
                [
                  [1700000000000,"60000.00","60500.00","59800.00","60400.00","125.5",1700000059999,"7540000.0",420,"60.0","3600000.0","0"],
                  [1700000060000,"60400.00","60450.00","60100.00","60200.00","80.25",1700000119999,"4830000.0",310,"30.0","1800000.0","0"]
                ]
                """;
        List<Candle> candles = parser.parseKlines(json);
        Assert.assertEquals(candles.size(), 2);

        Candle first = candles.get(0);
        Assert.assertEquals(first.open(), 60000.0, 0.0001);
        Assert.assertEquals(first.high(), 60500.0, 0.0001);
        Assert.assertEquals(first.low(), 59800.0, 0.0001);
        Assert.assertEquals(first.close(), 60400.0, 0.0001);
        Assert.assertTrue(first.isBullish());

        Candle second = candles.get(1);
        Assert.assertFalse(second.isBullish());
    }

    @Test
    public void testParseTicker24hr() {
        String json = """
                {
                  "symbol":"ETHUSDT",
                  "priceChange":"-45.50",
                  "priceChangePercent":"-1.82",
                  "weightedAvgPrice":"2480.10",
                  "prevClosePrice":"2500.00",
                  "lastPrice":"2454.50",
                  "openPrice":"2500.00",
                  "highPrice":"2530.00",
                  "lowPrice":"2420.00",
                  "volume":"120345.6",
                  "quoteVolume":"298456789.12",
                  "openTime":1700000000000,
                  "closeTime":1700086400000,
                  "count":987654
                }
                """;
        Ticker24hr ticker = parser.parseTicker24hr(json);
        Assert.assertEquals(ticker.symbol(), "ETHUSDT");
        Assert.assertEquals(ticker.lastPrice(), 2454.50, 0.0001);
        Assert.assertEquals(ticker.priceChangePercent(), -1.82, 0.0001);
        Assert.assertFalse(ticker.isPositiveOrZero());
    }

    @Test
    public void testParseExchangeSymbolsFiltersNonTrading() {
        String json = """
                {
                  "symbols": [
                    {"symbol":"BTCUSDT","baseAsset":"BTC","quoteAsset":"USDT","status":"TRADING","isSpotTradingAllowed":true},
                    {"symbol":"OLDUSDT","baseAsset":"OLD","quoteAsset":"USDT","status":"BREAK","isSpotTradingAllowed":true}
                  ]
                }
                """;
        List<SymbolInfo> list = parser.parseExchangeSymbols(json);
        Assert.assertEquals(list.size(), 1);
        Assert.assertEquals(list.getFirst().symbol(), "BTCUSDT");
    }

    @Test
    public void testParseWebSocketCombinedKlineAndTicker() {
        String wsKline = """
                {"stream":"btcusdt@kline_1m","data":{"e":"kline","k":{"t":1700000000000,"T":1700000059999,"o":"60100","c":"60250","h":"60300","l":"60050","v":"12.5","q":"750000","n":50}}}
                """;
        Optional<Candle> candle = parser.parseWebSocketKline(wsKline);
        Assert.assertTrue(candle.isPresent());
        Assert.assertEquals(candle.get().close(), 60250.0, 0.0001);

        String wsTicker = """
                {"stream":"btcusdt@ticker","data":{"e":"24hrTicker","s":"BTCUSDT","p":"500.0","P":"0.85","w":"60100","x":"59750","c":"60250","o":"59750","h":"60500","l":"59500","v":"10000","q":"600000000","O":1,"C":2,"n":100}}
                """;
        Optional<Ticker24hr> ticker = parser.parseWebSocketTicker(wsTicker);
        Assert.assertTrue(ticker.isPresent());
        Assert.assertEquals(ticker.get().priceChangePercent(), 0.85, 0.0001);
    }

    @Test
    public void testParseErrorResponseMappings() {
        BinanceApiException invalidSym = parser.parseErrorResponse(400, "{\"code\":-1121,\"msg\":\"Invalid symbol.\"}");
        Assert.assertEquals(invalidSym.getErrorType(), BinanceApiException.ErrorType.INVALID_SYMBOL);
        Assert.assertEquals(invalidSym.getBinanceCode(), -1121);

        BinanceApiException rateLimit = parser.parseErrorResponse(429, "{\"code\":-1003,\"msg\":\"Too many requests.\"}");
        Assert.assertEquals(rateLimit.getErrorType(), BinanceApiException.ErrorType.RATE_LIMIT);
    }

    @Test(expectedExceptions = BinanceApiException.class)
    public void testParseInvalidJsonThrowsParseError() {
        parser.parseKlines("{not-valid-json");
    }
}
