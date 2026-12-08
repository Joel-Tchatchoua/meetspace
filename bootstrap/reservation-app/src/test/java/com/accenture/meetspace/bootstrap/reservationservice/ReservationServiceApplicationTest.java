package com.accenture.meetspace.bootstrap.reservationservice;

import com.accenture.meetspace.bootstrap.infrastructure.users.ProjectedUserFilter;
import com.accenture.meetspace.bootstrap.reservationservice.adapters.HttpRoomCatalog;
import com.accenture.meetspace.bootstrap.reservationservice.adapters.HttpUserDirectory;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.http.StubHttpServer;
import com.accenture.meetspace.bootstrap.test.integration.DatabaseTables;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwtConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.exceptions.RoomServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.exceptions.UserServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@E2ETest
@Import({RabbitTestBrokerConfiguration.class, TestJwtConfiguration.class})
@DisplayName("reservation-service")
class ReservationServiceApplicationTest {

    private static final StubHttpServer SERVICES = new StubHttpServer();
    private static final String TOKEN = "{\"access_token\":\"service-token\",\"token_type\":\"Bearer\","
            + "\"expires_in\":300}";
    private static final String SERVICE_BEARER = "Bearer service-token";
    private static final UUID ROOM_ID = UUID.randomUUID();
    private static final UUID SITE_ID = UUID.randomUUID();
    private static final String ROOM_PATH = "/api/v1/rooms/" + ROOM_ID;
    private static final String ROOM = """
            {"id":"%s","code":"R101","name":"Dodo","floor":1,"capacity":8,"status":"ACTIVE","amenities":[],
             "site":{"id":"%s","code":"EBN","name":"Ebène","timeZone":"Indian/Mauritius"}}
            """.formatted(ROOM_ID, SITE_ID);

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.room.base-url", SERVICES::url);
        registry.add("spring.http.serviceclient.room.read-timeout", () -> "300ms");
        registry.add("spring.http.serviceclient.user.base-url", SERVICES::url);
        registry.add("spring.security.oauth2.client.provider.keycloak.token-uri", () -> SERVICES.url() + "/token");
    }

    @AfterAll
    static void stopTheServices() {
        SERVICES.close();
    }

    @Autowired
    RoomCatalog rooms;

    @Autowired
    UserDirectory users;

    @BeforeEach
    void givenAKeycloakThatGivesServiceTokens() {
        SERVICES.reset();
        SERVICES.respond("POST", "/token", 200, TOKEN);
    }

    @Test
    @DisplayName("remplace les replis par les adaptateurs HTTP et projette les utilisateurs")
    void wiresTheHttpAdaptersAndTheUsersProjection(@Autowired ProjectedUserFilter filter,
                                                   @Autowired DataSource dataSource) throws SQLException {
        assertThat(rooms).isInstanceOf(HttpRoomCatalog.class);
        assertThat(users).isInstanceOf(HttpUserDirectory.class);
        assertThat(filter).isNotNull();
        assertThat(DatabaseTables.of(dataSource)).containsExactlyInAnyOrder("reservations",
                "reservation_attendees", "room_occupancy", "outbox_events", "processed_events", "known_users");
    }

    @Nested
    @DisplayName("trouve une salle dans room-service")
    class Rooms {

        @Test
        @DisplayName("avec un jeton de service")
        void withAServiceToken() {
            SERVICES.respond("GET", ROOM_PATH, 200, ROOM);

            assertThat(rooms.findById(ROOM_ID)).contains(new RoomDetails(ROOM_ID, "R101", "Dodo", 8, true, SITE_ID,
                    "Ebène", ZoneId.of("Indian/Mauritius")));
            assertThat(SERVICES.requests("GET", ROOM_PATH)).singleElement()
                    .satisfies(request -> assertThat(request.authorization()).isEqualTo(SERVICE_BEARER));
        }

        @Test
        @DisplayName("absente quand room-service ne la connaît pas")
        void asAbsentWhenUnknown() {
            assertThat(rooms.findById(ROOM_ID)).isEmpty();
            assertThat(SERVICES.requests("GET", ROOM_PATH)).hasSize(1);
        }

        @Test
        @DisplayName("après un 503 passager, en rejouant l'appel")
        void afterATransientFailure() {
            SERVICES.respond("GET", ROOM_PATH, 503, "");
            SERVICES.respond("GET", ROOM_PATH, 200, ROOM);

            assertThat(rooms.findById(ROOM_ID)).isPresent();
            assertThat(SERVICES.requests("GET", ROOM_PATH)).hasSize(2);
        }

        @Test
        @DisplayName("ou signale room-service indisponible après trois tentatives")
        void orReportsItUnavailable() {
            SERVICES.respond("GET", ROOM_PATH, 503, "");

            assertThatThrownBy(() -> rooms.findById(ROOM_ID)).isInstanceOf(RoomServiceUnavailableException.class);
            assertThat(SERVICES.requests("GET", ROOM_PATH)).hasSize(3);
        }

        @Test
        @DisplayName("ou signale room-service indisponible quand il répond trop tard")
        void orReportsItUnavailableWhenTooLate() {
            SERVICES.respondLate("GET", ROOM_PATH, Duration.ofSeconds(1), 200, ROOM);

            assertThatThrownBy(() -> rooms.findById(ROOM_ID)).isInstanceOf(RoomServiceUnavailableException.class);
        }

        @Test
        @DisplayName("ou signale room-service indisponible sans rejouer quand il refuse le jeton")
        void orReportsItUnavailableWhenItRefusesTheToken() {
            SERVICES.respond("GET", ROOM_PATH, 403, "");

            assertThatThrownBy(() -> rooms.findById(ROOM_ID)).isInstanceOf(RoomServiceUnavailableException.class);
            assertThat(SERVICES.requests("GET", ROOM_PATH)).hasSize(1);
        }
    }

    @Nested
    @DisplayName("interroge user-service")
    class Users {

        private final UUID userId = UUID.randomUUID();

        @Test
        @DisplayName("pour un invité par son username, avec un jeton de service")
        void forAnInviteeByUsername() {
            SERVICES.respond("GET", "/api/v1/users/by-username/jsmith", 200,
                    "{\"id\":\"" + userId + "\",\"username\":\"jsmith\",\"active\":false}");

            assertThat(users.findByUsername("jsmith")).contains(new Invitee("jsmith", userId, false));
            assertThat(SERVICES.requests("GET", "/api/v1/users/by-username/jsmith")).singleElement()
                    .satisfies(request -> assertThat(request.authorization()).isEqualTo(SERVICE_BEARER));
        }

        @Test
        @DisplayName("pour un username inconnu, trouvé absent")
        void forAnUnknownUsername() {
            assertThat(users.findByUsername("ghost")).isEmpty();
        }

        @Test
        @DisplayName("pour les usernames de plusieurs utilisateurs en un appel")
        void forTheUsernamesOfSeveralUsers() {
            var other = UUID.randomUUID();
            SERVICES.respond("GET", "/api/v1/users/usernames", 200,
                    "{\"" + userId + "\":\"jsmith\",\"" + other + "\":\"jdoe\"}");

            assertThat(users.usernamesOf(Set.of(userId, other)))
                    .isEqualTo(Map.of(userId, "jsmith", other, "jdoe"));
            assertThat(SERVICES.requests("GET", "/api/v1/users/usernames")).singleElement()
                    .satisfies(request -> assertThat(request.query()).contains(userId.toString())
                            .contains(other.toString()));
        }

        @Test
        @DisplayName("sans appel quand aucun utilisateur n'est demandé")
        void forNoUsernameWhenGivenNoUser() {
            assertThat(users.usernamesOf(Set.of())).isEmpty();
            assertThat(SERVICES.requests("GET", "/api/v1/users/usernames")).isEmpty();
        }

        @Test
        @DisplayName("ou signale user-service indisponible")
        void orReportsItUnavailable() {
            SERVICES.respond("GET", "/api/v1/users/by-username/jsmith", 502, "");

            assertThatThrownBy(() -> users.findByUsername("jsmith"))
                    .isInstanceOf(UserServiceUnavailableException.class);
        }
    }

    @Test
    @DisplayName("répond 503 ROOM_SERVICE_UNAVAILABLE à une réservation quand room-service est tombé")
    void answers503ToABookingWhileRoomServiceIsDown(@Autowired RestTestClient client, @Autowired TestJwts jwts,
                                                    @Autowired JdbcTemplate jdbc) {
        jdbc.update("insert into known_users (id, username, active, last_sequence) values (?, 'jsmith', true, 1)",
                UUID.randomUUID().toString());
        SERVICES.respond("GET", ROOM_PATH, 503, "");

        client.post().uri("/api/v1/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwts.employee("jsmith"))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("roomId", ROOM_ID, "title", "Sprint planning", "date", "2030-11-05",
                        "startTime", "10:00", "endTime", "11:00", "inviteeUsernames", List.of(),
                        "externalGuests", 0))
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.code").isEqualTo("ROOM_SERVICE_UNAVAILABLE");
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
}
