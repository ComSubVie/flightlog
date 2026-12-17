create table battery_pilots (
    battery_id bigint not null references batteries(id),
    pilot_id bigint not null references pilots(id),
    constraint uk_battery_pilots unique (battery_id, pilot_id)
);

insert into battery_pilots (battery_id, pilot_id)
select id, pilot_id from batteries;
