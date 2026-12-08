create table known_users
(
    id            char(36)     not null,
    username      varchar(100) not null,
    active        boolean      not null,
    last_sequence bigint       not null,
    constraint pk_known_users primary key (id),
    constraint uk_known_users_username unique (username)
);
