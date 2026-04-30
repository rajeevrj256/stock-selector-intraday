package com.algotrading.selector.service.impl;

import com.algotrading.selector.config.SelectorProperties;
import com.algotrading.selector.dto.CandleDTO;
import com.algotrading.selector.dto.StockScoreDTO;
import com.algotrading.selector.service.DataFeedService;
import com.algotrading.selector.service.ScoringService;
import com.algotrading.selector.util.MarketHours;
import com.algotrading.selector.util.TechnicalIndicators;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoringServiceImpl implements ScoringService {

    private final DataFeedService dataFeed;
    private final SelectorProperties props;

    @Override
    public StockScoreDTO score(String symbol) {
        try {
            List<CandleDTO> daily    = dataFeed.getDailyCandles(symbol, props.getCandleDays());
            List<CandleDTO> intraday = dataFeed.getIntradayCandles(symbol);

            if (daily.size() < 15 || intraday.isEmpty()) {
                return filtered(symbol, "insufficient data");
            }

            // ---- Raw metrics ----
            double atr14       = TechnicalIndicators.atr(daily, 14);
            double prevClose   = daily.get(daily.size() - 1).getClose();
            double atrPct      = prevClose > 0 ? atr14 / prevClose * 100.0 : 0;

            double avg20dVol   = TechnicalIndicators.avgVolume(daily, 20);
            long   todayRawVol = TechnicalIndicators.totalVolume(intraday);
            double annFactor   = MarketHours.volumeAnnualizationFactor();
            double projectedVol = todayRawVol * annFactor;
            double relVol      = avg20dVol > 0 ? projectedVol / avg20dVol : 0;

            double currentPrice = intraday.get(intraday.size() - 1).getClose();
            double todayOpen    = intraday.get(0).getOpen();
            double gapPct       = prevClose > 0 ? Math.abs(todayOpen - prevClose) / prevClose * 100.0 : 0;

            // First 15-min range (3 bars × 5 min)
            double firstRangePct = TechnicalIndicators.firstBarRangePct(intraday, 3);

            double vwap       = TechnicalIndicators.vwap(intraday);
            double vwapDevPct = vwap > 0 ? Math.abs(currentPrice - vwap) / vwap * 100.0 : 0;

            double turnoverCrore = (todayRawVol * currentPrice) / 1e7;

            // ---- Hard filters ----
            if (relVol < props.getMinRelVol()) {
                return filtered(symbol, String.format("relVol=%.2f < %.2f", relVol, props.getMinRelVol()));
            }
            if (atrPct < props.getMinAtrPct()) {
                return filtered(symbol, String.format("ATR%%=%.2f%% < %.2f%%", atrPct, props.getMinAtrPct()));
            }
            if (atrPct > props.getMaxAtrPct()) {
                return filtered(symbol, String.format("ATR%%=%.2f%% > %.2f%% (too volatile)", atrPct, props.getMaxAtrPct()));
            }
            if (turnoverCrore < props.getMinTurnoverCrore()) {
                return filtered(symbol, String.format("turnover=%.1f Cr < %.1f Cr", turnoverCrore, props.getMinTurnoverCrore()));
            }

            // ---- Component scores (0–100) ----
            // relVol: 1.5x=0, 3x=100 (linear beyond min)
            double relVolScore = normalize(relVol - props.getMinRelVol(), 0, 1.5) * 100;

            // ATR%: sweet spot 2%–3%, score drops away from centre
            double atrMid = (props.getMinAtrPct() + props.getMaxAtrPct()) / 2.0;
            double atrHalf = (props.getMaxAtrPct() - props.getMinAtrPct()) / 2.0;
            double atrScore = (1.0 - Math.abs(atrPct - atrMid) / atrHalf) * 100;
            atrScore = Math.max(0, atrScore);

            // Movement: combined gap + range + vwap deviation
            double movementRaw = (gapPct + firstRangePct + vwapDevPct) / 3.0;
            double movementScore = normalize(movementRaw, 0, 5.0) * 100;

            // Liquidity: log scale, 50 Cr=0, 500 Cr=50, 5000 Cr=100
            double liquidityScore = normalize(Math.log10(Math.max(turnoverCrore, 1)), 0, Math.log10(5000)) * 100;

            // ---- Composite ----
            double composite = relVolScore   * props.getWeightRelVol()
                             + atrScore      * props.getWeightAtr()
                             + movementScore * props.getWeightMovement()
                             + liquidityScore * props.getWeightLiquidity();

            return StockScoreDTO.builder()
                    .symbol(symbol)
                    .relativeVolume(round(relVol))
                    .atrPct(round(atrPct))
                    .gapPct(round(gapPct))
                    .firstRangePct(round(firstRangePct))
                    .vwapDevPct(round(vwapDevPct))
                    .turnoverCrore(round(turnoverCrore))
                    .relVolScore(round(relVolScore))
                    .atrScore(round(atrScore))
                    .movementScore(round(movementScore))
                    .liquidityScore(round(liquidityScore))
                    .compositeScore(round(composite))
                    .passedFilters(true)
                    .build();

        } catch (Exception e) {
            log.warn("Scoring error for {}: {}", symbol, e.getMessage());
            return filtered(symbol, "exception: " + e.getMessage());
        }
    }

    @Override
    public List<StockScoreDTO> scoreBatch(List<String> symbols) {
        List<StockScoreDTO> results = new ArrayList<>();
        for (String symbol : symbols) {
            results.add(score(symbol));
            if (props.getBatchSymbolDelayMs() > 0) {
                try { Thread.sleep(props.getBatchSymbolDelayMs()); } catch (InterruptedException ignored) {}
            }
        }
        return results;
    }

    private static StockScoreDTO filtered(String symbol, String reason) {
        return StockScoreDTO.builder()
                .symbol(symbol)
                .passedFilters(false)
                .filterReason(reason)
                .build();
    }

    /** Clamp value between 0 and 1 linearly scaled from [0, max]. */
    private static double normalize(double value, double min, double max) {
        if (max <= min) return 0;
        return Math.min(1.0, Math.max(0, (value - min) / (max - min)));
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
