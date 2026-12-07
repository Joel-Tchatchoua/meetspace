package com.accenture.meetspace.bootstrap.app;

import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.client.RestTestClient;

@E2ETest
@Import(RabbitTestBrokerConfiguration.class)
@DisplayName("Sondes de santé, MySQL et RabbitMQ joignables")
class MonolithHealthE2ETest {

    @Autowired
    RestTestClient client;

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health/liveness", "/actuator/health/readiness"})
    @DisplayName("répondent UP sans token, sans rien révéler des composants")
    void answerUpWithoutToken(String probe) {
        client.get()
                .uri(probe)
                .exchange()
                .expectStatus().isOk()
                .expectBody().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT);
    }
}
