package com.algotrading.selector.util;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public final class MarketHours {

    private MarketHours() {}

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static final LocalTime OPEN        = LocalTime.of(9, 15);
    private static final LocalTime FIRST_SCAN  = LocalTime.of(9, 30);  // first 15-min bar done
    private static final LocalTime CLOSE       = LocalTime.of(15, 30);

    /** Returns current IST time. */
    public static LocalTime nowIST() {
        return ZonedDateTime.now(IST).toLocalTime();
    }

    /** True if the selector should run (after first 15-min bar, before close). */
    public static boolean isScanWindow() {
        LocalTime t = nowIST();
        return !t.isBefore(FIRST_SCAN) && t.isBefore(CLOSE);
    }

    /** True if this is a morning run (before 10:00 — full universe scan needed). */
    public static boolean isMorningScan() {
        return nowIST().isBefore(LocalTime.of(10, 0));
    }

    /**
     * Annualization factor for today's partial volume.
     * Projects current volume to a full trading-day equivalent.
     * Returns 1.0 if called outside market hours (no annualization).
     */
    public static double volumeAnnualizationFactor() {
        LocalTime now = nowIST();
        if (now.isBefore(OPEN) || !now.isBefore(CLOSE)) return 1.0;

        long totalMinutes = OPEN.until(CLOSE, java.time.temporal.ChronoUnit.MINUTES);    // 375
        long elapsedMinutes = OPEN.until(now, java.time.temporal.ChronoUnit.MINUTES);
        if (elapsedMinutes < 1) return 1.0;

        return (double) totalMinutes / elapsedMinutes;
    }
}
