package com.accenture.meetspace.room.integration.messaging;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventListener;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.rabbit.RabbitOutboxMessageSender;
import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBroker;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwtConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@E2ETest
@Import({RabbitTestBrokerConfiguration.class, TestJwtConfiguration.class,
        UsersProjectionE2ETest.CallerEndpoint.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:tc:mysql:8.4:///meetspace_room_service",
        "meetspace.users-projection.queue=" + UsersProjectionE2ETest.QUEUE,
        "meetspace.messaging.consumers.retry-delay=20ms",
        "meetspace.messaging.consumers.max-retry-delay=50ms"
})
@DisplayName("Projecting the users of the user service, on MySQL and RabbitMQ")
class UsersProjectionE2ETest {

    static final String QUEUE = "room.user-events";
    private static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";
    private static final Duration PATIENCE = Duration.ofSeconds(10);
    private static final String USERNAME = "jsmith";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    OutboxProperties outboxProperties;

    @Autowired
    List<Declarables> topologies;

    @Autowired
    RestTestClient client;

    @Autowired
    TestJwts jwts;

    private final RabbitAdmin admin = new RabbitAdmin(RabbitTestBroker.connectionFactory());
    private final RabbitTemplate broker = new RabbitTemplate(RabbitTestBroker.connectionFactory());
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void emptyTheQueues() {
        admin.purgeQueue(QUEUE, false);
        admin.purgeQueue(DEAD_LETTER_QUEUE, false);
    }

    private UUID publish(String type, long sequence) {
        var eventId = UUID.randomUUID();
        publish(eventId, type, sequence);
        return eventId;
    }

    private void publish(UUID eventId, String type, long sequence) {
        new RabbitOutboxMessageSender(RabbitTestBroker.connectionFactory(), outboxProperties)
                .send(new OutboxMessage(eventId, type, 1, "user", userId, sequence, Instant.now(),
                        "{\"userId\":\"" + userId + "\",\"username\":\"" + USERNAME + "\",\"deactivatedBy\":\""
                                + UUID.randomUUID() + "\"}"));
    }

    private void awaitProcessed(UUID eventId) {
        await().atMost(PATIENCE).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "select count(*) from processed_events where event_id = ? and consumer = ?", Integer.class,
                eventId.toString(), QUEUE)).isOne());
    }

    private RestTestClient.ResponseSpec callAs(String bearer) {
        return client.get().uri(CallerEndpoint.PATH).header(HttpHeaders.AUTHORIZATION, bearer).exchange();
    }

    private String employee() {
        return "Bearer " + jwts.employee(USERNAME);
    }

    @Test
    @DisplayName("binds its queue to the three user events, dead-lettering to its own DLQ")
    void bindsItsQueueToTheThreeUserEvents() {
        var bindings = topologies.stream()
                .flatMap(declarables -> declarables.getDeclarables().stream())
                .filter(Binding.class::isInstance).map(Binding.class::cast)
                .filter(binding -> binding.getDestination().equals(QUEUE))
                .map(Binding::getRoutingKey)
                .toList();

        assertThat(bindings).containsExactlyInAnyOrder("user.registered", "user.activated", "user.deactivated");
    }

    @Test
    @DisplayName("lets a registered user in, as the user known to the user service")
    void letsARegisteredUserIn() {
        awaitProcessed(publish("user.registered", 1));

        callAs(employee())
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.userId").isEqualTo(userId.toString());
    }

    @Test
    @DisplayName("refuses a user it does not know yet with 403 PROFILE_NOT_FOUND")
    void refusesAnUnknownUser() {
        callAs(employee())
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("PROFILE_NOT_FOUND");
    }

    @Test
    @DisplayName("refuses a deactivated user with 403 ACCOUNT_DISABLED, then lets them in once reactivated")
    void refusesADeactivatedUserUntilReactivated() {
        awaitProcessed(publish("user.registered", 1));
        awaitProcessed(publish("user.deactivated", 2));

        callAs(employee())
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("ACCOUNT_DISABLED");

        awaitProcessed(publish("user.activated", 3));

        callAs(employee()).expectStatus().isOk();
    }

    @Test
    @DisplayName("ignores an older event that arrives late")
    void ignoresAnOlderEventArrivingLate() {
        awaitProcessed(publish("user.registered", 1));
        awaitProcessed(publish("user.deactivated", 3));

        awaitProcessed(publish("user.activated", 2));

        assertThat(jdbc.queryForMap("select active, last_sequence from known_users where id = ?",
                userId.toString()))
                .containsEntry("active", false)
                .containsEntry("last_sequence", 3L);
    }

    @Test
    @DisplayName("builds the user from a deactivation that arrives before the registration")
    void buildsTheUserFromAnEarlyDeactivation() {
        awaitProcessed(publish("user.deactivated", 2));
        awaitProcessed(publish("user.registered", 1));

        callAs(employee())
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("ACCOUNT_DISABLED");
    }

    @Test
    @DisplayName("processes a duplicate event only once")
    void processesADuplicateOnlyOnce() {
        var registered = publish("user.registered", 1);
        awaitProcessed(registered);
        awaitProcessed(publish("user.deactivated", 2));

        publish(registered, "user.registered", 9);
        awaitProcessed(publish("user.deactivated", 3));

        assertThat(jdbc.queryForObject("select last_sequence from known_users where id = ?", Long.class,
                userId.toString())).isEqualTo(3L);
    }

    @Test
    @DisplayName("dead-letters at once an event without username, without blocking the queue")
    void deadLettersAnEventWithoutUsername() {
        var poison = MessageBuilder.withBody(("{\"userId\":\"" + userId + "\"}").getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SCHEMA_VERSION, 1)
                .setHeader(InboundEventListener.SEQUENCE, 1L)
                .build();
        broker.send(outboxProperties.exchange(), "user.registered", poison);

        var deadLetter = broker.receive(DEAD_LETTER_QUEUE, PATIENCE.toMillis());

        assertThat(deadLetter).isNotNull();
        assertThat(deadLetter.getBody()).isEqualTo(poison.getBody());
        awaitProcessed(publish("user.registered", 2));
        callAs(employee()).expectStatus().isOk();
    }

    @Test
    @DisplayName("lets a service token in without a profile, acting for no user")
    void letsAServiceTokenInWithoutAProfile() {
        callAs("Bearer " + jwts.service("reservation-service"))
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.userId").doesNotExist();
    }

    @Test
    @DisplayName("lets the room endpoints serve a known user")
    void letsTheRoomEndpointsServeAKnownUser() {
        awaitProcessed(publish("user.registered", 1));

        client.get().uri("/api/v1/sites").header(HttpHeaders.AUTHORIZATION, employee())
                .exchange()
                .expectStatus().isOk();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class CallerEndpoint {

        static final String PATH = "/api/v1/test/caller";

        @Bean
        RouterFunction<ServerResponse> callerEndpoint() {
            return RouterFunctions.route().GET(PATH, RequestPredicates.version("v1"), request -> ServerResponse.ok().body(
                    request.attribute(AuthenticatedUser.ID_ATTRIBUTE)
                            .map(userId -> Map.of("userId", userId))
                            .orElseGet(Map::of))).build();
        }
    }
}
