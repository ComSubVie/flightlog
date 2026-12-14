alter table users add column name varchar(120);
alter table users add column email varchar(254);

update users set name = username where name is null;

alter table users alter column name set not null;
alter table users add constraint uk_users_email unique (email);
