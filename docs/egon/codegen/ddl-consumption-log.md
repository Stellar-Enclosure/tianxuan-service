# DDL consumption log

## 2026-12-20 (Asia/Shanghai)

Profile: web; outputRoot: `.`; throughVersion: `20261220_001`

Generator plan a587e54c used a schema snapshot of the role-guarded CREATE below, excluding the permanent technical dedup index from business-CRUD validation. The generated PO/DAO/XML/repository names follow the physical table. The XML/repository have observation-specific named queries.

- path: `tianxuan-service-infrastructure/src/main/resources/db/egon-mp/V20261220_001__init_agent_observation_events.sql`
- sha256: `cb5d63936c0cb4c5e23925642827d6d6814bdd5f67975b026821e5f5d5f5f10f`

```sql
-- Immutable observation facts. tenant_id/event_id is a permanent delivery deduplication key.
DO $egon$
BEGIN
    IF current_setting('egon_migration.role', true) IS NULL OR current_setting('egon_migration.role', true) = 'MASTER_DATA' THEN
        CREATE TABLE IF NOT EXISTS public.tianxuan_agent_observation_events (
            id bigint NOT NULL PRIMARY KEY,
            tenant_id bigint NOT NULL CHECK (tenant_id > 0),
            org_id bigint NOT NULL DEFAULT 0,
            dept_id bigint NOT NULL DEFAULT 0,
            create_user_id varchar(128) NOT NULL,
            create_time timestamptz(6) NOT NULL,
            update_user_id varchar(128) NOT NULL,
            update_time timestamptz(6) NOT NULL,
            deleted_at timestamp(6),
            version bigint NOT NULL DEFAULT 0,
            event_id varchar(96) NOT NULL,
            schema_version integer NOT NULL CHECK (schema_version = 1),
            user_id varchar(256) NOT NULL,
            session_id varchar(160),
            turn_id varchar(128) NOT NULL,
            run_id varchar(128) NOT NULL,
            parent_run_id varchar(128),
            root_run_id varchar(128) NOT NULL,
            trace_id varchar(128),
            sequence bigint NOT NULL CHECK (sequence > 0),
            occurred_at timestamptz(6) NOT NULL,
            agent_key varchar(128) NOT NULL,
            agent_version bigint,
            source varchar(32) NOT NULL,
            kind varchar(32) NOT NULL,
            phase varchar(32) NOT NULL,
            name varchar(256) NOT NULL,
            status varchar(32) NOT NULL,
            call_id varchar(128),
            parent_call_id varchar(128),
            model varchar(256),
            duration_ms bigint,
            input_tokens bigint,
            output_tokens bigint,
            total_tokens bigint,
            cost_usd numeric(38,12),
            error_code varchar(128),
            content text,
            digest varchar(64) NOT NULL
        );
        CREATE UNIQUE INDEX IF NOT EXISTS uq_tx_agent_obs_event_id ON public.tianxuan_agent_observation_events (tenant_id,event_id);
        CREATE INDEX IF NOT EXISTS idx_tx_agent_obs_root_time ON public.tianxuan_agent_observation_events (tenant_id,root_run_id,occurred_at,sequence,event_id) WHERE deleted_at IS NULL;
        CREATE INDEX IF NOT EXISTS idx_tx_agent_obs_run_time ON public.tianxuan_agent_observation_events (tenant_id,run_id,sequence) WHERE deleted_at IS NULL;
        CREATE INDEX IF NOT EXISTS idx_tx_agent_obs_time ON public.tianxuan_agent_observation_events (tenant_id,occurred_at DESC) WHERE deleted_at IS NULL;
    END IF;
END
$egon$;
```
