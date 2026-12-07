alter table reservations
    add column cancelled_by        char(36),
    add column cancellation_reason varchar(500),
    add column checked_in_by       char(36),
    add column checked_in_at       datetime(6),
    add constraint ck_reservations_cancellation
        check ((status = 'CANCELLED') = (cancelled_by is not null)),
    add constraint ck_reservations_cancellation_reason
        check (cancellation_reason is null or cancelled_by is not null),
    add constraint ck_reservations_check_in
        check ((checked_in_by is null) = (checked_in_at is null)),
    add constraint ck_reservations_checked_in_status
        check ((checked_in_by is not null) = (status in ('CHECKED_IN', 'COMPLETED')));
