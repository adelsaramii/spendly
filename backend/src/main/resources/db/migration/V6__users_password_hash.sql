-- Add a password_hash column to users. Nullable in schema (with empty-string
-- default) so the migration is additive and safe to replay in any environment,
-- but the application enforces not-null-on-register and rejects any attempt to
-- login with an empty-hash row (treated as "no password set").
alter table users
    add column password_hash text not null default '';
