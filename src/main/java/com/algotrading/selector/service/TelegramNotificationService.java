package com.algotrading.selector.service;

import com.algotrading.selector.dto.StockScoreDTO;

import java.util.List;

public interface TelegramNotificationService {

    /** Full morning scan summary — all selected stocks with scores. */
    void sendMorningScanSummary(List<StockScoreDTO> selected, long durationMs);

    /** Re-rank summary — only sends if shortlist changed. */
    void sendRerankSummary(List<StockScoreDTO> selected, List<String> previous, long durationMs);

    /** Alert when no stocks pass filters. */
    void sendNoStocksAlert();

    /** Raw message — for ad-hoc use. */
    void send(String message);

    boolean isConfigured();
}
