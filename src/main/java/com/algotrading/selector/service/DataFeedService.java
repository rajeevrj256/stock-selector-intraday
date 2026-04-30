package com.algotrading.selector.service;

import com.algotrading.selector.dto.CandleDTO;

import java.util.List;
import java.util.Optional;

public interface DataFeedService {

    /** Daily OHLCV candles for the last {@code days} trading days. Used for ATR and avg volume. */
    List<CandleDTO> getDailyCandles(String symbol, int days);

    /** 5-minute intraday candles for today. Used for volume, VWAP, range. */
    List<CandleDTO> getIntradayCandles(String symbol);

    /** Last traded price. */
    Optional<Double> getLastPrice(String symbol);

    /** Whether the data feed is currently reachable. */
    boolean isAvailable();

    /** Evict cached data for a symbol. */
    void evictCache(String symbol);
}
