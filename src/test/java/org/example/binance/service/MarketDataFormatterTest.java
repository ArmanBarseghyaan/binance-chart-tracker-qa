package org.example.binance.service;

import org.example.binance.model.Timeframe;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.time.ZoneOffset;

/**
 * Unit tests for {@link MarketDataFormatter}.
 */
public class MarketDataFormatterTest {

    @DataProvider(name = "priceSamples")
    public Object[][] priceSamples() {
        return new Object[][]{
                {60564.55, "60,564.55"},
                {142.35, "142.35"},
                {0.1452, "0.1452"},
                {0.00001234, "0.00001234"},
                {0.0, "0.00"},
                {Double.NaN, "--"}
        };
    }

    @Test(dataProvider = "priceSamples")
    public void testFormatPrice(double price, String expected) {
        Assert.assertEquals(MarketDataFormatter.formatPrice(price), expected);
    }

    @Test
    public void testFormatPercent() {
        Assert.assertEquals(MarketDataFormatter.formatPercent(4.064), "+4.06%");
        Assert.assertEquals(MarketDataFormatter.formatPercent(-2.5), "-2.50%");
        Assert.assertEquals(MarketDataFormatter.formatPercent(0.0), "0.00%");
        Assert.assertEquals(MarketDataFormatter.formatPercent(Double.POSITIVE_INFINITY), "--");
    }

    @Test
    public void testFormatSignedChange() {
        Assert.assertEquals(MarketDataFormatter.formatSignedChange(2365.48), "+2,365.48");
        Assert.assertEquals(MarketDataFormatter.formatSignedChange(-120.5), "-120.50");
        Assert.assertEquals(MarketDataFormatter.formatSignedChange(0.0), "0.00");
    }

    @Test
    public void testFormatCompactVolume() {
        Assert.assertEquals(MarketDataFormatter.formatCompactVolume(1_507_464_587.87), "1.51B");
        Assert.assertEquals(MarketDataFormatter.formatCompactVolume(24_500_000.0), "24.50M");
        Assert.assertEquals(MarketDataFormatter.formatCompactVolume(12_340.0), "12.34K");
        Assert.assertEquals(MarketDataFormatter.formatCompactVolume(420.5), "420.50");
    }

    @Test
    public void testFormatTimestampPerTimeframe() {
        // 2026-01-15T14:30:00Z = 1768487400000L
        long epochMs = 1768487400000L;
        Assert.assertEquals(MarketDataFormatter.formatTimestamp(epochMs, Timeframe.M1, ZoneOffset.UTC), "14:30");
        Assert.assertEquals(MarketDataFormatter.formatTimestamp(epochMs, Timeframe.H1, ZoneOffset.UTC), "01-15 14:30");
        Assert.assertEquals(MarketDataFormatter.formatTimestamp(epochMs, Timeframe.D1, ZoneOffset.UTC), "2026-01-15");
    }
}
