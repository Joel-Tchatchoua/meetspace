package com.accenture.meetspace.bootstrap.infrastructure.users;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;
import java.util.UUID;

public class KnownUsers {

    private static final String APPLY = """
            insert into known_users (id, username, active, last_sequence)
            values (?, ?, ?, ?) as incoming
            on duplicate key update
                username = if(incoming.last_sequence > known_users.last_sequence, incoming.username,
                              known_users.username),
                active = if(incoming.last_sequence > known_users.last_sequence, incoming.active, known_users.active),
                last_sequence = greatest(incoming.last_sequence, known_users.last_sequence)
            """;

    private static final String BY_USERNAME = "select id, username, active from known_users where username = ?";

    private final JdbcTemplate jdbc;

    public KnownUsers(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void apply(KnownUser user, long sequence) {
        jdbc.update(APPLY, user.id().toString(), user.username(), user.active(), sequence);
    }

    public Optional<KnownUser> findByUsername(String username) {
        return jdbc.query(BY_USERNAME, (row, index) -> new KnownUser(UUID.fromString(row.getString("id")),
                row.getString("username"), row.getBoolean("active")), username).stream().findFirst();
    }
}
