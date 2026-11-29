create table user_settings (
    user_id        uuid primary key references users(id) on delete cascade,
    currency_code  char(3) not null default 'USD',
    locale         text not null default 'en-US',
    dark_mode      boolean not null default false,
    updated_at     timestamptz not null default now()
);
