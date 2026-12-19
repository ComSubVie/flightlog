alter table charges add column health_score integer;
alter table charges add column health_algorithm_version integer;
alter table batteries add column health_score integer;
alter table batteries add column health_status varchar(16);
alter table batteries add column health_trend varchar(16);
alter table batteries add column health_algorithm_version integer;

-- Mark pre-existing batteries so the startup health backfill calculates them.
update batteries set health_algorithm_version = 0;
