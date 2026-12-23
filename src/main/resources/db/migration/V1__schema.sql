create table endpoints (
    id              text primary key,
    url             text not null,
    description     text not null,
    events          text[] not null,
    secret          text not null,
    enabled         boolean not null default true,
    failures        int not null default 0,
    paused_until    timestamptz,
    last_claimed_at timestamptz,
    created_at      timestamptz not null default now()
);

create table messages (
    id              text primary key,
    type            text not null,
    body            text not null,
    idempotency_key text unique,
    fingerprint     text not null,
    created_at      timestamptz not null default now()
);

create index messages_created_at on messages (created_at);

create table deliveries (
    id              bigint generated always as identity primary key,
    message_id      text not null references messages on delete cascade,
    endpoint_id     text not null references endpoints on delete cascade,
    status          text not null default 'PENDING' check (status in ('PENDING', 'DELIVERED', 'FAILED')),
    attempts        int not null default 0,
    attempt_limit   int not null,
    next_attempt_at timestamptz not null default now(),
    lease_until     timestamptz,
    last_error      text,
    finished_at     timestamptz,
    unique (message_id, endpoint_id)
);

create index deliveries_due on deliveries (endpoint_id, next_attempt_at) where status = 'PENDING';
create index deliveries_failed on deliveries (endpoint_id, id) where status = 'FAILED';

create table attempts (
    delivery_id bigint not null references deliveries on delete cascade,
    number      int not null,
    at          timestamptz not null default now(),
    duration_ms bigint not null,
    status_code int,
    error       text,
    primary key (delivery_id, number)
);

create index attempts_at on attempts (at);
