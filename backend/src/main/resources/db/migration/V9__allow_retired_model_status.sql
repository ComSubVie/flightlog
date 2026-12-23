-- Allow the informational RETIRED status while preserving existing model rows and relationships.
-- PostgreSQL names the V1 inline check constraint models_status_check.
alter table models drop constraint if exists models_status_check;
-- H2 derives the V1 inline check constraint name from the table name hash.
alter table models drop constraint if exists CONSTRAINT_87DE;
alter table models add constraint ck_models_status check (
    status in ('BUILDING', 'READY', 'MAINTENANCE_NEEDED', 'CRASHED', 'RETIRED')
);
