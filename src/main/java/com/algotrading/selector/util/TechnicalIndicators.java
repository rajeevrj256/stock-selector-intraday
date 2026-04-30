package com.algotrading.selector.util;

import com.algotrading.selector.dto.CandleDTO;

import java.util.List;

public final class TechnicalIndicators {

    private TechnicalIndicators() {}

    /**
     * Average True Range over the last {@code period} candles.
     * Requires at least period+1 candles (needs previous close).
     */
    public static double atr(List<CandleDTO> candles, int period) {
        if (candles == null || candles.size() < period + 1) return 0.0;

        double atrSum = 0;
        int start = candles.size() - period;
        for (int i = start; i < candles.size(); i++) {
            CandleDTO c = candles.get(i);
            CandleDTO prev = candles.get(i - 1);
            double hl = c.getHigh() - c.getLow();
            double hc = Math.abs(c.getHigh() - prev.getClose());
            double lc = Math.abs(c.getLow() - prev.getClose());
            atrSum += Math.max(hl, Math.max(hc, lc));
        }
        return atrSum / period;
    }

    /**
     * Simple average of the last {@code period} candle volumes.
     */
    public static double avgVolume(List<CandleDTO> candles, int period) {
        if (candles == null || candles.size() < period) return 0.0;
        long sum = 0;
        int start = candles.size() - period;
        for (int i = start; i < candles.size(); i++) {
            sum += candles.get(i).getVolume();
        }
        return (double) sum / period;
    }

    /**
     * Cumulative VWAP from candle list (intraday).
     * typical_price = (H + L + C) / 3
     */
    public static double vwap(List<CandleDTO> candles) {
        if (candles == null || candles.isEmpty()) return 0.0;
        double cumTPV = 0;
        long cumVol = 0;
        for (CandleDTO c : candles) {
            double tp = (c.getHigh() + c.getLow() + c.getClose()) / 3.0;
            cumTPV += tp * c.getVolume();
            cumVol += c.getVolume();
        }
        return cumVol == 0 ? 0.0 : cumTPV / cumVol;
    }

    /**
     * High-low range of the first {@code bars} candles as a % of the first open.
     */
    public static double firstBarRangePct(List<CandleDTO> candles, int bars) {
        if (candles == null || candles.isEmpty()) return 0.0;
        int limit = Math.min(bars, candles.size());
        double rangeHigh = candles.get(0).getHigh();
        double rangeLow  = candles.get(0).getLow();
        for (int i = 1; i < limit; i++) {
            rangeHigh = Math.max(rangeHigh, candles.get(i).getHigh());
            rangeLow  = Math.min(rangeLow,  candles.get(i).getLow());
        }
        double ref = candles.get(0).getOpen();
        if (ref == 0) return 0.0;
        return (rangeHigh - rangeLow) / ref * 100.0;
    }

    /**
     * Total volume across all candles in the list.
     */
    public static long totalVolume(List<CandleDTO> candles) {
        if (candles == null) return 0;
        long sum = 0;
        for (CandleDTO c : candles) sum += c.getVolume();
        return sum;
    }
}
