create table processed_events
(
    event_id     char(36)     not null,
    consumer     varchar(128) not null,
    processed_at datetime(6)  not null,
    constraint pk_processed_events primary key (event_id, consumer)
);

create index ix_processed_events_processed_at on processed_events (processed_at);
