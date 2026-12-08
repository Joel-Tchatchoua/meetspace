package com.accenture.meetspace.user.units;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEvent;
import com.accenture.meetspace.user.profile.domain.events.UserActivated;
import com.accenture.meetspace.user.profile.domain.events.UserDeactivated;
import com.accenture.meetspace.user.profile.domain.events.UserRegistered;
import com.accenture.meetspace.user.profile.infrastructure.adapters.out.messaging.UserActivatedTranslator;
import com.accenture.meetspace.user.profile.infrastructure.adapters.out.messaging.UserDeactivatedTranslator;
import com.accenture.meetspace.user.profile.infrastructure.adapters.out.messaging.UserRegisteredTranslator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Integration event translators")
class IntegrationEventTranslatorsTest {

    private static final UUID EVENT_ID = UUID.randomUUID();
    private static final Instant OCCURRED_ON = Instant.parse("2026-11-02T06:00:00Z");
    private static final UUID USER_ID = UUID.randomUUID();
    private static final String USERNAME = "jsmith";

    private static void assertEnvelope(IntegrationEvent event, String eventType) {
        assertThat(event.eventId()).isEqualTo(EVENT_ID);
        assertThat(event.eventType()).isEqualTo(eventType);
        assertThat(event.schemaVersion()).isEqualTo(1);
        assertThat(event.entityType()).isEqualTo("user");
        assertThat(event.entityId()).isEqualTo(USER_ID);
        assertThat(event.occurredOn()).isEqualTo(OCCURRED_ON);
    }

    @Test
    @DisplayName("translate a registered user into user.registered v1")
    void translateARegisteredUser() {
        var translator = new UserRegisteredTranslator();

        var event = translator.translate(new UserRegistered(EVENT_ID, OCCURRED_ON, USER_ID, USERNAME));

        assertThat(translator.translates()).isEqualTo(UserRegistered.class);
        assertEnvelope(event, "user.registered");
        assertThat(event.payload()).isEqualTo(new UserRegisteredTranslator.Payload(USER_ID, USERNAME));
    }

    @Test
    @DisplayName("translate an activated user into user.activated v1")
    void translateAnActivatedUser() {
        var translator = new UserActivatedTranslator();

        var event = translator.translate(new UserActivated(EVENT_ID, OCCURRED_ON, USER_ID, USERNAME));

        assertThat(translator.translates()).isEqualTo(UserActivated.class);
        assertEnvelope(event, "user.activated");
        assertThat(event.payload()).isEqualTo(new UserActivatedTranslator.Payload(USER_ID, USERNAME));
    }

    @Test
    @DisplayName("translate a deactivated user into user.deactivated v1")
    void translateADeactivatedUser() {
        var deactivatedBy = UUID.randomUUID();
        var translator = new UserDeactivatedTranslator();

        var event = translator.translate(new UserDeactivated(EVENT_ID, OCCURRED_ON, USER_ID, USERNAME,
                deactivatedBy));

        assertThat(translator.translates()).isEqualTo(UserDeactivated.class);
        assertEnvelope(event, "user.deactivated");
        assertThat(event.payload()).isEqualTo(new UserDeactivatedTranslator.Payload(USER_ID, USERNAME,
                deactivatedBy));
    }
}
