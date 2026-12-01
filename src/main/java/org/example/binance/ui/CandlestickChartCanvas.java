package org.example.binance.ui;

import org.example.binance.model.Candle;
import org.example.binance.model.ChartType;
import org.example.binance.model.Timeframe;
import org.example.binance.service.MarketDataFormatter;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Path2D;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Interactive Binance-style candlestick and line chart canvas with volume histogram,
 * smooth animated price-axis rescaling, crosshair OHLCV tooltip, zoom, and horizontal pan.
 */
public class CandlestickChartCanvas extends JPanel {

    private static final int PAD_LEFT = 16;
    private static final int PAD_TOP = 38;
    private static final int PAD_RIGHT = 88;
    private static final int PAD_BOTTOM = 30;
    private static final double VOLUME_SECTION_RATIO = 0.18;

    private final List<Candle> candles = new ArrayList<>();
    private Timeframe timeframe = Timeframe.M1;
    private ChartType chartType = ChartType.CANDLESTICK;
    private final ZoneId zoneId = ZoneId.systemDefault();

    private int visibleCount = 80;
    private int rightOffset = 0; // 0 = pinned to latest candle

    private int mouseX = -1;
    private int mouseY = -1;
    private int dragStartX = -1;
    private int dragStartOffset = 0;

    // Animated Y-axis bounds & live price for fluid visual transitions
    private double targetMinPrice = 0;
    private double targetMaxPrice = 1;
    private double animMinPrice = 0;
    private double animMaxPrice = 1;
    private boolean boundsInitialized = false;
    private double livePrice = Double.NaN;
    private String emptyStateMessage = "Загрузка рыночных данных...";

    public CandlestickChartCanvas() {
        setBackground(BinanceTheme.BG_PRIMARY);
        setOpaque(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));

        Timer animationTimer = new Timer(16, e -> stepAnimation());
        animationTimer.start();

        MouseAdapter mouseHandler = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                mouseX = -1;
                mouseY = -1;
                repaint();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                dragStartX = e.getX();
                dragStartOffset = rightOffset;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                mouseX = e.getX();
                mouseY = e.getY();
                if (dragStartX >= 0 && !candles.isEmpty()) {
                    int plotWidth = Math.max(1, getWidth() - PAD_LEFT - PAD_RIGHT);
                    double step = (double) plotWidth / Math.max(1, visibleCount);
                    int deltaCandles = (int) Math.round((e.getX() - dragStartX) / Math.max(2.0, step));
                    setRightOffset(dragStartOffset + deltaCandles);
                }
                repaint();
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    resetView();
                }
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int delta = e.getWheelRotation() * 6;
                visibleCount = Math.max(20, Math.min(200, visibleCount + delta));
                clampOffset();
                recomputeTargetBounds();
                repaint();
            }
        };
        addMouseListener(mouseHandler);
        addMouseMotionListener(mouseHandler);
        addMouseWheelListener(mouseHandler);
    }

    public void setChartData(List<Candle> newCandles, Timeframe timeframe) {
        this.candles.clear();
        if (newCandles != null) {
            this.candles.addAll(newCandles);
        }
        this.timeframe = timeframe;
        this.rightOffset = 0;
        this.boundsInitialized = false;
        if (!this.candles.isEmpty()) {
            this.livePrice = this.candles.getLast().close();
            this.emptyStateMessage = "";
        } else {
            this.livePrice = Double.NaN;
            this.emptyStateMessage = "Нет данных свечей для выбранного инструмента";
        }
        recomputeTargetBounds();
        repaint();
    }

    public void upsertLiveCandle(Candle candle) {
        if (candle == null) {
            return;
        }
        if (candles.isEmpty()) {
            candles.add(candle);
        } else {
            Candle last = candles.getLast();
            if (candle.openTime() == last.openTime()) {
                candles.set(candles.size() - 1, candle);
            } else if (candle.openTime() > last.openTime()) {
                candles.add(candle);
                if (candles.size() > 500) {
                    candles.removeFirst();
                }
            } else {
                // Update an earlier candle if arrived via REST batch
                for (int i = candles.size() - 1; i >= 0; i--) {
                    if (candles.get(i).openTime() == candle.openTime()) {
                        candles.set(i, candle);
                        break;
                    }
                }
            }
        }
        this.livePrice = candle.close();
        this.emptyStateMessage = "";
        recomputeTargetBounds();
        repaint();
    }

    public void updateLivePrice(double price) {
        if (Double.isFinite(price) && price > 0) {
            this.livePrice = price;
            if (!candles.isEmpty()) {
                Candle last = candles.getLast();
                double newHigh = Math.max(last.high(), price);
                double newLow = Math.min(last.low(), price);
                candles.set(candles.size() - 1, new Candle(
                        last.openTime(), last.open(), newHigh, newLow, price,
                        last.volume(), last.closeTime(), last.quoteVolume(), last.tradeCount()
                ));
                recomputeTargetBounds();
            }
            repaint();
        }
    }

    public void setChartType(ChartType chartType) {
        this.chartType = chartType;
        repaint();
    }

    public void setEmptyStateMessage(String message) {
        this.emptyStateMessage = message;
        repaint();
    }

    public void resetView() {
        this.visibleCount = 80;
        this.rightOffset = 0;
        recomputeTargetBounds();
        repaint();
    }

    private void setRightOffset(int offset) {
        this.rightOffset = offset;
        clampOffset();
        recomputeTargetBounds();
    }

    private void clampOffset() {
        int maxOffset = Math.max(0, candles.size() - Math.min(candles.size(), visibleCount));
        rightOffset = Math.max(0, Math.min(maxOffset, rightOffset));
    }

    private List<Candle> getVisibleSlice() {
        if (candles.isEmpty()) {
            return List.of();
        }
        int endExclusive = Math.max(1, candles.size() - rightOffset);
        int startInclusive = Math.max(0, endExclusive - visibleCount);
        return candles.subList(startInclusive, endExclusive);
    }

    private void recomputeTargetBounds() {
        List<Candle> slice = getVisibleSlice();
        if (slice.isEmpty()) {
            return;
        }
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Candle c : slice) {
            min = Math.min(min, c.low());
            max = Math.max(max, c.high());
        }
        if (Double.isFinite(livePrice) && rightOffset == 0) {
            min = Math.min(min, livePrice);
            max = Math.max(max, livePrice);
        }
        double range = max - min;
        if (range <= 0) {
            range = Math.max(1e-8, max * 0.01);
        }
        double pad = range * 0.08;
        targetMinPrice = min - pad;
        targetMaxPrice = max + pad;
        if (!boundsInitialized) {
            animMinPrice = targetMinPrice;
            animMaxPrice = targetMaxPrice;
            boundsInitialized = true;
        }
    }

    private void stepAnimation() {
        if (!boundsInitialized) {
            return;
        }
        double diffMin = targetMinPrice - animMinPrice;
        double diffMax = targetMaxPrice - animMaxPrice;
        double threshold = Math.max(1e-10, (targetMaxPrice - targetMinPrice) * 0.0005);
        if (Math.abs(diffMin) > threshold || Math.abs(diffMax) > threshold) {
            animMinPrice += diffMin * 0.22;
            animMaxPrice += diffMax * 0.22;
            repaint();
        } else {
            animMinPrice = targetMinPrice;
            animMaxPrice = targetMaxPrice;
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        g2.setColor(BinanceTheme.BG_PRIMARY);
        g2.fillRect(0, 0, w, h);

        int plotW = w - PAD_LEFT - PAD_RIGHT;
        int plotH = h - PAD_TOP - PAD_BOTTOM;
        if (plotW <= 40 || plotH <= 40) {
            g2.dispose();
            return;
        }

        List<Candle> slice = getVisibleSlice();
        if (slice.isEmpty()) {
            drawEmptyMessage(g2, w, h);
            g2.dispose();
            return;
        }

        int priceH = (int) (plotH * (1.0 - VOLUME_SECTION_RATIO));
        int volTop = PAD_TOP + priceH + 8;
        int volH = Math.max(20, plotH - priceH - 8);

        double minP = animMinPrice;
        double maxP = animMaxPrice;
        if (maxP <= minP) {
            maxP = minP + 1.0;
        }

        drawGridAndAxes(g2, slice, plotW, priceH, volTop, volH, minP, maxP);
        drawVolumes(g2, slice, plotW, volTop, volH);
        if (chartType == ChartType.CANDLESTICK) {
            drawCandlesticks(g2, slice, plotW, priceH, minP, maxP);
        } else {
            drawLineChart(g2, slice, plotW, priceH, minP, maxP);
        }
        drawCurrentPriceLine(g2, plotW, priceH, minP, maxP);
        drawCrosshairAndTooltip(g2, slice, plotW, plotH, priceH, minP, maxP);

        g2.dispose();
    }

    private void drawEmptyMessage(Graphics2D g2, int w, int h) {
        g2.setColor(BinanceTheme.TEXT_SECONDARY);
        g2.setFont(BinanceTheme.FONT_SUBTITLE);
        FontMetrics fm = g2.getFontMetrics();
        String msg = emptyStateMessage.isEmpty() ? "Нет данных" : emptyStateMessage;
        g2.drawString(msg, (w - fm.stringWidth(msg)) / 2, h / 2);
    }

    private void drawGridAndAxes(
            Graphics2D g2, List<Candle> slice, int plotW, int priceH,
            int volTop, int volH, double minP, double maxP
    ) {
        int horizontalLines = 6;
        g2.setFont(BinanceTheme.FONT_MONO);
        FontMetrics fm = g2.getFontMetrics();

        for (int i = 0; i <= horizontalLines; i++) {
            double ratio = (double) i / horizontalLines;
            int y = PAD_TOP + (int) Math.round(ratio * priceH);
            g2.setColor(BinanceTheme.GRID_LINE);
            g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);

            double priceAtLine = maxP - ratio * (maxP - minP);
            String label = MarketDataFormatter.formatPrice(priceAtLine);
            g2.setColor(BinanceTheme.TEXT_SECONDARY);
            g2.drawString(label, PAD_LEFT + plotW + 8, y + fm.getAscent() / 2 - 1);
        }

        // Subtle separator above volume area
        g2.setColor(BinanceTheme.BORDER_SUBTLE);
        g2.drawLine(PAD_LEFT, volTop - 4, PAD_LEFT + plotW, volTop - 4);
        g2.drawLine(PAD_LEFT + plotW, PAD_TOP, PAD_LEFT + plotW, volTop + volH);
        g2.drawLine(PAD_LEFT, volTop + volH, PAD_LEFT + plotW, volTop + volH);

        int verticalLines = Math.min(7, Math.max(2, slice.size() / 10));
        double stepX = (double) plotW / slice.size();
        for (int i = 1; i < verticalLines; i++) {
            int idx = (int) Math.round((double) i * (slice.size() - 1) / verticalLines);
            int x = PAD_LEFT + (int) Math.round((idx + 0.5) * stepX);
            g2.setColor(BinanceTheme.GRID_LINE);
            g2.drawLine(x, PAD_TOP, x, volTop + volH);

            String timeLabel = MarketDataFormatter.formatTimestamp(slice.get(idx).openTime(), timeframe, zoneId);
            int lw = fm.stringWidth(timeLabel);
            g2.setColor(BinanceTheme.TEXT_SECONDARY);
            g2.drawString(timeLabel, x - lw / 2, volTop + volH + 18);
        }
    }

    private void drawVolumes(Graphics2D g2, List<Candle> slice, int plotW, int volTop, int volH) {
        double maxVol = 0.0;
        for (Candle c : slice) {
            maxVol = Math.max(maxVol, c.volume());
        }
        if (maxVol <= 0) {
            return;
        }
        double stepX = (double) plotW / slice.size();
        int barW = Math.max(1, (int) Math.floor(stepX * 0.68));
        for (int i = 0; i < slice.size(); i++) {
            Candle c = slice.get(i);
            int barH = Math.max(1, (int) Math.round((c.volume() / maxVol) * (volH - 4)));
            int cx = PAD_LEFT + (int) Math.round((i + 0.5) * stepX);
            int x = cx - barW / 2;
            int y = volTop + volH - barH;
            g2.setColor(c.isBullish() ? BinanceTheme.BULL_GREEN_ALPHA : BinanceTheme.BEAR_RED_ALPHA);
            g2.fillRect(x, y, barW, barH);
        }
    }

    private void drawCandlesticks(
            Graphics2D g2, List<Candle> slice, int plotW, int priceH, double minP, double maxP
    ) {
        double stepX = (double) plotW / slice.size();
        int bodyW = Math.max(2, (int) Math.floor(stepX * 0.66));

        for (int i = 0; i < slice.size(); i++) {
            Candle c = slice.get(i);
            Color color = c.isBullish() ? BinanceTheme.BULL_GREEN : BinanceTheme.BEAR_RED;
            int cx = PAD_LEFT + (int) Math.round((i + 0.5) * stepX);

            int yHigh = priceToY(c.high(), priceH, minP, maxP);
            int yLow = priceToY(c.low(), priceH, minP, maxP);
            int yOpen = priceToY(c.open(), priceH, minP, maxP);
            int yClose = priceToY(c.close(), priceH, minP, maxP);

            g2.setColor(color);
            g2.drawLine(cx, yHigh, cx, yLow);

            int top = Math.min(yOpen, yClose);
            int bodyH = Math.max(2, Math.abs(yClose - yOpen));
            g2.fillRect(cx - bodyW / 2, top, bodyW, bodyH);
        }
    }

    private void drawLineChart(
            Graphics2D g2, List<Candle> slice, int plotW, int priceH, double minP, double maxP
    ) {
        double stepX = (double) plotW / slice.size();
        Path2D linePath = new Path2D.Double();
        Path2D areaPath = new Path2D.Double();

        for (int i = 0; i < slice.size(); i++) {
            double x = PAD_LEFT + (i + 0.5) * stepX;
            double y = priceToY(slice.get(i).close(), priceH, minP, maxP);
            if (i == 0) {
                linePath.moveTo(x, y);
                areaPath.moveTo(x, PAD_TOP + priceH);
                areaPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                areaPath.lineTo(x, y);
            }
            if (i == slice.size() - 1) {
                areaPath.lineTo(x, PAD_TOP + priceH);
                areaPath.closePath();
            }
        }

        g2.setPaint(new GradientPaint(
                0, PAD_TOP, new Color(240, 185, 11, 75),
                0, PAD_TOP + priceH, new Color(240, 185, 11, 5)
        ));
        g2.fill(areaPath);

        Stroke oldStroke = g2.getStroke();
        g2.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(BinanceTheme.ACCENT_GOLD);
        g2.draw(linePath);
        g2.setStroke(oldStroke);
    }

    private void drawCurrentPriceLine(Graphics2D g2, int plotW, int priceH, double minP, double maxP) {
        if (!Double.isFinite(livePrice) || candles.isEmpty()) {
            return;
        }
        int y = priceToY(livePrice, priceH, minP, maxP);
        y = Math.max(PAD_TOP, Math.min(PAD_TOP + priceH, y));

        Color tagColor = candles.getLast().isBullish() ? BinanceTheme.BULL_GREEN : BinanceTheme.BEAR_RED;
        Stroke oldStroke = g2.getStroke();
        g2.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{4.0f, 4.0f}, 0.0f));
        g2.setColor(tagColor);
        g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);
        g2.setStroke(oldStroke);

        String priceText = MarketDataFormatter.formatPrice(livePrice);
        g2.setFont(BinanceTheme.FONT_MONO_BOLD);
        FontMetrics fm = g2.getFontMetrics();
        int boxW = Math.max(76, fm.stringWidth(priceText) + 12);
        int boxH = 20;
        int boxX = PAD_LEFT + plotW + 2;
        int boxY = y - boxH / 2;

        g2.setColor(tagColor);
        g2.fillRoundRect(boxX, boxY, boxW, boxH, 4, 4);
        g2.setColor(Color.WHITE);
        g2.drawString(priceText, boxX + 6, boxY + 14);
    }

    private void drawCrosshairAndTooltip(
            Graphics2D g2, List<Candle> slice, int plotW, int plotH, int priceH, double minP, double maxP
    ) {
        if (mouseX < PAD_LEFT || mouseX > PAD_LEFT + plotW || mouseY < PAD_TOP || mouseY > PAD_TOP + plotH) {
            // Still render latest candle OHLCV summary at top-left
            drawOhlcvLegend(g2, slice.getLast());
            return;
        }

        double stepX = (double) plotW / slice.size();
        int idx = (int) Math.floor((mouseX - PAD_LEFT) / stepX);
        idx = Math.max(0, Math.min(slice.size() - 1, idx));
        Candle hovered = slice.get(idx);
        int snapX = PAD_LEFT + (int) Math.round((idx + 0.5) * stepX);

        Stroke oldStroke = g2.getStroke();
        g2.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10.0f, new float[]{3.0f, 3.0f}, 0.0f));
        g2.setColor(BinanceTheme.TEXT_SECONDARY);
        g2.drawLine(snapX, PAD_TOP, snapX, PAD_TOP + plotH);
        g2.drawLine(PAD_LEFT, mouseY, PAD_LEFT + plotW, mouseY);
        g2.setStroke(oldStroke);

        // Price pill on Y axis for cursor
        if (mouseY <= PAD_TOP + priceH) {
            double hoverPrice = maxP - ((double) (mouseY - PAD_TOP) / priceH) * (maxP - minP);
            String pStr = MarketDataFormatter.formatPrice(hoverPrice);
            g2.setFont(BinanceTheme.FONT_MONO);
            FontMetrics fm = g2.getFontMetrics();
            int bw = Math.max(76, fm.stringWidth(pStr) + 12);
            g2.setColor(BinanceTheme.BG_ELEVATED);
            g2.fillRoundRect(PAD_LEFT + plotW + 2, mouseY - 10, bw, 20, 4, 4);
            g2.setColor(BinanceTheme.TEXT_PRIMARY);
            g2.drawString(pStr, PAD_LEFT + plotW + 8, mouseY + 4);
        }

        // Time pill on X axis for cursor
        String timeStr = MarketDataFormatter.formatTooltipTimestamp(hovered.openTime(), zoneId);
        g2.setFont(BinanceTheme.FONT_MONO);
        FontMetrics fm = g2.getFontMetrics();
        int tw = fm.stringWidth(timeStr) + 14;
        int tx = Math.max(PAD_LEFT, Math.min(PAD_LEFT + plotW - tw, snapX - tw / 2));
        g2.setColor(BinanceTheme.BG_ELEVATED);
        g2.fillRoundRect(tx, PAD_TOP + plotH + 4, tw, 20, 4, 4);
        g2.setColor(BinanceTheme.TEXT_PRIMARY);
        g2.drawString(timeStr, tx + 7, PAD_TOP + plotH + 18);

        drawOhlcvLegend(g2, hovered);
    }

    private void drawOhlcvLegend(Graphics2D g2, Candle c) {
        String timeStr = MarketDataFormatter.formatTooltipTimestamp(c.openTime(), zoneId);
        double pct = c.open() > 0 ? ((c.close() - c.open()) / c.open()) * 100.0 : 0.0;
        String legend = String.format(
                "%s   O: %s   H: %s   L: %s   C: %s (%s)   Vol: %s",
                timeStr,
                MarketDataFormatter.formatPrice(c.open()),
                MarketDataFormatter.formatPrice(c.high()),
                MarketDataFormatter.formatPrice(c.low()),
                MarketDataFormatter.formatPrice(c.close()),
                MarketDataFormatter.formatPercent(pct),
                MarketDataFormatter.formatCompactVolume(c.volume())
        );

        g2.setFont(BinanceTheme.FONT_MONO);
        FontMetrics fm = g2.getFontMetrics();
        int boxW = Math.min(getWidth() - PAD_LEFT - PAD_RIGHT - 8, fm.stringWidth(legend) + 16);
        g2.setColor(new Color(30, 35, 41, 215));
        g2.fillRoundRect(PAD_LEFT, 8, boxW, 22, 6, 6);
        g2.setColor(c.isBullish() ? BinanceTheme.BULL_GREEN : BinanceTheme.BEAR_RED);
        g2.drawString(legend, PAD_LEFT + 8, 23);
    }

    private int priceToY(double price, int priceH, double minP, double maxP) {
        double ratio = (maxP - price) / (maxP - minP);
        return PAD_TOP + (int) Math.round(ratio * priceH);
    }
}
