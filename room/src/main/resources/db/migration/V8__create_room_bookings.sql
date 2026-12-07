create table room_bookings
(
    id            char(36)    not null,
    room_id       char(36)    not null,
    start_at      datetime(6) not null,
    end_at        datetime(6) not null,
    active        boolean     not null,
    last_sequence bigint      not null,
    version       bigint      not null,
    created_at    datetime(6) not null,
    updated_at    datetime(6) not null,
    deleted_at    datetime(6),
    constraint pk_room_bookings primary key (id),
    constraint ck_room_bookings_slot check (end_at > start_at)
);

create index ix_room_bookings_room_slot on room_bookings (room_id, active, start_at, end_at);
