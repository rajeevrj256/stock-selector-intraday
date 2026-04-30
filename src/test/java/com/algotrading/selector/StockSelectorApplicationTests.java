package com.algotrading.selector;

import com.algotrading.selector.util.TechnicalIndicators;
import com.algotrading.selector.dto.CandleDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StockSelectorApplicationTests {

    @Test
    void atrCalculationIsCorrect() {
        // 5 candles: need 4 to compute ATR(3) with 1 prior close
        List<CandleDTO> candles = Arrays.asList(
                candle(100, 105, 98, 102, 1000),
                candle(102, 108, 100, 106, 1200),
                candle(106, 110, 104, 108, 1100),
                candle(108, 112, 106, 110, 1300),
                candle(110, 115, 108, 113, 1400)
        );
        double atr = TechnicalIndicators.atr(candles, 3);
        assertTrue(atr > 0, "ATR should be positive");
        assertTrue(atr < 10, "ATR should be within range for these candles");
    }

    @Test
    void avgVolumeCalculation() {
        List<CandleDTO> candles = Arrays.asList(
                candle(100, 105, 98, 102, 1000),
                candle(102, 108, 100, 106, 2000),
                candle(106, 110, 104, 108, 3000)
        );
        double avg = TechnicalIndicators.avgVolume(candles, 3);
        assertEquals(2000.0, avg, 0.01);
    }

    @Test
    void vwapCalculation() {
        List<CandleDTO> candles = Arrays.asList(
                candle(100, 104, 98, 102, 1000),
                candle(102, 106, 100, 104, 2000)
        );
        double vwap = TechnicalIndicators.vwap(candles);
        // TP1 = (104+98+102)/3 = 101.33, TP2 = (106+100+104)/3 = 103.33
        // VWAP = (101.33*1000 + 103.33*2000) / 3000 ≈ 102.67
        assertTrue(vwap > 101 && vwap < 104, "VWAP in expected range: " + vwap);
    }

    @Test
    void firstRangePctCalculation() {
        List<CandleDTO> candles = Arrays.asList(
                candle(100, 102, 98, 100, 1000),
                candle(100, 104, 97, 101, 1000),
                candle(101, 105, 96, 102, 1000)
        );
        // High=105, Low=96, Open=100 → range = 9, pct = 9%
        double rangePct = TechnicalIndicators.firstBarRangePct(candles, 3);
        assertEquals(9.0, rangePct, 0.01);
    }

    private CandleDTO candle(double open, double high, double low, double close, long volume) {
        return CandleDTO.builder()
                .time(LocalDateTime.now())
                .open(open).high(high).low(low).close(close).volume(volume)
                .build();
    }
}
