create table refresh_tokens (
    id          uuid primary key default uuid_generate_v4(),
    user_id     uuid not null references users(id) on delete cascade,
    revoked_at  timestamptz,
    created_at  timestamptz not null default now()
);

create index refresh_tokens_user_id_idx on refresh_tokens (user_id);

-- Partial index for the hot "active token lookup" path: most queries filter
-- by id with revoked_at IS NULL. A partial index keeps the index small since
-- revoked rows accumulate over time.
create index refresh_tokens_active_idx on refresh_tokens (revoked_at) where revoked_at is null;
