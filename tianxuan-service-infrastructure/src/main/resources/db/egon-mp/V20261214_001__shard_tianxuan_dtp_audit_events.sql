DO $egon$
DECLARE
    suffix text;
BEGIN
    IF current_setting('egon_migration.role', true) IS NULL OR current_setting('egon_migration.role', true) = 'SHARD' THEN
        FOREACH suffix IN ARRAY ARRAY['t0', 't1', 't2', 't3', 't4', 't5', 't6', 't7'] LOOP
            EXECUTE format($ddl$
                CREATE TABLE IF NOT EXISTS public.tianxuan_dtp_audit_events_%1$s (
                    id                   BIGINT         NOT NULL PRIMARY KEY,
                    tenant_id            BIGINT         NOT NULL CHECK (tenant_id > 0),
                    org_id               BIGINT         NOT NULL DEFAULT 0,
                    dept_id              BIGINT         NOT NULL DEFAULT 0,
                    event_id             VARCHAR(64)    NOT NULL,
                    trace_id             VARCHAR(64),
                    request_id           VARCHAR(64),
                    app_name             VARCHAR(128)   NOT NULL,
                    instance_id          VARCHAR(128)   NOT NULL,
                    executor_name        VARCHAR(128)   NOT NULL,
                    executor_kind        VARCHAR(64)    NOT NULL,
                    operator             VARCHAR(128)   NOT NULL,
                    operation_type       VARCHAR(32)    NOT NULL,
                    payload_json         TEXT,
                    before_snapshot_json TEXT,
                    after_snapshot_json  TEXT,
                    subscriber_count     BIGINT         NOT NULL DEFAULT 0,
                    success              BOOLEAN        NOT NULL DEFAULT TRUE,
                    error_message        VARCHAR(1024),
                    occurred_at          TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    create_user_id       VARCHAR(128)   NOT NULL DEFAULT 'system',
                    create_time          TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    update_user_id       VARCHAR(128)   NOT NULL DEFAULT 'system',
                    update_time          TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    deleted_at           TIMESTAMP(6),
                    version              BIGINT         NOT NULL DEFAULT 0
                )
            $ddl$, suffix);

            EXECUTE format(
                'CREATE INDEX IF NOT EXISTS idx_tianxuan_dtp_audit_app_time_%1$s ON public.tianxuan_dtp_audit_events_%1$s (tenant_id, app_name, occurred_at DESC, id DESC) WHERE deleted_at IS NULL',
                suffix
            );
            EXECUTE format(
                'CREATE INDEX IF NOT EXISTS idx_tianxuan_dtp_audit_target_%1$s ON public.tianxuan_dtp_audit_events_%1$s (tenant_id, app_name, instance_id, executor_name, occurred_at DESC, id DESC) WHERE deleted_at IS NULL',
                suffix
            );
            EXECUTE format(
                'CREATE INDEX IF NOT EXISTS idx_tianxuan_dtp_audit_trace_%1$s ON public.tianxuan_dtp_audit_events_%1$s (tenant_id, trace_id) WHERE deleted_at IS NULL',
                suffix
            );
        END LOOP;
    END IF;
END
$egon$;
