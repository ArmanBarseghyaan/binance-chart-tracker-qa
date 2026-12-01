package org.example.binance.api;

import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.config.SSLConfig;
import io.restassured.http.ContentType;
import io.restassured.module.jsv.JsonSchemaValidator;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.apache.http.conn.ssl.SSLSocketFactory;
import org.example.binance.client.BinanceJsonParser;
import org.example.binance.client.SslContextProvider;
import org.example.binance.model.Candle;
import org.example.binance.model.SymbolInfo;
import org.example.binance.model.Ticker24hr;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThan;

/**
 * End-to-end Rest Assured + TestNG tests verifying real Binance public Spot REST API endpoints.
 */
public class BinanceApiRestAssuredTest {

    private RequestSpecification requestSpec;
    private BinanceJsonParser jsonParser;
    private String currentTestName;

    @BeforeClass
    @SuppressWarnings("deprecation")
    public void setUpClass() {
        RestAssured.baseURI = "https://api.binance.com";
        SSLSocketFactory socketFactory = new SSLSocketFactory(
                SslContextProvider.createSystemAwareSslContext(),
                SSLSocketFactory.BROWSER_COMPATIBLE_HOSTNAME_VERIFIER
        );
        RestAssuredConfig config = RestAssuredConfig.config()
                .sslConfig(SSLConfig.sslConfig().with().sslSocketFactory(socketFactory))
                .httpClient(HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", 10_000)
                        .setParam("http.socket.timeout", 10_000));

        requestSpec = new RequestSpecBuilder()
                .setBaseUri("https://api.binance.com")
                .setConfig(config)
                .setAccept(ContentType.JSON)
                .build();

        jsonParser = new BinanceJsonParser();
    }

    @BeforeMethod
    public void setUpMethod(Method method) {
        currentTestName = method.getName();
    }

    @AfterClass
    public void tearDownClass() {
        RestAssured.reset();
    }

    @DataProvider(name = "popularPairs")
    public Object[][] popularPairs() {
        return new Object[][]{
                {"BTCUSDT"},
                {"ETHUSDT"},
                {"SOLUSDT"},
                {"BNBUSDT"}
        };
    }

    @DataProvider(name = "pairTimeframes")
    public Object[][] pairTimeframes() {
        return new Object[][]{
                {"BTCUSDT", "1m", 20},
                {"ETHUSDT", "5m", 20},
                {"SOLUSDT", "1h", 20},
                {"BNBUSDT", "1d", 20}
        };
    }

    @DataProvider(name = "invalidSymbols")
    public Object[][] invalidSymbols() {
        return new Object[][]{
                {"INVALIDCOIN999"},
                {"NONEXISTENTUSDT"},
                {"BTC_USD"}
        };
    }

    @Test(description = "Проверка доступности Binance REST API (/api/v3/ping)")
    public void testPingEndpoint() {
        given()
                .spec(requestSpec)
        .when()
                .get("/api/v3/ping")
        .then()
                .statusCode(200)
                .time(lessThan(5000L))
                .body(equalTo("{}"));
    }

    @Test(dataProvider = "popularPairs",
            description = "Проверка 24h ticker endpoint: статус 200, JSON Schema, цены и объемы")
    public void testTicker24hrValidSymbols(String symbol) {
        Response response = given()
                .spec(requestSpec)
                .queryParam("symbol", symbol)
        .when()
                .get("/api/v3/ticker/24hr")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .time(lessThan(5000L))
                .body("symbol", equalTo(symbol))
                .body(JsonSchemaValidator.matchesJsonSchemaInClasspath("schemas/ticker24hr-schema.json"))
                .extract()
                .response();

        Ticker24hr ticker = jsonParser.parseTicker24hr(response.asString());
        Assert.assertEquals(ticker.symbol(), symbol, "Unexpected symbol in " + currentTestName);
        Assert.assertTrue(ticker.lastPrice() > 0, "lastPrice must be positive for " + symbol);
        Assert.assertTrue(ticker.highPrice() >= ticker.lowPrice(), "highPrice must be >= lowPrice for " + symbol);
        Assert.assertTrue(ticker.volume() >= 0, "volume must be non-negative for " + symbol);
        Assert.assertTrue(ticker.quoteVolume() >= 0, "quoteVolume must be non-negative for " + symbol);
        Assert.assertTrue(ticker.closeTime() >= ticker.openTime(), "closeTime must be >= openTime");
    }

    @Test(dataProvider = "pairTimeframes",
            description = "Проверка /api/v3/klines по таймфреймам 1m, 5m, 1h, 1d и валидация OHLCV свечей")
    public void testKlinesValidSymbolsAndTimeframes(String symbol, String interval, int limit) {
        Response response = given()
                .spec(requestSpec)
                .queryParam("symbol", symbol)
                .queryParam("interval", interval)
                .queryParam("limit", limit)
        .when()
                .get("/api/v3/klines")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .time(lessThan(5000L))
                .body("$", hasSize(limit))
                .body("[0]", hasSize(12))
                .extract()
                .response();

        List<Candle> candles = jsonParser.parseKlines(response.asString());
        Assert.assertEquals(candles.size(), limit, "Expected " + limit + " candles");

        for (int i = 0; i < candles.size(); i++) {
            Candle c = candles.get(i);
            Assert.assertTrue(c.open() > 0 && c.high() > 0 && c.low() > 0 && c.close() > 0,
                    "OHLC prices must be positive");
            Assert.assertTrue(c.high() >= Math.max(c.open(), c.close()),
                    "Candle high must be >= max(open, close)");
            Assert.assertTrue(c.low() <= Math.min(c.open(), c.close()),
                    "Candle low must be <= min(open, close)");
            Assert.assertTrue(c.volume() >= 0, "Candle volume must be >= 0");
            Assert.assertTrue(c.closeTime() > c.openTime(), "Candle closeTime must be > openTime");
            if (i > 0) {
                Assert.assertTrue(c.openTime() > candles.get(i - 1).openTime(),
                        "Candles must be strictly ordered chronologically");
            }
        }
    }

    @Test(dataProvider = "invalidSymbols",
            description = "Негативный тест: несуществующая или невалидная пара возвращает HTTP 400 и code -1121")
    public void testInvalidSymbolReturns400AndMinus1121(String badSymbol) {
        given()
                .spec(requestSpec)
                .queryParam("symbol", badSymbol)
                .queryParam("interval", "1m")
        .when()
                .get("/api/v3/klines")
        .then()
                .statusCode(400)
                .contentType(ContentType.JSON)
                .body("code", equalTo(-1121))
                .body("msg", equalTo("Invalid symbol."));
    }

    @Test(description = "Негативный тест: неподдерживаемый таймфрейм возвращает HTTP 400 и code -1120")
    public void testInvalidIntervalReturns400AndMinus1120() {
        given()
                .spec(requestSpec)
                .queryParam("symbol", "BTCUSDT")
                .queryParam("interval", "2m")
        .when()
                .get("/api/v3/klines")
        .then()
                .statusCode(400)
                .contentType(ContentType.JSON)
                .body("code", equalTo(-1120));
    }

    @Test(description = "Проверка /api/v3/exchangeInfo для пары BTCUSDT")
    public void testExchangeInfoContainsSpotTradingPair() {
        Response response = given()
                .spec(requestSpec)
                .queryParam("symbol", "BTCUSDT")
        .when()
                .get("/api/v3/exchangeInfo")
        .then()
                .statusCode(200)
                .body("symbols", hasSize(greaterThan(0)))
                .body("symbols[0].symbol", equalTo("BTCUSDT"))
                .body("symbols[0].status", equalTo("TRADING"))
                .extract()
                .response();

        List<SymbolInfo> symbols = jsonParser.parseExchangeSymbols(response.asString());
        Assert.assertEquals(symbols.size(), 1);
        Assert.assertEquals(symbols.getFirst().baseAsset(), "BTC");
        Assert.assertEquals(symbols.getFirst().quoteAsset(), "USDT");
    }
}
