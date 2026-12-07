create table reservations
(
    id                    char(36)      not null,
    organizer_id          char(36)      not null,
    room_id               char(36)      not null,
    site_id               char(36)      not null,
    booked_room_code      varchar(50)   not null,
    booked_room_name      varchar(100)  not null,
    booked_site_name      varchar(100)  not null,
    booked_site_time_zone varchar(64)   not null,
    title                 varchar(200)  not null,
    description           varchar(1000),
    start_at              datetime(6)   not null,
    end_at                datetime(6)   not null,
    external_guests       int           not null,
    status                varchar(20)   not null,
    version               bigint        not null,
    created_at            datetime(6)   not null,
    updated_at            datetime(6)   not null,
    deleted_at            datetime(6),
    constraint pk_reservations primary key (id),
    constraint ck_reservations_period check (end_at > start_at),
    constraint ck_reservations_external_guests check (external_guests >= 0),
    constraint ck_reservations_status check (status in ('CONFIRMED', 'CHECKED_IN', 'COMPLETED', 'CANCELLED', 'NO_SHOW'))
);

create index ix_reservations_room_start on reservations (room_id, start_at);

create index ix_reservations_organizer_start on reservations (organizer_id, start_at);

create index ix_reservations_status_start on reservations (status, start_at);

create table reservation_attendees
(
    id             char(36)    not null,
    reservation_id char(36)    not null,
    user_id        char(36)    not null,
    response       varchar(20) not null,
    created_at     datetime(6) not null,
    updated_at     datetime(6) not null,
    deleted_at     datetime(6),
    constraint pk_reservation_attendees primary key (id),
    constraint fk_reservation_attendees_reservation foreign key (reservation_id) references reservations (id),
    constraint ck_reservation_attendees_response check (response in ('INVITED', 'ACCEPTED', 'DECLINED'))
);

create unique index uk_reservation_attendees_active_user on reservation_attendees (
    (case when deleted_at is null then reservation_id end),
    (case when deleted_at is null then user_id end)
);

create index ix_reservation_attendees_user on reservation_attendees (user_id);

create table room_occupancy
(
    id             char(36)    not null,
    reservation_id char(36)    not null,
    room_id        char(36)    not null,
    slot_start     datetime(6) not null,
    created_at     datetime(6) not null,
    updated_at     datetime(6) not null,
    deleted_at     datetime(6),
    constraint pk_room_occupancy primary key (id),
    constraint fk_room_occupancy_reservation foreign key (reservation_id) references reservations (id)
);

create unique index uk_room_occupancy_active on room_occupancy (
    (case when deleted_at is null then room_id end),
    (case when deleted_at is null then slot_start end)
);
