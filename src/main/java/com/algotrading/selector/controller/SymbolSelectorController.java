package com.algotrading.selector.controller;

import com.algotrading.selector.dto.ApiResponse;
import com.algotrading.selector.dto.IntradaySymbolDTO;
import com.algotrading.selector.dto.StockScoreDTO;
import com.algotrading.selector.entity.ScoringRunEntity;
import com.algotrading.selector.repository.ScoringRunRepository;
import com.algotrading.selector.service.SymbolSelectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Exposes the same contract as IntradaySymbolController in the monolith
 * so the monolith can pull from this service instead of receiving a push.
 *
 * Also exposes selector-specific endpoints for triggering scans and viewing history.
 */
@Slf4j
@RestController
@RequestMapping("/api/symbols")
@RequiredArgsConstructor
public class SymbolSelectorController {

    private final SymbolSelectionService selectionService;
    private final ScoringRunRepository scoringRunRepo;

    /** Symbol strings ready for scan — primary consumer endpoint. */
    @GetMapping("/resolved")
    public ResponseEntity<ApiResponse<List<String>>> resolved() {
        return ResponseEntity.ok(ApiResponse.ok(selectionService.getSymbolsForScan()));
    }

    /** Full metadata snapshot of the active shortlist. */
    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<IntradaySymbolDTO>>> active() {
        return ResponseEntity.ok(ApiResponse.ok(selectionService.getActiveSymbols()));
    }

    /**
     * Atomically replace the shortlist with an externally supplied list.
     * Compatible with: POST /api/symbols/replace?source=external-updater on the monolith.
     */
    @PostMapping("/replace")
    public ResponseEntity<ApiResponse<Void>> replace(
            @RequestParam(defaultValue = "external-updater") String source,
            @RequestBody List<IntradaySymbolDTO> symbols) {
        selectionService.replaceSymbols(symbols, source);
        return ResponseEntity.ok(ApiResponse.ok("Replaced with " + symbols.size() + " symbols", null));
    }

    /** Force-refresh the in-memory symbol cache from DB. */
    @PostMapping("/cache/refresh")
    public ResponseEntity<ApiResponse<Void>> refreshCache() {
        selectionService.refreshCache();
        return ResponseEntity.ok(ApiResponse.ok("Cache refreshed", null));
    }

    // ---- Selector-specific endpoints ----

    /** Trigger a full universe morning scan immediately (for testing / manual override). */
    @PostMapping("/scan/morning")
    public ResponseEntity<ApiResponse<List<StockScoreDTO>>> triggerMorningScan() {
        log.info("Manual morning scan triggered via API");
        List<StockScoreDTO> result = selectionService.runMorningScan();
        return ResponseEntity.ok(ApiResponse.ok("Morning scan complete", result));
    }

    /** Trigger an intraday re-rank immediately. */
    @PostMapping("/scan/rerank")
    public ResponseEntity<ApiResponse<List<StockScoreDTO>>> triggerRerank() {
        log.info("Manual rerank triggered via API");
        List<StockScoreDTO> result = selectionService.rerank();
        return ResponseEntity.ok(ApiResponse.ok("Rerank complete", result));
    }

    /** Last 10 scoring run logs. */
    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<ScoringRunEntity>>> history() {
        return ResponseEntity.ok(ApiResponse.ok(scoringRunRepo.findTop10ByOrderByRunAtDesc()));
    }
}
