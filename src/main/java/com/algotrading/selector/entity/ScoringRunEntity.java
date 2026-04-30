package com.algotrading.selector.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "scoring_run")
public class ScoringRunEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_type", length = 20)
    private String runType;   // MORNING_FULL | INTRADAY_RERANK

    @Column(name = "universe_size")
    private int universeSize;

    @Column(name = "passed_filter")
    private int passedFilter;

    @Column(name = "selected_count")
    private int selectedCount;

    @Column(name = "selected_symbols", columnDefinition = "TEXT")
    private String selectedSymbols;   // comma-separated

    @Column(name = "duration_ms")
    private long durationMs;

    @Column(name = "pushed_to_monolith")
    private boolean pushedToMonolith;

    @Column(name = "run_at")
    private LocalDateTime runAt;

    @PrePersist
    private void prePersist() {
        if (runAt == null) runAt = LocalDateTime.now();
    }
}
