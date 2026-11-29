create table expenses (
    id             uuid primary key default uuid_generate_v4(),
    user_id        uuid not null references users(id) on delete cascade,
    category_id    uuid not null references categories(id) on delete restrict,
    minor_units    bigint not null,
    currency_code  char(3) not null,
    occurred_on    date not null,
    note           text,
    created_at     timestamptz not null default now()
);

create index expenses_user_id_occurred_on_idx on expenses (user_id, occurred_on);
create index expenses_user_id_category_id_idx on expenses (user_id, category_id);
