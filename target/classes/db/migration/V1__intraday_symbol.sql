-- Intraday shortlist: exact same schema as the monolith's intraday_symbol table
-- so both services can share the same DB or the monolith can pull via REST.

CREATE TABLE IF NOT EXISTS intraday_symbol (
    id          BIGSERIAL PRIMARY KEY,
    symbol      VARCHAR(50)  NOT NULL UNIQUE,
    source      VARCHAR(100),
    score       DOUBLE PRECISION NOT NULL DEFAULT 0,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    notes       TEXT,
    selected_at TIMESTAMP,
    valid_until TIMESTAMP,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_intraday_symbol_active_valid
    ON intraday_symbol (active, valid_until);

CREATE INDEX IF NOT EXISTS idx_intraday_symbol_score
    ON intraday_symbol (score DESC);
