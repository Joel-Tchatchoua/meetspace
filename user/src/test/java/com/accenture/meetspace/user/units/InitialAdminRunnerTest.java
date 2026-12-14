package com.accenture.meetspace.user.units;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.user.profile.application.usecases.command.createinitialadmin.CreateInitialAdminResponse;
import com.accenture.meetspace.user.profile.domain.exceptions.IdentityProviderUnavailableException;
import com.accenture.meetspace.user.profile.domain.exceptions.InitialAdminNotFoundException;
import com.accenture.meetspace.user.profile.infrastructure.adapters.in.startup.InitialAdminRunner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@DisplayName("Initial admin runner")
class InitialAdminRunnerTest {

    private static final DefaultApplicationArguments NO_ARGUMENTS = new DefaultApplicationArguments();

    @Test
    @DisplayName("retries until Keycloak is up and knows the admin")
    void retriesUntilKeycloakIsUpAndKnowsTheAdmin() {
        var commandBus = new KeycloakReadyAfter(2);

        new InitialAdminRunner(commandBus, "meetspace-admin", Duration.ofMinutes(1)).run(NO_ARGUMENTS);

        assertThat(commandBus.attempts).isEqualTo(3);
    }

    @Test
    @DisplayName("tries once when no wait is configured")
    void triesOnceWhenNoWaitIsConfigured() {
        var commandBus = new KeycloakReadyAfter(Integer.MAX_VALUE);

        assertThatCode(() -> new InitialAdminRunner(commandBus, "meetspace-admin", Duration.ZERO).run(NO_ARGUMENTS))
                .doesNotThrowAnyException();
        assertThat(commandBus.attempts).isEqualTo(1);
    }

    @Test
    @DisplayName("gives up without failing the startup once the wait is over")
    void givesUpWithoutFailingTheStartupOnceTheWaitIsOver() {
        var commandBus = new KeycloakReadyAfter(Integer.MAX_VALUE);

        assertThatCode(() -> new InitialAdminRunner(commandBus, "meetspace-admin", Duration.ofMillis(1500))
                .run(NO_ARGUMENTS)).doesNotThrowAnyException();
        assertThat(commandBus.attempts).isBetween(2, 3);
    }

    private static final class KeycloakReadyAfter implements CommandBus {

        private final int failures;
        private int attempts;

        private KeycloakReadyAfter(int failures) {
            this.failures = failures;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <R> R dispatch(Command<R> command) {
            attempts++;
            if (attempts == 1 && failures > 0) {
                throw new IdentityProviderUnavailableException();
            }
            if (attempts <= failures) {
                throw new InitialAdminNotFoundException("meetspace-admin");
            }
            return (R) new CreateInitialAdminResponse(UUID.randomUUID(), true);
        }
    }
}
