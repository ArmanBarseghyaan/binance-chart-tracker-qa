package org.example.binance.service;

import org.example.binance.model.SymbolInfo;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Unit tests for {@link SymbolValidator}.
 */
public class SymbolValidatorTest {

    @DataProvider(name = "validInputs")
    public Object[][] validInputs() {
        return new Object[][]{
                {"BTC", "BTCUSDT"},
                {"btc", "BTCUSDT"},
                {"  eth ", "ETHUSDT"},
                {"sol", "SOLUSDT"},
                {"BTCUSDT", "BTCUSDT"},
                {"ethusdt", "ETHUSDT"},
                {"btc/usdt", "BTCUSDT"},
                {"sol-usdt", "SOLUSDT"},
                {"ETHBTC", "ETHBTC"},
                {"bnbusdc", "BNBUSDC"},
                {"1000PEPE", "1000PEPEUSDT"}
        };
    }

    @DataProvider(name = "invalidInputs")
    public Object[][] invalidInputs() {
        return new Object[][]{
                {null},
                {""},
                {"   "},
                {"A"},
                {"BTC$USDT"},
                {"BTC!@#"},
                {"VERYLONGSYMBOLNAME123456789"}
        };
    }

    @Test(dataProvider = "validInputs")
    public void testNormalizeAndValidateValidInputs(String rawInput, String expected) {
        String actual = SymbolValidator.normalizeAndValidate(rawInput);
        Assert.assertEquals(actual, expected);
    }

    @Test(dataProvider = "invalidInputs", expectedExceptions = IllegalArgumentException.class)
    public void testNormalizeAndValidateInvalidInputsThrows(String badInput) {
        SymbolValidator.normalizeAndValidate(badInput);
    }

    @Test
    public void testMatchesQueryByBaseOrPair() {
        SymbolInfo btc = new SymbolInfo("BTCUSDT", "BTC", "USDT", "TRADING");
        SymbolInfo eth = new SymbolInfo("ETHBTC", "ETH", "BTC", "TRADING");

        Assert.assertTrue(SymbolValidator.matchesQuery(btc, "btc"));
        Assert.assertTrue(SymbolValidator.matchesQuery(btc, "btc/usdt"));
        Assert.assertTrue(SymbolValidator.matchesQuery(eth, "eth"));
        Assert.assertFalse(SymbolValidator.matchesQuery(btc, "sol"));
        Assert.assertTrue(SymbolValidator.matchesQuery(btc, ""));
        Assert.assertFalse(SymbolValidator.matchesQuery(null, "btc"));
    }
}
