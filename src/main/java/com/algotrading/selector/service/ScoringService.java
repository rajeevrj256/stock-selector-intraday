package com.algotrading.selector.service;

import com.algotrading.selector.dto.StockScoreDTO;

import java.util.List;

public interface ScoringService {

    /**
     * Score a single symbol. Returns empty if data is unavailable.
     * Applies hard filters (relVol, ATR%, liquidity) before scoring.
     */
    StockScoreDTO score(String symbol);

    /**
     * Score a batch of symbols, skip failures, return all results (including filtered-out).
     * Adds a small delay between requests to avoid Yahoo Finance rate-limiting.
     */
    List<StockScoreDTO> scoreBatch(List<String> symbols);
}
