package com.algotrading.selector.service.impl;

import com.algotrading.selector.config.SelectorProperties;
import com.algotrading.selector.constants.BaseUniverse;
import com.algotrading.selector.dto.IntradaySymbolDTO;
import com.algotrading.selector.dto.StockScoreDTO;
import com.algotrading.selector.entity.IntradaySymbolEntity;
import com.algotrading.selector.repository.IntradaySymbolRepository;
import com.algotrading.selector.service.ScoringService;
import com.algotrading.selector.service.SymbolSelectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SymbolSelectionServiceImpl implements SymbolSelectionService {

    private final ScoringService scoringService;
    private final IntradaySymbolRepository symbolRepo;
    private final SelectorProperties props;

    // Simple in-memory cache for the resolved symbol list
    private volatile List<String> cachedSymbols = new ArrayList<>();
    private volatile long cacheUpdatedAt = 0;

    @Override
    @Transactional
    public List<StockScoreDTO> runMorningScan() {
        log.info("=== MORNING SCAN: scoring {} universe stocks ===", BaseUniverse.NIFTY_100.size());
        List<StockScoreDTO> scores = scoringService.scoreBatch(BaseUniverse.NIFTY_100);
        return selectAndPersist(scores, "MORNING_FULL");
    }

    @Override
    @Transactional
    public List<StockScoreDTO> rerank() {
        // Re-rank current shortlist + a buffer of buffered candidates
        List<String> current = symbolRepo.findEligibleSymbols(LocalDateTime.now());
        if (current.isEmpty()) {
            log.info("No active shortlist — running full scan instead");
            return runMorningScan();
        }

        // Expand to buffer (top N * multiplier from last morning scan via DB order)
        List<String> toRerank = current.size() <= props.getTopN() * props.getBufferMultiplier()
                ? current
                : current.subList(0, props.getTopN() * props.getBufferMultiplier());

        log.info("=== INTRADAY RERANK: scoring {} symbols ===", toRerank.size());
        List<StockScoreDTO> scores = scoringService.scoreBatch(toRerank);
        return selectAndPersist(scores, "INTRADAY_RERANK");
    }

    @Override
    public List<IntradaySymbolDTO> getActiveSymbols() {
        return symbolRepo.findEligible(LocalDateTime.now()).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Override
    public List<String> getSymbolsForScan() {
        long ttlMs = 30L * 60 * 1000;
        if (System.currentTimeMillis() - cacheUpdatedAt < ttlMs && !cachedSymbols.isEmpty()) {
            return cachedSymbols;
        }
        refreshCache();
        return cachedSymbols;
    }

    @Override
    @Transactional
    public void replaceSymbols(List<IntradaySymbolDTO> symbols, String source) {
        symbolRepo.deleteAllJpql();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime validUntil = now.plusHours(props.getSymbolValidHours() + 1);
        List<IntradaySymbolEntity> entities = new ArrayList<>();
        for (IntradaySymbolDTO dto : symbols) {
            entities.add(IntradaySymbolEntity.builder()
                    .symbol(dto.getSymbol().toUpperCase())
                    .source(source)
                    .score(dto.getScore())
                    .active(true)
                    .notes(dto.getNotes())
                    .selectedAt(now)
                    .validUntil(validUntil)
                    .build());
        }
        symbolRepo.saveAll(entities);
        refreshCache();
        log.info("Replaced symbol list with {} symbols from source={}", entities.size(), source);
    }

    @Override
    public void refreshCache() {
        cachedSymbols = symbolRepo.findEligibleSymbols(LocalDateTime.now());
        cacheUpdatedAt = System.currentTimeMillis();
        log.debug("Symbol cache refreshed: {}", cachedSymbols);
    }

    // ---- private ----

    private List<StockScoreDTO> selectAndPersist(List<StockScoreDTO> allScores, String runType) {
        List<StockScoreDTO> passed = allScores.stream()
                .filter(StockScoreDTO::isPassedFilters)
                .sorted(Comparator.comparingDouble(StockScoreDTO::getCompositeScore).reversed())
                .collect(Collectors.toList());

        List<StockScoreDTO> selected = passed.size() > props.getTopN()
                ? passed.subList(0, props.getTopN())
                : passed;

        log.info("{}: {}/{} passed filters, selected top {}: {}",
                runType, passed.size(), allScores.size(), selected.size(),
                selected.stream().map(StockScoreDTO::getSymbol).collect(Collectors.joining(",")));

        persistSelected(selected, runType.toLowerCase());
        return selected;
    }

    private void persistSelected(List<StockScoreDTO> selected, String source) {
        LocalDateTime now       = LocalDateTime.now();
        LocalDateTime validUntil = now.plusHours(props.getSymbolValidHours());

        List<String> symbols = new ArrayList<>();
        for (StockScoreDTO s : selected) {
            String notes = String.format(
                    "relVol=%.2f atrPct=%.2f%% gap=%.2f%% range=%.2f%% turnover=%.1fCr",
                    s.getRelativeVolume(), s.getAtrPct(), s.getGapPct(),
                    s.getFirstRangePct(), s.getTurnoverCrore());

            // Upsert: INSERT if new (created_at = NOW()), UPDATE if already present
            // (created_at stays unchanged — preserves original first-selection time)
            symbolRepo.upsert(s.getSymbol(), source, s.getCompositeScore(),
                    notes, now, validUntil);
            symbols.add(s.getSymbol());
        }

        // Remove stocks that were in the last shortlist but didn't make it this cycle
        if (!symbols.isEmpty()) {
            symbolRepo.deleteSymbolsNotIn(symbols);
        }

        refreshCache();
    }

    private IntradaySymbolDTO toDto(IntradaySymbolEntity e) {
        return IntradaySymbolDTO.builder()
                .id(e.getId())
                .symbol(e.getSymbol())
                .source(e.getSource())
                .score(e.getScore())
                .active(e.isActive())
                .notes(e.getNotes())
                .selectedAt(e.getSelectedAt())
                .validUntil(e.getValidUntil())
                .build();
    }
}
