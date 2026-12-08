package com.accenture.meetspace.user.e2e;

import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityOperation;
import com.accenture.meetspace.user.units.stubs.InMemoryIdentityProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@UserE2ETest
@DisplayName("PATCH /api/v1/users/{id}/status")
class ChangeUserStatusE2ETest {

    @Autowired
    RestTestClient client;

    @Autowired
    UserFixtures fixtures;

    @Autowired
    InMemoryIdentityProvider identityProvider;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void keycloakRecovers() {
        identityProvider.recover();
    }

    private List<Map<String, Object>> outboxEventsOf(UUID userId) {
        return jdbc.queryForList("select event_type, entity_type, payload from outbox_events where entity_id = ? "
                + "order by sequence", userId.toString());
    }

    private RestTestClient.ResponseSpec changeStatus(Object id, boolean active, String bearer) {
        return client.patch()
                .uri("/api/v1/users/{id}/status", id)
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("active", active))
                .exchange();
    }

    @Nested
    @DisplayName("deactivates a user")
    class Deactivates {

        @Test
        @DisplayName("and answers with the new status")
        void andAnswersWithTheNewStatus() {
            var userId = fixtures.registered("jsmith");

            changeStatus(userId, false, fixtures.adminBearer("root"))
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.userId").isEqualTo(userId.toString())
                    .jsonPath("$.active").isEqualTo(false);
        }

        @Test
        @DisplayName("and announces it through the outbox, in the same transaction")
        void andAnnouncesItThroughTheOutbox() {
            var userId = fixtures.registered("jsmith");
            var adminBearer = fixtures.adminBearer("root");

            changeStatus(userId, false, adminBearer).expectStatus().isOk();

            assertThat(outboxEventsOf(userId)).last().satisfies(event -> {
                assertThat(event.get("event_type")).isEqualTo("user.deactivated");
                assertThat(event.get("entity_type")).isEqualTo("user");
                assertThat((String) event.get("payload")).contains(userId.toString()).contains("jsmith")
                        .contains(fixtures.adminId("root").toString());
            });
        }

        @Test
        @DisplayName("but keeps the user active and announces nothing when Keycloak fails")
        void butKeepsTheUserActiveWhenKeycloakFails() {
            var userId = fixtures.registered("jsmith");
            var adminBearer = fixtures.adminBearer("root");
            identityProvider.failOn(IdentityOperation.DISABLE_USER);

            changeStatus(userId, false, adminBearer)
                    .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("IDENTITY_PROVIDER_UNAVAILABLE")
                    .jsonPath("$.service").isEqualTo("user");

            assertThat(outboxEventsOf(userId)).extracting(event -> event.get("event_type"))
                    .containsExactly("user.registered");
            client.get()
                    .uri("/api/v1/profile")
                    .header(HttpHeaders.AUTHORIZATION, fixtures.employeeBearer("jsmith"))
                    .exchange()
                    .expectStatus().isOk();
        }

        @Test
        @DisplayName("who then gets 403 on any endpoint, even with a valid token")
        void whoThenGets403OnAnyEndpoint() {
            var userId = fixtures.registered("jsmith");
            changeStatus(userId, false, fixtures.adminBearer("root")).expectStatus().isOk();

            client.get()
                    .uri("/api/v1/profile")
                    .header(HttpHeaders.AUTHORIZATION, fixtures.employeeBearer("jsmith"))
                    .exchange()
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ACCOUNT_DISABLED")
                    .jsonPath("$.service").isEqualTo("meetspace");
        }
    }

    @Test
    @DisplayName("activates a user again, and announces it through the outbox")
    void activatesAUserAgain() {
        var userId = fixtures.registered("jsmith");
        changeStatus(userId, false, fixtures.adminBearer("root")).expectStatus().isOk();

        changeStatus(userId, true, fixtures.adminBearer("root"))
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.active").isEqualTo(true);

        assertThat(outboxEventsOf(userId)).extracting(event -> event.get("event_type"))
                .containsExactly("user.registered", "user.deactivated", "user.activated");
        client.get()
                .uri("/api/v1/profile")
                .header(HttpHeaders.AUTHORIZATION, fixtures.employeeBearer("jsmith"))
                .exchange()
                .expectStatus().isOk();
    }

    @Nested
    @DisplayName("rejects")
    class Rejects {

        @Test
        @DisplayName("an admin deactivating their own account with 409")
        void anAdminDeactivatingTheirOwnAccount() {
            var adminId = fixtures.adminId("root");

            changeStatus(adminId, false, fixtures.adminBearer("root"))
                    .expectStatus().isEqualTo(409)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("CANNOT_DEACTIVATE_OWN_ACCOUNT");
        }

        @Test
        @DisplayName("an unknown user with 404")
        void anUnknownUser() {
            changeStatus(UUID.randomUUID(), false, fixtures.adminBearer("root"))
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("an employee with 403")
        void anEmployee() {
            var userId = fixtures.registered("jsmith");

            changeStatus(userId, false, fixtures.employeeBearer("jsmith"))
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
        }

        @Test
        @DisplayName("a missing status with 400")
        void aMissingStatus() {
            var userId = fixtures.registered("jsmith");

            client.patch()
                    .uri("/api/v1/users/{id}/status", userId)
                    .header(HttpHeaders.AUTHORIZATION, fixtures.adminBearer("root"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of())
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("active");
        }
    }
}
