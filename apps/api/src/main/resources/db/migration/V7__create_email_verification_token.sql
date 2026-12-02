-- One-time e-mail verification tokens. Only the SHA-256 hex of a token is stored, so a leaked
-- table cannot be used to verify accounts. Tokens disappear with their user.
create table email_verification_token (
    id         uuid        primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    created_at timestamptz not null,
    constraint email_verification_token_hash_unique unique (token_hash)
);

create index email_verification_token_user_idx on email_verification_token (user_id);
