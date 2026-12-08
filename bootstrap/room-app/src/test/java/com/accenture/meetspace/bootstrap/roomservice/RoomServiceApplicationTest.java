package com.accenture.meetspace.bootstrap.roomservice;

import com.accenture.meetspace.bootstrap.infrastructure.users.ProjectedUserFilter;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.integration.DatabaseTables;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwtConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import com.accenture.meetspace.room.RoomApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.client.RestTestClient;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

@E2ETest
@Import({RabbitTestBrokerConfiguration.class, TestJwtConfiguration.class})
@DisplayName("room-service")
class RoomServiceApplicationTest {

    @Test
    @DisplayName("démarre le module room seul et projette les utilisateurs connus")
    void startsTheRoomModuleAloneAndProjectsTheUsers(@Autowired ApplicationContext context,
                                                     @Autowired DataSource dataSource) throws SQLException {
        assertThat(context.getBeanNamesForType(RoomApplication.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(ProjectedUserFilter.class)).hasSize(1);
        assertThat(DatabaseTables.of(dataSource)).containsExactlyInAnyOrder("sites", "meeting_rooms",
                "meeting_room_amenities", "room_bookings", "outbox_events", "processed_events", "known_users");
    }

    @Test
    @DisplayName("se déclare prêt sur sa sonde readiness")
    void isReady(@Autowired RestTestClient client) {
        client.get().uri("/actuator/health/readiness")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    @DisplayName("sert les sites à un autre service")
    void servesTheSitesToAnotherService(@Autowired RestTestClient client, @Autowired TestJwts jwts) {
        client.get().uri("/api/v1/sites")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwts.service("service-account-meetspace-backend"))
                .exchange()
                .expectStatus().isOk();
    }
}
