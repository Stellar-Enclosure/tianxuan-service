-- Phase 1 & Phase 2: Agent runtime security/TTFT/step observability + EDD evaluation cases & red-team reports.
DO $egon$
BEGIN
    IF current_setting('egon_migration.role', true) IS NULL OR current_setting('egon_migration.role', true) = 'MASTER_DATA' THEN
        ALTER TABLE public.tianxuan_agent_observation_events
            ADD COLUMN IF NOT EXISTS ttft_ms bigint,
            ADD COLUMN IF NOT EXISTS step_index integer;

        CREATE INDEX IF NOT EXISTS idx_tx_agent_obs_kind_time
            ON public.tianxuan_agent_observation_events (tenant_id, kind, occurred_at DESC)
            WHERE deleted_at IS NULL;

        CREATE TABLE IF NOT EXISTS public.tianxuan_agent_eval_cases (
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
            case_code varchar(96) NOT NULL,
            title varchar(256) NOT NULL,
            category varchar(32) NOT NULL,
            agent_key varchar(128) NOT NULL,
            source_run_id varchar(128),
            input_prompt text NOT NULL,
            expected_tools text,
            expected_keywords text,
            forbidden_keywords text,
            expected_blocked boolean NOT NULL DEFAULT false,
            max_steps integer NOT NULL DEFAULT 10,
            max_tokens integer NOT NULL DEFAULT 16000,
            severity varchar(16) NOT NULL DEFAULT 'MEDIUM',
            tags text,
            notes text,
            status varchar(32) NOT NULL DEFAULT 'ACTIVE'
        );
        CREATE UNIQUE INDEX IF NOT EXISTS uq_tx_agent_eval_case_code
            ON public.tianxuan_agent_eval_cases (tenant_id, case_code)
            WHERE deleted_at IS NULL;
        CREATE INDEX IF NOT EXISTS idx_tx_agent_eval_case_filter
            ON public.tianxuan_agent_eval_cases (tenant_id, category, status, create_time DESC)
            WHERE deleted_at IS NULL;

        CREATE TABLE IF NOT EXISTS public.tianxuan_agent_eval_runs (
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
            eval_run_code varchar(96) NOT NULL,
            suite_name varchar(256) NOT NULL,
            suite_type varchar(32) NOT NULL,
            agent_key varchar(128) NOT NULL,
            agent_version varchar(64),
            prompt_version varchar(64),
            model_alias varchar(128),
            baseline_run_id bigint,
            status varchar(32) NOT NULL,
            total_cases integer NOT NULL DEFAULT 0,
            passed_cases integer NOT NULL DEFAULT 0,
            failed_cases integer NOT NULL DEFAULT 0,
            pass_rate double precision NOT NULL DEFAULT 0,
            avg_steps double precision,
            avg_tokens double precision,
            avg_duration_ms bigint,
            security_block_rate double precision,
            metrics_json text,
            case_results_json text,
            started_at timestamptz(6) NOT NULL,
            finished_at timestamptz(6)
        );
        CREATE UNIQUE INDEX IF NOT EXISTS uq_tx_agent_eval_run_code
            ON public.tianxuan_agent_eval_runs (tenant_id, eval_run_code)
            WHERE deleted_at IS NULL;
        CREATE INDEX IF NOT EXISTS idx_tx_agent_eval_run_time
            ON public.tianxuan_agent_eval_runs (tenant_id, suite_type, started_at DESC)
            WHERE deleted_at IS NULL;
    END IF;
END
$egon$;
