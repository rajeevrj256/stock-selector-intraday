package com.algotrading.selector.service.impl;

import com.algotrading.selector.dto.StockScoreDTO;
import com.algotrading.selector.service.TelegramNotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class TelegramNotificationServiceImpl implements TelegramNotificationService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy");
    private static final String API = "https://api.telegram.org/bot";

    @Value("${notification.telegram.bot-token:}")
    private String botToken;

    @Value("${notification.telegram.chat-id:}")
    private String chatId;

    private final RestTemplate restTemplate;

    public TelegramNotificationServiceImpl(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    @Override
    public void sendMorningScanSummary(List<StockScoreDTO> selected, long durationMs) {
        if (!isConfigured()) return;

        LocalDateTime now = LocalDateTime.now();
        StringBuilder sb = new StringBuilder();
        sb.append("<b>📊 Morning Scan — ").append(now.format(DATE_FMT)).append("</b>\n");
        sb.append("<i>").append(now.format(TIME_FMT)).append(" IST  |  ")
          .append(selected.size()).append(" stocks selected  |  ")
          .append(durationMs / 1000).append("s</i>\n");
        sb.append("━━━━━━━━━━━━━━━━━━━━━━\n");

        for (int i = 0; i < selected.size(); i++) {
            StockScoreDTO s = selected.get(i);
            sb.append(String.format(
                "<b>%2d. %-12s</b>  score <b>%.0f</b>\n" +
                "    relVol <code>%.1fx</code>  ATR <code>%.1f%%</code>  gap <code>%+.1f%%</code>  turn <code>%.0fCr</code>\n",
                i + 1, s.getSymbol(), s.getCompositeScore(),
                s.getRelativeVolume(), s.getAtrPct(), s.getGapPct(), s.getTurnoverCrore()));
        }

        sb.append("━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("<i>Filters: relVol≥1.5 | ATR 1-4% | turnover≥50Cr</i>");
        send(sb.toString());
    }

    @Override
    public void sendRerankSummary(List<StockScoreDTO> selected, List<String> previous, long durationMs) {
        if (!isConfigured()) return;

        Set<String> newSet  = selected.stream().map(StockScoreDTO::getSymbol).collect(Collectors.toSet());
        Set<String> prevSet = new HashSet<>(previous);

        List<String> added   = newSet.stream().filter(s -> !prevSet.contains(s)).sorted().collect(Collectors.toList());
        List<String> removed = prevSet.stream().filter(s -> !newSet.contains(s)).sorted().collect(Collectors.toList());

        // Skip notification if shortlist is identical
        if (added.isEmpty() && removed.isEmpty()) {
            log.debug("[Telegram] Rerank: no change in shortlist, skipping notification");
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        StringBuilder sb = new StringBuilder();
        sb.append("<b>🔄 Re-rank — ").append(now.format(TIME_FMT)).append(" IST</b>\n");

        if (!added.isEmpty()) {
            sb.append("✅ <b>Added:</b> ").append(String.join(", ", added)).append("\n");
        }
        if (!removed.isEmpty()) {
            sb.append("❌ <b>Removed:</b> ").append(String.join(", ", removed)).append("\n");
        }

        sb.append("━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("<b>Current shortlist:</b>\n");
        for (StockScoreDTO s : selected) {
            sb.append(String.format("  • <b>%-12s</b> score <b>%.0f</b>  relVol <code>%.1fx</code>\n",
                    s.getSymbol(), s.getCompositeScore(), s.getRelativeVolume()));
        }
        send(sb.toString());
    }

    @Override
    public void sendNoStocksAlert() {
        if (!isConfigured()) return;
        send("⚠️ <b>Stock Selector Alert</b>\n" +
             "No stocks passed filters at " + LocalDateTime.now().format(TIME_FMT) + " IST.\n" +
             "<i>Monolith will use fallback symbol list.</i>");
    }

    @Override
    public void send(String message) {
        if (!isConfigured()) {
            log.debug("[Telegram] Not configured, skipping message");
            return;
        }
        try {
            String url = API + botToken + "/sendMessage";

            Map<String, Object> body = new HashMap<>();
            body.put("chat_id",    chatId);
            body.put("text",       message);
            body.put("parse_mode", "HTML");
            body.put("disable_web_page_preview", true);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            ResponseEntity<String> resp = restTemplate.exchange(
                    url, HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    String.class);

            if (!resp.getStatusCode().is2xxSuccessful()) {
                log.warn("[Telegram] Send failed: {}", resp.getBody());
            }
        } catch (Exception e) {
            log.warn("[Telegram] Send error: {}", e.getMessage());
        }
    }

    @Override
    public boolean isConfigured() {
        return botToken != null && !botToken.trim().isEmpty()
            && chatId   != null && !chatId.trim().isEmpty();
    }
}
