package com.accenture.meetspace.user.e2e;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

@UserE2ETest
@DisplayName("GET /v3/api-docs")
class OpenApiE2ETest {

    @Autowired
    RestTestClient client;

    @Test
    @DisplayName("déclare le jeton Bearer pour que Swagger UI propose Authorize, sauf sur la connexion")
    void declaresTheBearerTokenExceptOnLogin() {
        client.get().uri("/v3/api-docs")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.components.securitySchemes.bearer-jwt.scheme").isEqualTo("bearer")
                .jsonPath("$.security[0].bearer-jwt").exists()
                .jsonPath("$.paths['/api/v1/auth/login'].post.security").isEmpty()
                .jsonPath("$.paths['/api/v1/profile'].get.security").doesNotExist();
    }
}
