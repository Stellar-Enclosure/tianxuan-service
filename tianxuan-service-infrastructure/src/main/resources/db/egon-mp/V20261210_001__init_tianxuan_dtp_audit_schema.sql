CREATE TABLE IF NOT EXISTS tianxuan_dtp_audit_events (
    id BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL DEFAULT 0,
    event_id VARCHAR(64) NOT NULL,
    trace_id VARCHAR(64),
    request_id VARCHAR(64),
    app_name VARCHAR(128) NOT NULL,
    instance_id VARCHAR(128) NOT NULL,
    executor_name VARCHAR(128) NOT NULL,
    executor_kind VARCHAR(64) NOT NULL,
    operator VARCHAR(128) NOT NULL,
    operation_type VARCHAR(32) NOT NULL,
    payload_json TEXT,
    before_snapshot_json TEXT,
    after_snapshot_json TEXT,
    subscriber_count BIGINT NOT NULL DEFAULT 0,
    success BOOLEAN NOT NULL DEFAULT TRUE,
    error_message VARCHAR(1024),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT,
    updated_by BIGINT,
    deleted_at BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_tianxuan_dtp_audit_app_time
    ON tianxuan_dtp_audit_events (app_name, occurred_at DESC)
    WHERE deleted_at = 0;

CREATE INDEX IF NOT EXISTS idx_tianxuan_dtp_audit_target
    ON tianxuan_dtp_audit_events (app_name, instance_id, executor_name, occurred_at DESC)
    WHERE deleted_at = 0;

CREATE INDEX IF NOT EXISTS idx_tianxuan_dtp_audit_trace
    ON tianxuan_dtp_audit_events (trace_id)
    WHERE deleted_at = 0;
