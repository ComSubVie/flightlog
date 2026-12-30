-- Add optional flight weather measurement columns without changing existing flight data.
alter table flights add column air_pressure_hpa text;
alter table flights add column humidity_percent text;
alter table flights add column sun_duration_seconds integer;
