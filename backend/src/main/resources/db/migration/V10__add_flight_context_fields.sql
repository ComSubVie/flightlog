-- Add optional flight context columns without changing existing flight data.
alter table flights add column purpose varchar(16);
alter table flights add column weather varchar(200);
alter table flights add column temperature_celsius text;
alter table flights add column wind_speed_kmh text;
alter table flights add column wind_gust_kmh text;
alter table flights add column wind_direction_degrees integer;
alter table flights add column energy_used_wh text;
alter table flights add column fuel_used_ml text;
alter table flights add column motor_run_time_seconds integer;
