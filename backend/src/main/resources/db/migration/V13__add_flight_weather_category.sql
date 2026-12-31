-- Add the optional flight weather category column without changing existing flight data.
alter table flights add column weather_category varchar(16);
