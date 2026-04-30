package com.algotrading.selector.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StockScoreDTO {

    private String symbol;

    // Raw metrics
    private double relativeVolume;     // today projected vol / avg 20d vol
    private double atrPct;            // ATR(14) as % of price
    private double gapPct;            // |open - prev_close| / prev_close * 100
    private double firstRangePct;     // first 15-min high-low range as % of price
    private double vwapDevPct;        // |price - vwap| / vwap * 100
    private double turnoverCrore;     // today volume * price / 1e7

    // Component scores (0–100 each)
    private double relVolScore;
    private double atrScore;
    private double movementScore;
    private double liquidityScore;

    // Final weighted composite score (0–100)
    private double compositeScore;

    // Whether all hard filters passed
    private boolean passedFilters;

    // Reason if filtered out
    private String filterReason;
}
