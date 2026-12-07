package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.TimeGauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
class OutboxMetrics implements MeterBinder {

    private static final String PENDING = """
            select count(*) from outbox_events where published_at is null and deleted_at is null
            """;
    private static final String PARKED = """
            select count(*) from outbox_events where published_at is null and deleted_at is null and attempts >= ?
            """;
    private static final String OLDEST_PENDING = """
            select min(created_at) from outbox_events where published_at is null and deleted_at is null
            """;

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int maxAttempts;

    OutboxMetrics(JdbcTemplate jdbc, Clock clock, OutboxProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.maxAttempts = properties.relay().maxAttempts();
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("meetspace.outbox.pending", () -> orNaN(this::pending))
                .description("Outbox events not yet published")
                .baseUnit("events")
                .register(registry);
        Gauge.builder("meetspace.outbox.parked", () -> orNaN(this::parked))
                .description("Outbox events the relay gave up on: their entity is blocked until they are fixed")
                .baseUnit("events")
                .register(registry);
        TimeGauge.builder("meetspace.outbox.oldest.age", () -> orNaN(this::oldestPendingAgeInSeconds),
                        TimeUnit.SECONDS)
                .description("Age of the oldest outbox event not yet published, zero when none is pending")
                .register(registry);
    }

    private Number pending() {
        return jdbc.queryForObject(PENDING, Long.class);
    }

    private Number parked() {
        return jdbc.queryForObject(PARKED, Long.class, maxAttempts);
    }

    private Number oldestPendingAgeInSeconds() {
        var oldest = jdbc.query(OLDEST_PENDING, resultSet -> resultSet.next()
                ? resultSet.getTimestamp(1, Calendar.getInstance(TimeZone.getTimeZone("UTC")))
                : null);
        return oldest == null ? 0 : Duration.between(oldest.toInstant(), clock.instant()).toSeconds();
    }

    private static double orNaN(Supplier<Number> query) {
        try {
            return query.get().doubleValue();
        } catch (DataAccessException unavailable) {
            return Double.NaN;
        }
    }
}
