create table outbox_events
(
    id             char(36)      not null,
    sequence       bigint        not null auto_increment,
    event_id       char(36)      not null,
    entity_type    varchar(64)   not null,
    entity_id      char(36)      not null,
    event_type     varchar(128)  not null,
    schema_version int           not null,
    payload        json          not null,
    occurred_on    datetime(6)   not null,
    published_at   datetime(6),
    attempts       int           not null default 0,
    last_error     varchar(1000),
    created_at     datetime(6)   not null,
    updated_at     datetime(6)   not null,
    deleted_at     datetime(6),
    constraint pk_outbox_events primary key (id),
    constraint uk_outbox_events_sequence unique (sequence),
    constraint uk_outbox_events_event_id unique (event_id),
    constraint ck_outbox_events_schema_version check (schema_version >= 1),
    constraint ck_outbox_events_attempts check (attempts >= 0)
);

create index ix_outbox_events_pending on outbox_events (published_at, entity_id, occurred_on, sequence);
