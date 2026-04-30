package com.algotrading.selector.repository;

import com.algotrading.selector.entity.IntradaySymbolEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface IntradaySymbolRepository extends JpaRepository<IntradaySymbolEntity, Long> {

    @Query("SELECT s FROM IntradaySymbolEntity s " +
           "WHERE s.active = true AND (s.validUntil IS NULL OR s.validUntil >= :now) " +
           "ORDER BY s.score DESC, s.symbol ASC")
    List<IntradaySymbolEntity> findEligible(LocalDateTime now);

    @Query("SELECT s.symbol FROM IntradaySymbolEntity s " +
           "WHERE s.active = true AND (s.validUntil IS NULL OR s.validUntil >= :now) " +
           "ORDER BY s.score DESC")
    List<String> findEligibleSymbols(LocalDateTime now);

    /**
     * PostgreSQL upsert — INSERT the symbol if it does not exist yet,
     * otherwise UPDATE only the mutable columns.
     * created_at is deliberately excluded from the ON CONFLICT update clause
     * so it stays as the original first-selection timestamp.
     */
    @Modifying(clearAutomatically = true)
    @Query(value =
        "INSERT INTO intraday_symbol " +
        "  (symbol, source, score, active, notes, selected_at, valid_until, created_at, updated_at) " +
        "VALUES " +
        "  (:symbol, :source, :score, true, :notes, :selectedAt, :validUntil, NOW(), NOW()) " +
        "ON CONFLICT (symbol) DO UPDATE SET " +
        "  source      = EXCLUDED.source, " +
        "  score       = EXCLUDED.score, " +
        "  active      = true, " +
        "  notes       = EXCLUDED.notes, " +
        "  selected_at = EXCLUDED.selected_at, " +
        "  valid_until = EXCLUDED.valid_until, " +
        "  updated_at  = NOW()",
        nativeQuery = true)
    void upsert(@Param("symbol")     String symbol,
                @Param("source")     String source,
                @Param("score")      double score,
                @Param("notes")      String notes,
                @Param("selectedAt") LocalDateTime selectedAt,
                @Param("validUntil") LocalDateTime validUntil);

    /**
     * Remove symbols that are no longer in the current shortlist.
     * Called after upsert so stocks that dropped off are cleaned up.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM IntradaySymbolEntity s WHERE s.symbol NOT IN :symbols")
    void deleteSymbolsNotIn(@Param("symbols") List<String> symbols);

    /**
     * Full wipe — used only by the external replaceSymbols() API endpoint.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM IntradaySymbolEntity")
    void deleteAllJpql();
}
