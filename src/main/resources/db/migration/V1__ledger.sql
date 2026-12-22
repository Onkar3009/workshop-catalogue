create table workshops(
 id bigserial primary key, club text not null, code text not null, title text not null,
 starts_at timestamptz not null, capacity int not null check(capacity>0),
 remaining int not null check(remaining between 0 and capacity), unique(club,code));
create index schedule on workshops(club,starts_at,id);
create table bookings(
 id bigserial primary key, student text not null, workshop bigint references workshops not null,
 request_key text not null, active boolean not null default true, unique(student,request_key));
create unique index one_active on bookings(student,workshop) where active;
create table outbox(id bigint primary key references bookings, created timestamptz default now(), published boolean default false);
create table deliveries(id bigint primary key, attempts int default 0, status text default 'pending', due timestamptz default now());
create table receipts(id bigint primary key, received timestamptz default now());
