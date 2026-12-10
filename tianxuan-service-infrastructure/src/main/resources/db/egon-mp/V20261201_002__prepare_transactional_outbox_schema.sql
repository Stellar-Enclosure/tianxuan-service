-- The component manifest owns the tables and migration history in this schema.
DO $outbox$
BEGIN
    IF pg_catalog.to_regnamespace('egon_outbox') IS NULL THEN
        CREATE SCHEMA IF NOT EXISTS egon_outbox;
    END IF;
    IF pg_catalog.to_regclass('egon_outbox.egon_cola_outbox_message') IS NULL THEN
        RAISE EXCEPTION 'OUTBOX_COMPONENT_SCHEMA_REQUIRED';
    END IF;
END;
$outbox$;
