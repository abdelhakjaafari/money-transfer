create table app_user (
    id            uuid primary key,
    email         varchar(254) not null unique,
    password_hash varchar(100) not null,
    role          varchar(10)  not null,
    created_at    timestamptz  not null
);

create table account (
    id         uuid primary key,
    owner_id   uuid           not null references app_user (id),
    currency   varchar(3)     not null,
    balance    numeric(19, 2) not null check (balance >= 0),
    created_at timestamptz    not null
);
create index account_owner on account (owner_id);

create table transfer (
    id              uuid primary key,
    from_account_id uuid           not null references account (id),
    to_account_id   uuid           not null references account (id),
    amount          numeric(19, 2) not null check (amount > 0),
    initiated_by    uuid           not null references app_user (id),
    idempotency_key varchar(100)   not null,
    created_at      timestamptz    not null,
    check (from_account_id <> to_account_id),
    unique (initiated_by, idempotency_key)
);

-- Every change of a balance. The sum of an account's entries is its balance.
create table ledger_entry (
    id          bigint generated always as identity primary key,
    account_id  uuid           not null references account (id),
    transfer_id uuid references transfer (id),
    amount      numeric(19, 2) not null check (amount <> 0),
    created_at  timestamptz    not null
);
create index ledger_entry_account on ledger_entry (account_id, id);

create table outbox_event (
    id           bigint generated always as identity primary key,
    event_key    varchar(100) not null,
    payload      text         not null,
    created_at   timestamptz  not null,
    published_at timestamptz
);
create index outbox_event_waiting on outbox_event (id) where published_at is null;

create table notification (
    id          bigint generated always as identity primary key,
    user_id     uuid         not null references app_user (id),
    transfer_id uuid         not null references transfer (id),
    message     varchar(200) not null,
    created_at  timestamptz  not null,
    unique (user_id, transfer_id)
);
