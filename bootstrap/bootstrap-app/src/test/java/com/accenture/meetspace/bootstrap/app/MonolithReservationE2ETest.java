package com.accenture.meetspace.bootstrap.app;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.JpaOutboxEventStore;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessageSender;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxRelay;
import com.accenture.meetspace.bootstrap.infrastructure.observability.TraceContextPropagation;
import com.accenture.meetspace.bootstrap.infrastructure.observability.TraceIdFilter;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBroker;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwtConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.messaging.UserDeactivatedHandler;
import com.accenture.meetspace.room.application.usecases.command.create.CreateRoomResponse;
import com.accenture.meetspace.room.application.usecases.command.create.CreateSiteResponse;
import com.accenture.meetspace.room.infrastructure.adapters.in.messaging.ReservationChangeHandler;
import com.accenture.meetspace.user.profile.application.port.out.identity.AuthTokens;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityProvider;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityUser;
import com.accenture.meetspace.user.profile.application.port.out.repository.UserRepository;
import com.accenture.meetspace.user.profile.domain.enums.RoleEnum;
import com.jayway.jsonpath.JsonPath;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@E2ETest
@AutoConfigureTracing
@Import({TestJwtConfiguration.class, RabbitTestBrokerConfiguration.class, MonolithReservationE2ETest.Wiring.class})
@TestPropertySource(properties = {
        "meetspace.reservation.listeners.enabled=true",
        "meetspace.room.listeners.enabled=true",
        "meetspace.messaging.consumers.retry-delay=20ms",
        "meetspace.messaging.consumers.max-retry-delay=50ms",
        "management.opentelemetry.tracing.export.schedule-delay=50ms"
})
@DisplayName("Réservations dans le monolithe")
class MonolithReservationE2ETest {

    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final String TUESDAY = "2026-11-03";

    @TestConfiguration(proxyBeanMethods = false)
    static class Wiring {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(MONDAY_10_AM, ZoneOffset.UTC);
        }

        @Bean
        InMemorySpanExporter spans() {
            return InMemorySpanExporter.create();
        }

        @Bean
        IdentityProvider acceptingIdentityProvider() {
            return new AcceptingIdentityProvider();
        }
    }

    static final class AcceptingIdentityProvider implements IdentityProvider {

        @Override
        public UUID createUser(String username, String email, String password, String firstName, String lastName,
                               RoleEnum role) {
            return UUID.randomUUID();
        }

        @Override
        public Optional<IdentityUser> findUser(String username) {
            return Optional.empty();
        }

        @Override
        public void deleteUser(UUID keycloakUserId) {
        }

        @Override
        public void changeRole(UUID keycloakUserId, RoleEnum role) {
        }

        @Override
        public void enableUser(UUID keycloakUserId) {
        }

        @Override
        public void disableUser(UUID keycloakUserId) {
        }

        @Override
        public Optional<AuthTokens> exchangeCredentials(String username, String password) {
            return Optional.empty();
        }

        @Override
        public void revokeRefreshToken(String refreshToken) {
        }
    }

    @Autowired
    RestTestClient client;

    @Autowired
    TestJwts jwts;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    RoomCatalog roomCatalog;

    @Autowired
    UserDirectory userDirectory;

    @Autowired
    JpaOutboxEventStore outboxStore;

    @Autowired
    OutboxMessageSender outboxSender;

    @Autowired
    OutboxProperties outboxProperties;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TraceContextPropagation propagation;

    @Autowired
    InMemorySpanExporter spans;

    private MonolithUsers users;
    private UUID adminId;
    private String admin;

    @BeforeEach
    void givenAnAdmin() {
        var broker = new RabbitAdmin(RabbitTestBroker.connectionFactory());
        broker.purgeQueue(UserDeactivatedHandler.QUEUE, false);
        broker.purgeQueue(ReservationChangeHandler.QUEUE, false);
        users = new MonolithUsers(userRepository, transactionManager);
        adminId = users.admin("root");
        admin = "Bearer " + jwts.admin("root");
    }

    private UUID site() {
        return client.post()
                .uri("/api/v1/sites")
                .header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", "EBN", "name", "Ebène", "address", "Cybercity, Ebène",
                        "timeZone", "Indian/Mauritius"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreateSiteResponse.class)
                .returnResult()
                .getResponseBody()
                .siteId();
    }

    private UUID room(UUID siteId) {
        return client.post()
                .uri("/api/v1/sites/{siteId}/rooms", siteId)
                .header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", "R101", "name", "Dodo", "floor", 1, "capacity", 8))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreateRoomResponse.class)
                .returnResult()
                .getResponseBody()
                .roomId();
    }

    private UUID book(String organizer, UUID roomId, String start, String end, List<String> invitees) {
        var location = client.post()
                .uri("/api/v1/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwts.employee(organizer))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("roomId", roomId, "title", "Sprint planning", "date", TUESDAY, "startTime", start,
                        "endTime", end, "inviteeUsernames", invitees))
                .exchange()
                .expectStatus().isCreated()
                .returnResult()
                .getResponseHeaders()
                .getLocation();
        var path = location.getPath();
        return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
    }

    private int relayTheOutbox() {
        return new OutboxRelay(outboxStore, outboxSender, transactionManager, outboxProperties,
                Clock.systemUTC(), propagation).relayBatch();
    }

    private Map<String, Object> reservation(UUID id) {
        return jdbc.queryForMap("select status, cancelled_by, cancellation_reason from reservations where id = ?",
                id.toString());
    }

    @Test
    @DisplayName("relie le port RoomCatalog du module reservation au module room")
    void linksTheRoomCatalogToTheRoomModule() {
        var siteId = site();
        var roomId = room(siteId);

        assertThat(roomCatalog.findById(roomId)).contains(new RoomDetails(roomId, "R101", "Dodo", 8, true, siteId,
                "Ebène", ZoneId.of("Indian/Mauritius")));
        assertThat(roomCatalog.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("relie le port UserDirectory du module reservation au module user, comptes inactifs compris")
    void linksTheUserDirectoryToTheUserModule() {
        var jsmith = users.employee("jsmith");
        var retired = users.employee("retired");
        users.deactivate(retired);

        assertThat(userDirectory.findByUsername("jsmith")).contains(new Invitee("jsmith", jsmith, true));
        assertThat(userDirectory.findByUsername("retired")).contains(new Invitee("retired", retired, false));
        assertThat(userDirectory.findByUsername("nobody")).isEmpty();
        assertThat(userDirectory.usernamesOf(Set.of(jsmith, retired, UUID.randomUUID())))
                .isEqualTo(Map.of(jsmith, "jsmith", retired, "retired"));
        assertThat(userDirectory.usernamesOf(Set.of())).isEmpty();
    }

    @Test
    @DisplayName("annule les réservations à venir d'un organisateur désactivé, de façon asynchrone")
    void cancelsTheUpcomingReservationsOfADeactivatedOrganizer() {
        var roomId = room(site());
        var jsmith = users.employee("jsmith");
        users.employee("akumar");
        var morning = book("jsmith", roomId, "09:00", "10:00", List.of("akumar"));
        var afternoon = book("jsmith", roomId, "14:00", "15:00", List.of());
        var akumars = book("akumar", roomId, "11:00", "12:00", List.of("jsmith"));
        relayTheOutbox();

        client.patch()
                .uri("/api/v1/users/{id}/status", jsmith)
                .header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("active", false))
                .exchange()
                .expectStatus().isOk();
        assertThat(reservation(morning)).containsEntry("status", "CONFIRMED");

        assertThat(relayTheOutbox()).isOne();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(reservation(afternoon))
                .containsEntry("status", "CANCELLED"));
        assertThat(reservation(morning))
                .containsEntry("status", "CANCELLED")
                .containsEntry("cancelled_by", adminId.toString())
                .containsEntry("cancellation_reason", "Organizer deactivated");
        assertThat(reservation(akumars)).containsEntry("status", "CONFIRMED");
        assertThat(jdbc.queryForList("select event_type from outbox_events where published_at is null",
                String.class)).containsExactly("reservation.cancelled", "reservation.cancelled");
    }

    private List<String> availableRoomsOn(UUID siteId, String start, String end) {
        var body = client.get()
                .uri("/api/v1/sites/{siteId}/rooms/available?date={date}&startTime={start}&endTime={end}", siteId,
                        TUESDAY, start, end)
                .header(HttpHeaders.AUTHORIZATION, admin)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        return JsonPath.read(body, "$.content[*].code");
    }

    @Test
    @DisplayName("tient à jour la disponibilité des salles à partir des événements de réservation")
    void keepsTheRoomAvailabilityUpToDateFromTheReservationEvents() {
        var siteId = site();
        var roomId = room(siteId);
        users.employee("jsmith");
        var reservationId = book("jsmith", roomId, "09:00", "10:00", List.of());
        assertThat(availableRoomsOn(siteId, "09:30", "10:30")).containsExactly("R101");

        assertThat(relayTheOutbox()).isOne();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(availableRoomsOn(siteId, "09:30",
                "10:30")).isEmpty());
        assertThat(availableRoomsOn(siteId, "10:00", "11:00")).containsExactly("R101");

        client.method(HttpMethod.DELETE)
                .uri("/api/v1/reservations/{id}", reservationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwts.employee("jsmith"))
                .exchange()
                .expectStatus().is2xxSuccessful();
        assertThat(relayTheOutbox()).isOne();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(availableRoomsOn(siteId, "09:30",
                "10:30")).containsExactly("R101"));
    }

    private List<SpanData> spansOf(String traceId) {
        return spans.getFinishedSpanItems().stream().filter(span -> span.getTraceId().equals(traceId)).toList();
    }

    @Test
    @DisplayName("suit une réservation sous un seul traceId, de la requête HTTP jusqu'au consumer room")
    void followsAReservationUnderASingleTrace() {
        var roomId = room(site());
        users.employee("jsmith");
        spans.reset();
        var traceId = client.post()
                .uri("/api/v1/reservations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwts.employee("jsmith"))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("roomId", roomId, "title", "Sprint planning", "date", TUESDAY, "startTime", "09:00",
                        "endTime", "10:00", "inviteeUsernames", List.of()))
                .exchange()
                .expectStatus().isCreated()
                .returnResult()
                .getResponseHeaders()
                .getFirst(TraceIdFilter.HEADER);
        assertThat(traceId).hasSize(32);

        assertThat(relayTheOutbox()).isOne();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(spansOf(traceId))
                .extracting(SpanData::getKind)
                .contains(SpanKind.SERVER, SpanKind.PRODUCER, SpanKind.CONSUMER));
        assertThat(spansOf(traceId))
                .extracting(SpanData::getName)
                .contains("outbox relay reservation.created", ReservationChangeHandler.QUEUE + " receive");
    }

    @Test
    @DisplayName("renvoie le traceId dans l'en-tête X-Trace-Id et dans le corps d'une erreur du module")
    void returnsTheTraceIdOfAnError() {
        var response = client.get()
                .uri("/api/v1/sites/{siteId}/rooms/available?startTime=09:00&endTime=10:00", site())
                .header(HttpHeaders.AUTHORIZATION, admin)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(Map.class)
                .returnResult();

        assertThat(response.getResponseBody()).containsEntry("traceId",
                response.getResponseHeaders().getFirst(TraceIdFilter.HEADER));
    }

    @Test
    @DisplayName("renvoie le traceId dans le corps d'un refus de la chaîne de sécurité")
    void returnsTheTraceIdOfASecurityRefusal() {
        var response = client.get()
                .uri("/api/v1/profile")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody(Map.class)
                .returnResult();

        assertThat(response.getResponseHeaders().getFirst(TraceIdFilter.HEADER)).hasSize(32);
        assertThat(response.getResponseBody()).containsEntry("traceId",
                response.getResponseHeaders().getFirst(TraceIdFilter.HEADER));
    }
}
