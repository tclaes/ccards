-- One-time password reset tokens. Only the SHA-256 hex of a token is stored, so a leaked
-- table cannot be used to reset passwords. Tokens disappear with their user.
create table password_reset_token (
    id         uuid        primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    created_at timestamptz not null,
    constraint password_reset_token_hash_unique unique (token_hash)
);

create index password_reset_token_user_idx on password_reset_token (user_id);
