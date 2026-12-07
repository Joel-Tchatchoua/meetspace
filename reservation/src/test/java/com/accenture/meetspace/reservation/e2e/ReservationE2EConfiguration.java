package com.accenture.meetspace.reservation.e2e;

import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import com.accenture.meetspace.reservation.units.stubs.InMemoryRoomCatalog;
import com.accenture.meetspace.reservation.units.stubs.InMemoryUserDirectory;
import com.accenture.meetspace.reservation.units.stubs.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

@TestConfiguration(proxyBeanMethods = false)
class ReservationE2EConfiguration {

    @Bean
    InMemoryUserDirectory inMemoryUserDirectory() {
        return new InMemoryUserDirectory();
    }

    @Bean
    InMemoryRoomCatalog inMemoryRoomCatalog() {
        return new InMemoryRoomCatalog();
    }

    @Bean
    @Primary
    MutableClock mutableClock() {
        return new MutableClock(ReservationFixtures.MONDAY_10_AM);
    }

    @Bean
    DirectoryAuthenticatedUserFilter directoryAuthenticatedUserFilter(InMemoryUserDirectory directory) {
        return new DirectoryAuthenticatedUserFilter(directory);
    }

    @Bean
    ReservationFixtures reservationFixtures(ApplicationContext context, TestJwts jwts, InMemoryUserDirectory directory,
                                            InMemoryRoomCatalog rooms, MutableClock clock, JdbcTemplate jdbc) {
        return new ReservationFixtures(context, jwts, directory, rooms, clock, jdbc);
    }
}
