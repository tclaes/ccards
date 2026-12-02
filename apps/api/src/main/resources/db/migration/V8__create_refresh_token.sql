-- Refresh tokens, one row per issued token. Tokens of one login form a family: refreshing marks the
-- presented token used and adds a new one to the family, so a used token that comes back reveals a
-- replay and the whole family is deleted. Only the SHA-256 hex of a token is stored.
create table refresh_token (
    id         uuid        primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    family_id  uuid        not null,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    used_at    timestamptz,
    created_at timestamptz not null,
    constraint refresh_token_hash_unique unique (token_hash)
);

create index refresh_token_family_idx on refresh_token (family_id);
create index refresh_token_user_idx on refresh_token (user_id);
