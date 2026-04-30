package com.algotrading.selector.service.impl;

import com.algotrading.selector.dto.CandleDTO;
import com.algotrading.selector.service.DataFeedService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Groww Trading API implementation of DataFeedService for the stock selector.
 *
 * Endpoints used:
 *   GET /v1/historical/candle/range  — OHLCV candles (5-min and 375-min daily)
 *   GET /v1/live-data/ltp            — last traded price
 *
 * Auth: same API-key + API-secret → SHA-256 checksum → daily access token flow
 * as the algo-trading-monolith.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GrowwDataFeedServiceImpl implements DataFeedService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String EXCHANGE = "NSE";
    private static final String SEGMENT  = "CASH";

    // 375 = full trading session (9:15–15:30 = 375 min). Groww returns one candle per trading day.
    private static final int INTERVAL_DAILY    = 375;
    // 60-min fallback when 375-min is unsupported (aggregated to daily bars)
    private static final int INTERVAL_HOURLY   = 60;
    private static final int INTERVAL_INTRADAY = 5;

    // 35 calendar days → ~25 trading days (enough for ATR14 + 20d avg volume)
    private static final long DAILY_LOOKBACK_MS = 35L * 24 * 60 * 60 * 1000;

    private static final DateTimeFormatter GROWW_TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final Map<String, String> SYMBOL_ALIASES = buildAliases();

    // ── Config (identical keys to the monolith) ───────────────────────────────

    @Value("${groww.base-url:https://api.groww.in}")
    private String baseUrl;

    @Value("${groww.api-key:}")
    private String apiKey;

    @Value("${groww.api-secret:}")
    private String apiSecret;

    @Value("${groww.api-version:1.0}")
    private String apiVersion;

    @Value("${groww.access-token:}")
    private String configuredAccessToken;

    @Value("${groww.min-request-gap-ms:150}")
    private long minRequestGapMs;

    @Value("${datafeed.cache.ttl-seconds:60}")
    private int ttlSeconds;

    // ── State ─────────────────────────────────────────────────────────────────

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    private volatile String  currentAccessToken;
    private volatile Instant tokenExpiry;
    private volatile long    lastRequestAtMs;

    // Daily candle cache: symbol → (fetchedAt, candles)
    private final Map<String, List<CandleDTO>> dailyCache     = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime>   dailyCacheTime = new ConcurrentHashMap<>();

    // Intraday candle cache: symbol → (fetchedAt, candles)
    private final Map<String, List<CandleDTO>> intradayCache     = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime>   intradayCacheTime = new ConcurrentHashMap<>();

    // ── DataFeedService ───────────────────────────────────────────────────────

    @Override
    public List<CandleDTO> getDailyCandles(String symbol, int days) {
        if (isFresh(dailyCacheTime, symbol)) {
            List<CandleDTO> cached = dailyCache.get(symbol);
            if (cached != null) return tail(cached, days);
        }
        List<CandleDTO> fetched = fetchDailyCandles(symbol);
        if (!fetched.isEmpty()) {
            dailyCache.put(symbol, fetched);
            dailyCacheTime.put(symbol, LocalDateTime.now(IST));
            return tail(fetched, days);
        }
        List<CandleDTO> stale = dailyCache.get(symbol);
        return stale != null ? tail(stale, days) : Collections.emptyList();
    }

    @Override
    public List<CandleDTO> getIntradayCandles(String symbol) {
        if (isFresh(intradayCacheTime, symbol)) {
            List<CandleDTO> cached = intradayCache.get(symbol);
            if (cached != null) return todayOnly(cached);
        }
        List<CandleDTO> fetched = fetchIntradayCandles(symbol);
        if (!fetched.isEmpty()) {
            intradayCache.put(symbol, fetched);
            intradayCacheTime.put(symbol, LocalDateTime.now(IST));
            return todayOnly(fetched);
        }
        List<CandleDTO> stale = intradayCache.get(symbol);
        return stale != null ? todayOnly(stale) : Collections.emptyList();
    }

    @Override
    public Optional<Double> getLastPrice(String symbol) {
        try {
            String exchangeSymbol = EXCHANGE + "_" + growwTradingSymbol(symbol);
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/v1/live-data/ltp")
                    .queryParam("segment", SEGMENT)
                    .queryParam("exchange_symbols", exchangeSymbol)
                    .toUriString();

            ResponseEntity<String> resp = authorizedGet(url);
            JsonNode root  = objectMapper.readTree(resp.getBody());
            JsonNode price = root.path("payload").path(exchangeSymbol);
            if (price.isMissingNode() || price.isNull()) return Optional.empty();
            return Optional.of(price.asDouble());
        } catch (Exception e) {
            log.warn("[Groww] LTP fetch failed for {}: {}", symbol, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public boolean isAvailable() {
        try {
            return getAccessToken() != null && getLastPrice("RELIANCE").isPresent();
        } catch (Exception e) {
            log.warn("[Groww] isAvailable check failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void evictCache(String symbol) {
        dailyCache.remove(symbol);
        dailyCacheTime.remove(symbol);
        intradayCache.remove(symbol);
        intradayCacheTime.remove(symbol);
    }

    // ── Fetch helpers ─────────────────────────────────────────────────────────

    /**
     * Fetch daily candles using Groww's 375-minute interval (one full trading session).
     * Falls back to 60-minute candles aggregated into daily bars if 375-min is rejected.
     * Never uses 5-min over a 35-day window — Groww rejects that combination (GA001).
     */
    private List<CandleDTO> fetchDailyCandles(String symbol) {
        long endMs   = Instant.now().toEpochMilli();
        long startMs = endMs - DAILY_LOOKBACK_MS;

        List<CandleDTO> candles = fetchRawCandles(symbol, startMs, endMs, INTERVAL_DAILY);
        if (!candles.isEmpty()) return candles;

        // Fallback: 60-min candles aggregated into daily bars (Groww allows 60-min over 35 days)
        log.debug("[Groww] 375-min returned nothing for {}, falling back to 60-min aggregation", symbol);
        List<CandleDTO> hourly = fetchRawCandles(symbol, startMs, endMs, INTERVAL_HOURLY);
        return aggregateToDailyBars(hourly);
    }

    /**
     * Fetch today's 5-minute intraday candles.
     * Start time is today's market open (9:15 AM IST) — NOT a multi-day range.
     * Groww rejects interval=5 for windows longer than ~1 trading session (GA001).
     */
    private List<CandleDTO> fetchIntradayCandles(String symbol) {
        long endMs   = Instant.now().toEpochMilli();
        long startMs = LocalDate.now(IST).atTime(9, 15).atZone(IST).toInstant().toEpochMilli();
        return fetchRawCandles(symbol, startMs, endMs, INTERVAL_INTRADAY);
    }

    private List<CandleDTO> fetchRawCandles(String symbol, long startMs, long endMs, int intervalMin) {
        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/v1/historical/candle/range")
                    .queryParam("exchange", EXCHANGE)
                    .queryParam("segment", SEGMENT)
                    .queryParam("trading_symbol", growwTradingSymbol(symbol))
                    .queryParam("start_time", startMs)
                    .queryParam("end_time", endMs)
                    .queryParam("interval_in_minutes", intervalMin)
                    .toUriString();

            ResponseEntity<String> resp = authorizedGet(url);
            return parseCandles(symbol, resp.getBody());
        } catch (Exception e) {
            log.warn("[Groww] Candle fetch failed for {} (interval={}): {}", symbol, intervalMin, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Aggregate 5-minute candles into one daily bar per trading date.
     * Groups by IST date, preserves chronological order.
     */
    private List<CandleDTO> aggregateToDailyBars(List<CandleDTO> fiveMin) {
        // TreeMap keeps dates sorted ascending
        TreeMap<LocalDate, List<CandleDTO>> byDate = new TreeMap<>();
        for (CandleDTO c : fiveMin) {
            LocalDate date = c.getTime().toLocalDate();
            byDate.computeIfAbsent(date, d -> new ArrayList<>()).add(c);
        }
        List<CandleDTO> daily = new ArrayList<>();
        for (Map.Entry<LocalDate, List<CandleDTO>> entry : byDate.entrySet()) {
            List<CandleDTO> bars = entry.getValue();
            double open   = bars.get(0).getOpen();
            double high   = bars.stream().mapToDouble(CandleDTO::getHigh).max().orElse(0);
            double low    = bars.stream().mapToDouble(CandleDTO::getLow).min().orElse(0);
            double close  = bars.get(bars.size() - 1).getClose();
            long   volume = bars.stream().mapToLong(CandleDTO::getVolume).sum();
            daily.add(CandleDTO.builder()
                    .time(entry.getKey().atTime(9, 15))
                    .open(r2(open)).high(r2(high)).low(r2(low)).close(r2(close))
                    .volume(volume)
                    .build());
        }
        return daily;
    }

    /**
     * Filter a 2-day candle list down to today's IST candles only.
     */
    private List<CandleDTO> todayOnly(List<CandleDTO> candles) {
        LocalDate today = LocalDate.now(IST);
        List<CandleDTO> result = new ArrayList<>();
        for (CandleDTO c : candles) {
            if (c.getTime().toLocalDate().equals(today)) result.add(c);
        }
        return result;
    }

    // ── Auth: same flow as the monolith ──────────────────────────────────────

    private ResponseEntity<String> authorizedGet(String url) {
        try {
            throttle();
            return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            log.info("[Groww] Token rejected ({}), refreshing and retrying", e.getStatusCode());
            currentAccessToken = null;
            tokenExpiry = null;
            throttle();
            return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);
        }
    }

    private synchronized String getAccessToken() {
        if (configuredAccessToken != null && !configuredAccessToken.isEmpty()) {
            return configuredAccessToken;
        }
        if (currentAccessToken != null && tokenExpiry != null && Instant.now().isBefore(tokenExpiry)) {
            return currentAccessToken;
        }
        if (apiKey == null || apiKey.isEmpty() || apiSecret == null || apiSecret.isEmpty()) {
            log.warn("[Groww] No api-key/api-secret configured");
            return null;
        }
        return exchangeForAccessToken();
    }

    private String exchangeForAccessToken() {
        try {
            String timestamp = String.valueOf(Instant.now().getEpochSecond());
            String checksum  = sha256Hex(apiSecret + timestamp);

            Map<String, String> body = new HashMap<>();
            body.put("key_type",  "approval");
            body.put("checksum",  checksum);
            body.put("timestamp", timestamp);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
            headers.setBearerAuth(apiKey);

            ResponseEntity<String> resp = restTemplate.exchange(
                    baseUrl + "/v1/token/api/access",
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    String.class);

            JsonNode root  = objectMapper.readTree(resp.getBody());
            String   token = root.path("token").asText(null);
            if (token == null || token.isEmpty()) {
                log.error("[Groww] Token exchange returned no token: {}", resp.getBody());
                return null;
            }
            currentAccessToken = token;
            tokenExpiry = nextSixAmIST();
            log.info("[Groww] Access token refreshed, valid until {}", tokenExpiry);
            return token;
        } catch (Exception e) {
            log.error("[Groww] Token exchange failed: {}", e.getMessage());
            return null;
        }
    }

    /** Groww tokens expire at 6 AM IST the next day. */
    private Instant nextSixAmIST() {
        LocalDateTime now   = LocalDateTime.now(IST);
        LocalDateTime sixAm = now.toLocalDate().atTime(6, 0);
        if (!now.isBefore(sixAm)) sixAm = sixAm.plusDays(1);
        return sixAm.atZone(IST).toInstant();
    }

    // ── Parse ─────────────────────────────────────────────────────────────────

    private List<CandleDTO> parseCandles(String symbol, String json) {
        List<CandleDTO> result = new ArrayList<>();
        try {
            JsonNode root    = objectMapper.readTree(json);
            JsonNode candles = root.path("payload").path("candles");
            if (!candles.isArray()) return result;

            for (JsonNode c : candles) {
                if (!c.isArray() || c.size() < 6) continue;
                LocalDateTime ts = parseTimestamp(c.get(0));
                if (ts == null) continue;
                double close = c.get(4).asDouble();
                if (close <= 0) continue;

                result.add(CandleDTO.builder()
                        .time(ts)
                        .open(r2(c.get(1).asDouble()))
                        .high(r2(c.get(2).asDouble()))
                        .low(r2(c.get(3).asDouble()))
                        .close(r2(close))
                        .volume(c.get(5).asLong())
                        .build());
            }
            log.debug("[Groww] Parsed {} candles for {}", result.size(), symbol);
        } catch (Exception e) {
            log.error("[Groww] Parse error for {}: {}", symbol, e.getMessage());
        }
        return result;
    }

    private LocalDateTime parseTimestamp(JsonNode value) {
        if (value == null || value.isNull()) return null;
        if (value.isNumber()) {
            return LocalDateTime.ofInstant(Instant.ofEpochSecond(value.asLong()), IST);
        }
        String raw = value.asText("");
        if (raw.isEmpty()) return null;
        try {
            return LocalDateTime.parse(raw, GROWW_TS_FMT);
        } catch (Exception ignored) {
            return null;
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private HttpHeaders authHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
        String token = getAccessToken();
        if (token != null) h.setBearerAuth(token);
        h.set("X-API-VERSION", apiVersion);
        return h;
    }

    private boolean isFresh(Map<String, LocalDateTime> timeMap, String symbol) {
        LocalDateTime t = timeMap.get(symbol);
        return t != null && LocalDateTime.now(IST).isBefore(t.plusSeconds(ttlSeconds));
    }

    private synchronized void throttle() {
        if (minRequestGapMs <= 0) return;
        long waitMs = (lastRequestAtMs + minRequestGapMs) - System.currentTimeMillis();
        if (waitMs > 0) {
            try { Thread.sleep(waitMs); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        lastRequestAtMs = System.currentTimeMillis();
    }

    private static List<CandleDTO> tail(List<CandleDTO> list, int n) {
        if (list.size() <= n) return list;
        return new ArrayList<>(list.subList(list.size() - n, list.size()));
    }

    private String growwTradingSymbol(String symbol) {
        String normalized = symbol == null ? "" : symbol.trim().toUpperCase().replace('-', '_');
        return SYMBOL_ALIASES.getOrDefault(normalized, normalized);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    private static Map<String, String> buildAliases() {
        Map<String, String> aliases = new HashMap<>();
        addAliases(aliases, "NIFTY",       Arrays.asList("NIFTY", "NIFTY50", "NIFTY_50", "NSE_NIFTY", "NSE_NIFTY_50"));
        addAliases(aliases, "BANKNIFTY",   Arrays.asList("BANKNIFTY", "NIFTY_BANK", "BANK_NIFTY", "NSE_BANKNIFTY"));
        addAliases(aliases, "FINNIFTY",    Arrays.asList("FINNIFTY", "NIFTY_FIN_SERVICE", "NIFTY_FINANCIAL_SERVICES"));
        addAliases(aliases, "MIDCPNIFTY",  Arrays.asList("MIDCPNIFTY", "NIFTY_MIDCAP_SELECT", "MIDCAP_SELECT"));
        addAliases(aliases, "SENSEX",      Arrays.asList("SENSEX", "BSE_SENSEX"));
        return Collections.unmodifiableMap(aliases);
    }

    private static void addAliases(Map<String, String> m, String canonical, Collection<String> variants) {
        for (String v : variants) m.put(v.trim().toUpperCase().replace('-', '_'), canonical);
    }

    private double r2(double v) { return Math.round(v * 100.0) / 100.0; }
}
