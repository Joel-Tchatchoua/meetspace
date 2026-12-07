package com.accenture.meetspace.bootstrap.app;

import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.client.RestTestClient;

@E2ETest
@TestPropertySource(properties = {
        "spring.rabbitmq.host=localhost",
        "spring.rabbitmq.port=1",
        "spring.rabbitmq.connection-timeout=1s"
})
@DisplayName("Sondes de santé, RabbitMQ injoignable")
class MonolithHealthWithoutBrokerE2ETest {

    @Autowired
    RestTestClient client;

    @Test
    @DisplayName("la readiness retire l'instance du trafic")
    void readinessTakesTheInstanceOutOfTraffic() {
        client.get()
                .uri("/actuator/health/readiness")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().json("{\"status\":\"DOWN\"}", JsonCompareMode.STRICT);
    }

    @Test
    @DisplayName("la liveness reste UP : redémarrer l'instance ne réparerait pas le broker")
    void livenessStaysUp() {
        client.get()
                .uri("/actuator/health/liveness")
                .exchange()
                .expectStatus().isOk()
                .expectBody().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT);
    }
}
