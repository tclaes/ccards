-- Case-insensitive uniqueness lives in the database, so every writer is covered, not just the service.
-- password_hash holds a BCrypt hash (60 characters today); the column leaves room for another encoder.
create table users (
    id            uuid         primary key,
    email         varchar(254) not null,
    password_hash varchar(100) not null,
    status        varchar(30)  not null
        constraint users_status_check
        check (status in ('PENDING_VERIFICATION', 'ACTIVE')),
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null
);

create unique index users_email_lower_idx on users (lower(email));

create table user_role (
    user_id uuid        not null references users (id) on delete cascade,
    role    varchar(20) not null
        constraint user_role_role_check
        check (role in ('USER', 'ADMIN')),
    primary key (user_id, role)
);
