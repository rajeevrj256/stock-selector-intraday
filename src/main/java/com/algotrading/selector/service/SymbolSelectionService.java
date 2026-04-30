package com.algotrading.selector.service;

import com.algotrading.selector.dto.IntradaySymbolDTO;
import com.algotrading.selector.dto.StockScoreDTO;

import java.util.List;

public interface SymbolSelectionService {

    /**
     * Full universe scan: score all base-universe stocks, pick top N.
     * Called once at morning open (~9:30 IST).
     */
    List<StockScoreDTO> runMorningScan();

    /**
     * Re-rank the current shortlist only (faster).
     * Called every 30 min during the trading day.
     */
    List<StockScoreDTO> rerank();

    /** Return the current active shortlist from DB. */
    List<IntradaySymbolDTO> getActiveSymbols();

    /** Return only the symbol strings (for scan consumers). */
    List<String> getSymbolsForScan();

    /** Atomically replace the shortlist with an externally supplied list. */
    void replaceSymbols(List<IntradaySymbolDTO> symbols, String source);

    /** Force refresh from DB (clears any in-memory cache). */
    void refreshCache();
}
