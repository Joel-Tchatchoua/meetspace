package com.accenture.meetspace.bootstrap.userservice;

import com.accenture.meetspace.bootstrap.infrastructure.users.ProjectedUserFilter;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.http.StubHttpServer;
import com.accenture.meetspace.bootstrap.test.integration.DatabaseTables;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwtConfiguration;
import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import com.accenture.meetspace.bootstrap.userservice.adapters.HttpSiteCatalog;
import com.accenture.meetspace.user.profile.application.port.out.site.SiteCatalog;
import com.accenture.meetspace.user.profile.domain.exceptions.ExternalServiceUnavailableException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@E2ETest
@Import({RabbitTestBrokerConfiguration.class, TestJwtConfiguration.class})
@DisplayName("user-service")
class UserServiceApplicationTest {

    private static final StubHttpServer ROOM_SERVICE = new StubHttpServer();
    private static final UUID SITE_ID = UUID.randomUUID();
    private static final String SITE_PATH = "/api/v1/sites/" + SITE_ID;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.room.base-url", ROOM_SERVICE::url);
        registry.add("spring.security.oauth2.client.provider.keycloak.token-uri",
                () -> ROOM_SERVICE.url() + "/token");
    }

    @AfterAll
    static void stopRoomService() {
        ROOM_SERVICE.close();
    }

    @Autowired
    SiteCatalog sites;

    @BeforeEach
    void givenAKeycloakThatGivesServiceTokens() {
        ROOM_SERVICE.reset();
        ROOM_SERVICE.respond("POST", "/token", 200,
                "{\"access_token\":\"service-token\",\"token_type\":\"Bearer\",\"expires_in\":300}");
    }

    @Test
    @DisplayName("remplace le repli par l'adaptateur HTTP, sans projection des utilisateurs")
    void wiresTheHttpAdapterWithoutUsersProjection(@Autowired ApplicationContext context,
                                                   @Autowired DataSource dataSource) throws SQLException {
        assertThat(sites).isInstanceOf(HttpSiteCatalog.class);
        assertThat(context.getBeanNamesForType(ProjectedUserFilter.class)).isEmpty();
        assertThat(DatabaseTables.of(dataSource))
                .containsExactlyInAnyOrder("users", "outbox_events", "processed_events");
    }

    @Test
    @DisplayName("sait qu'un site existe quand room-service le trouve, avec un jeton de service")
    void knowsASiteExists() {
        ROOM_SERVICE.respond("GET", SITE_PATH, 200, "");

        assertThat(sites.exists(SITE_ID)).isTrue();
        assertThat(ROOM_SERVICE.requests("GET", SITE_PATH)).singleElement()
                .satisfies(request -> assertThat(request.authorization()).isEqualTo("Bearer service-token"));
    }

    @Test
    @DisplayName("sait qu'un site n'existe pas quand room-service répond 404")
    void knowsASiteDoesNotExist() {
        assertThat(sites.exists(SITE_ID)).isFalse();
    }

    @Test
    @DisplayName("signale room-service indisponible quand il reste en erreur")
    void reportsRoomServiceUnavailable() {
        ROOM_SERVICE.respond("GET", SITE_PATH, 503, "");

        assertThatThrownBy(() -> sites.exists(SITE_ID)).isInstanceOf(ExternalServiceUnavailableException.class);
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
    @DisplayName("répond 404 USER_NOT_FOUND à un service qui cherche un username inconnu")
    void answersAnUnknownUsernameToAService(@Autowired RestTestClient client, @Autowired TestJwts jwts) {
        client.get().uri("/api/v1/users/by-username/ghost")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwts.service("service-account-meetspace-backend"))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.code").isEqualTo("USER_NOT_FOUND");
    }
}
