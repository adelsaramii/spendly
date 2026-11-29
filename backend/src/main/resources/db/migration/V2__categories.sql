create table categories (
    id           uuid primary key default uuid_generate_v4(),
    user_id      uuid not null references users(id) on delete cascade,
    name         text not null,
    color_token  text not null,
    created_at   timestamptz not null default now()
);

create unique index categories_user_id_lower_name_uq on categories (user_id, lower(name));
