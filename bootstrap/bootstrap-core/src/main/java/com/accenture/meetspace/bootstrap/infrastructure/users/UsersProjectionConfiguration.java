package com.accenture.meetspace.bootstrap.infrastructure.users;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.EventSubscription;
import com.accenture.meetspace.bootstrap.infrastructure.web.security.ProblemDetailsWriter;
import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.stream.Stream;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(UsersProjectionConfiguration.QUEUE_PROPERTY)
public class UsersProjectionConfiguration {

    public static final String QUEUE_PROPERTY = "meetspace.users-projection.queue";

    private static final Location MIGRATIONS = new Location("classpath:db/projection/users");

    @Bean
    KnownUsers knownUsers(JdbcTemplate jdbc) {
        return new KnownUsers(jdbc);
    }

    @Bean
    EventSubscription usersProjectionSubscription(@Value("${" + QUEUE_PROPERTY + "}") String queue,
                                                  KnownUsers knownUsers) {
        return new EventSubscription(queue, KnownUserHandler.all(knownUsers));
    }

    @Bean
    FlywayConfigurationCustomizer usersProjectionMigrations() {
        return configuration -> configuration.locations(
                Stream.concat(Stream.of(configuration.getLocations()), Stream.of(MIGRATIONS))
                        .toArray(Location[]::new));
    }

    @Bean
    ProjectedUserFilter projectedUserFilter(KnownUsers knownUsers, ProblemDetailsWriter problemDetailsWriter) {
        return new ProjectedUserFilter(knownUsers, problemDetailsWriter);
    }
}
