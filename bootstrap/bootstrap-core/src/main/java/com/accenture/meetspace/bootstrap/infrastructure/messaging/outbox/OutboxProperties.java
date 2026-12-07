package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("meetspace.outbox")
public record OutboxProperties(@DefaultValue("rabbit") Sender sender,
                               @DefaultValue("meetspace.events") String exchange,
                               @DefaultValue("5s") Duration confirmTimeout,
                               @DefaultValue Relay relay,
                               @DefaultValue Purge purge) {

    public enum Sender {
        RABBIT,
        LOG
    }

    public record Relay(@DefaultValue("true") boolean enabled,
                        @DefaultValue("1s") Duration pollInterval,
                        @DefaultValue("100") int batchSize,
                        @DefaultValue("10") int maxAttempts) {
    }

    public record Purge(@DefaultValue("7d") Duration retention,
                        @DefaultValue("0 0 3 * * *") String cron,
                        @DefaultValue("1000") int batchSize) {
    }
}
