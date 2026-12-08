package com.accenture.meetspace.user.e2e;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.Map;
import java.util.UUID;

@UserE2ETest
@DisplayName("Internal directory, reserved to the other services")
class InternalDirectoryE2ETest {

    @Autowired
    RestTestClient client;

    @Autowired
    UserFixtures fixtures;

    private RestTestClient.ResponseSpec get(String uri, String bearer, Object... variables) {
        return client.get().uri(uri, variables).header(HttpHeaders.AUTHORIZATION, bearer).exchange();
    }

    private String service() {
        return fixtures.serviceBearer("reservation-service");
    }

    @Nested
    @DisplayName("GET /api/v1/users/by-username/{username}")
    class ByUsername {

        private static final String URI = "/api/v1/users/by-username/{username}";

        @Test
        @DisplayName("gives the identity of a user to a service")
        void givesTheIdentityToAService() {
            var userId = fixtures.registered("jsmith");

            get(URI, service(), "jsmith")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(userId.toString())
                    .jsonPath("$.username").isEqualTo("jsmith")
                    .jsonPath("$.active").isEqualTo(true);
        }

        @Test
        @DisplayName("gives a deactivated user too, marked inactive")
        void givesADeactivatedUserToo() {
            var userId = fixtures.registered("jsmith");
            client.patch().uri("/api/v1/users/{id}/status", userId)
                    .header(HttpHeaders.AUTHORIZATION, fixtures.adminBearer("root"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("active", false))
                    .exchange()
                    .expectStatus().isOk();

            get(URI, service(), "jsmith")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.active").isEqualTo(false);
        }

        @Test
        @DisplayName("answers 404 USER_NOT_FOUND for an unknown username")
        void answers404ForAnUnknownUsername() {
            get(URI, service(), "ghost")
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("refuses a person with 403, even an admin")
        void refusesAPerson() {
            fixtures.registered("jsmith");

            get(URI, fixtures.employeeBearer("jsmith"), "jsmith")
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
            get(URI, fixtures.adminBearer("root"), "jsmith")
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/users/usernames")
    class Usernames {

        private static final String URI = "/api/v1/users/usernames?ids={first},{second},{unknown}";

        @Test
        @DisplayName("gives the usernames of the known ids to a service, leaving out the unknown ones")
        void givesTheUsernamesOfTheKnownIds() {
            var jsmith = fixtures.registered("jsmith");
            var jdoe = fixtures.registered("jdoe");
            var unknown = UUID.randomUUID();

            get(URI, service(), jsmith, jdoe, unknown)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.length()").isEqualTo(2)
                    .jsonPath("$['" + jsmith + "']").isEqualTo("jsmith")
                    .jsonPath("$['" + jdoe + "']").isEqualTo("jdoe");
        }

        @Test
        @DisplayName("refuses a person with 403")
        void refusesAPerson() {
            var jsmith = fixtures.registered("jsmith");

            get(URI, fixtures.employeeBearer("jsmith"), jsmith, jsmith, jsmith)
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
        }

        @Test
        @DisplayName("answers 400 for an id that is not a UUID")
        void answers400ForAnIdThatIsNotAUuid() {
            get("/api/v1/users/usernames?ids=not-a-uuid", service())
                    .expectStatus().isBadRequest();
        }
    }
}
