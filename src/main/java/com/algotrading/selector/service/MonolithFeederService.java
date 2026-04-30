package com.algotrading.selector.service;

import com.algotrading.selector.dto.IntradaySymbolDTO;

import java.util.List;

public interface MonolithFeederService {

    /**
     * Push the selected shortlist to the monolith via POST /api/symbols/replace.
     * Returns true if the push succeeded.
     */
    boolean push(List<IntradaySymbolDTO> symbols);

    /** Whether the monolith is currently reachable. */
    boolean isMonolithReachable();
}
