-- Counts password changes. Every refresh token remembers the count it was issued under, and a refresh
-- with an older count is refused, so a login or refresh that raced a password reset cannot outlive it.
alter table users add column password_version integer not null default 0;
alter table refresh_token add column password_version integer not null default 0;
