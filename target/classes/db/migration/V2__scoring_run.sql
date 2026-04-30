-- Audit log of every selection cycle run

CREATE TABLE IF NOT EXISTS scoring_run (
    id               BIGSERIAL PRIMARY KEY,
    run_type         VARCHAR(20),       -- MORNING_FULL | INTRADAY_RERANK
    universe_size    INT,
    passed_filter    INT,
    selected_count   INT,
    selected_symbols TEXT,              -- comma-separated
    duration_ms      BIGINT,
    pushed_to_monolith BOOLEAN DEFAULT FALSE,
    run_at           TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_scoring_run_run_at ON scoring_run (run_at DESC);
