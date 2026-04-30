package com.algotrading.selector.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "selector")
public class SelectorProperties {

    /** Max symbols to emit as the final shortlist. */
    private int topN = 15;

    /** Minimum relative volume (today projected / 20d avg) to pass filter. */
    private double minRelVol = 1.5;

    /** Minimum ATR% to pass filter (avoid dead stocks). */
    private double minAtrPct = 1.0;

    /** Maximum ATR% to pass filter (avoid extreme movers). */
    private double maxAtrPct = 4.0;

    /** Minimum turnover in Crore INR to ensure liquidity. */
    private double minTurnoverCrore = 50.0;

    /** Number of daily candles to fetch for ATR(14) and 20-day avg volume. */
    private int candleDays = 25;

    /** Number of buffer stocks to keep for re-ranking (topN * bufferMultiplier). */
    private int bufferMultiplier = 2;

    /** Weight for relative volume in composite score (0-1). */
    private double weightRelVol = 0.30;

    /** Weight for ATR% score in composite score (0-1). */
    private double weightAtr = 0.25;

    /** Weight for price movement score in composite score (0-1). */
    private double weightMovement = 0.25;

    /** Weight for liquidity score in composite score (0-1). */
    private double weightLiquidity = 0.20;

    /**
     * Extra delay between scoring each symbol in a batch (ms).
     * Groww already throttles per-request via groww.min-request-gap-ms.
     * Set this to 0 to rely solely on Groww's own throttle.
     */
    private int batchSymbolDelayMs = 0;

    /** How long a selected symbol stays valid (in hours) before it expires from the table. */
    private int symbolValidHours = 8;
}
