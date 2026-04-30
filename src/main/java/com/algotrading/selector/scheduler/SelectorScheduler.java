package com.algotrading.selector.scheduler;

import com.algotrading.selector.config.MonolithProperties;
import com.algotrading.selector.dto.IntradaySymbolDTO;
import com.algotrading.selector.dto.StockScoreDTO;
import com.algotrading.selector.entity.ScoringRunEntity;
import com.algotrading.selector.repository.ScoringRunRepository;
import com.algotrading.selector.service.MonolithFeederService;
import com.algotrading.selector.service.SymbolSelectionService;
import com.algotrading.selector.service.TelegramNotificationService;
import com.algotrading.selector.util.MarketHours;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class SelectorScheduler {

    private final SymbolSelectionService      selectionService;
    private final MonolithFeederService       monolithFeeder;
    private final TelegramNotificationService telegram;
    private final ScoringRunRepository        scoringRunRepo;
    private final MonolithProperties          monolithProps;

    private final AtomicBoolean    startupScanDone  = new AtomicBoolean(false);
    private volatile List<String>  previousShortlist = Collections.emptyList();

    /**
     * Runs once on startup (async so it doesn't block Spring context init).
     * Immediately populates the shortlist if the app starts inside market hours.
     */
    @Async
    @EventListener(ContextRefreshedEvent.class)
    public void onStartup() {
        if (!startupScanDone.compareAndSet(false, true)) return;
        if (!MarketHours.isScanWindow()) {
            log.info("App started outside market hours — first scan fires at 09:30 IST on next trading day");
            return;
        }
        log.info("App started inside market hours — running immediate startup scan");
        runSelectionCycle();
    }

    /**
     * Fires at :00 and :30 of every hour 9–15 IST, Mon–Fri.
     * Before 10:00 → full universe scan.
     * After  10:00 → re-rank current shortlist only.
     */
    @Scheduled(cron = "0 0/30 9-15 * * MON-FRI", zone = "Asia/Kolkata")
    public void runSelectionCycle() {
        if (!MarketHours.isScanWindow()) {
            log.debug("Outside scan window, skipping");
            return;
        }

        long    start    = System.currentTimeMillis();
        boolean morning  = MarketHours.isMorningScan();
        String  runType  = morning ? "MORNING_FULL" : "INTRADAY_RERANK";

        log.info("--- Selection cycle starting: {} ---", runType);

        List<StockScoreDTO> selected;
        try {
            selected = morning ? selectionService.runMorningScan() : selectionService.rerank();
        } catch (Exception e) {
            log.error("Selection cycle failed ({}): {}", runType, e.getMessage(), e);
            return;
        }

        long durationMs = System.currentTimeMillis() - start;

        // ── Telegram notifications ────────────────────────────────────────────
        if (selected.isEmpty()) {
            telegram.sendNoStocksAlert();
        } else if (morning) {
            telegram.sendMorningScanSummary(selected, durationMs);
        } else {
            telegram.sendRerankSummary(selected, previousShortlist, durationMs);
        }

        // Update previous shortlist for next diff
        previousShortlist = selected.stream()
                .map(StockScoreDTO::getSymbol)
                .collect(Collectors.toList());

        // ── Optional push to monolith ─────────────────────────────────────────
        boolean pushed = false;
        if (monolithProps.isPushEnabled() && !selected.isEmpty()) {
            List<IntradaySymbolDTO> dtos = selectionService.getActiveSymbols();
            pushed = monolithFeeder.push(dtos);
        }

        logRun(runType, selected, durationMs, pushed);
        log.info("--- Selection cycle done: {} symbols in {}ms ---", selected.size(), durationMs);
    }

    // ── private ───────────────────────────────────────────────────────────────

    private void logRun(String runType, List<StockScoreDTO> selected, long durationMs, boolean pushed) {
        String symbols = selected.stream()
                .map(StockScoreDTO::getSymbol)
                .collect(Collectors.joining(","));
        scoringRunRepo.save(ScoringRunEntity.builder()
                .runType(runType)
                .universeSize(runType.equals("MORNING_FULL")
                        ? com.algotrading.selector.constants.BaseUniverse.NIFTY_100.size()
                        : selected.size())
                .passedFilter(selected.size())
                .selectedCount(selected.size())
                .selectedSymbols(symbols)
                .durationMs(durationMs)
                .pushedToMonolith(pushed)
                .runAt(LocalDateTime.now())
                .build());
    }
}
