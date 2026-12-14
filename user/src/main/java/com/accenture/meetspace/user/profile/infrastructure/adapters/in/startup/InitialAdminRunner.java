package com.accenture.meetspace.user.profile.infrastructure.adapters.in.startup;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.domain.DomainException;
import com.accenture.meetspace.user.profile.application.usecases.command.createinitialadmin.CreateInitialAdminCommand;
import com.accenture.meetspace.user.profile.application.usecases.command.createinitialadmin.CreateInitialAdminResponse;
import com.accenture.meetspace.user.profile.domain.exceptions.ExternalServiceUnavailableException;
import com.accenture.meetspace.user.profile.domain.exceptions.InitialAdminNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

import java.time.Duration;

/**
 * Keycloak may start after this service (no start order in Kubernetes) or still be importing the realm:
 * the profile is retried for {@code waitFor}, and the service only reports ready once the runner is done.
 */
public class InitialAdminRunner implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(InitialAdminRunner.class);

    private final CommandBus commandBus;
    private final String username;
    private final RetryTemplate retryTemplate;

    public InitialAdminRunner(CommandBus commandBus, String username, Duration waitFor) {
        this.commandBus = commandBus;
        this.username = username;
        this.retryTemplate = new RetryTemplate(retryPolicy(waitFor));
    }

    @Override
    public void run(ApplicationArguments arguments) {
        try {
            var response = retryTemplate.execute(this::createProfile);
            if (response.created()) {
                LOGGER.info("Created the profile of the initial admin {}", username);
            }
        } catch (RetryException failure) {
            if (!(failure.getCause() instanceof DomainException cause)) {
                throw new IllegalStateException("Could not create the profile of the initial admin", failure.getCause());
            }
            LOGGER.warn("Could not create the profile of the initial admin {}: {}", username, cause.getMessage());
        }
    }

    private CreateInitialAdminResponse createProfile() {
        try {
            return commandBus.dispatch(new CreateInitialAdminCommand(username));
        } catch (ExternalServiceUnavailableException | InitialAdminNotFoundException exception) {
            LOGGER.info("Initial admin {} not available yet: {}", username, exception.getMessage());
            throw exception;
        }
    }

    private static RetryPolicy retryPolicy(Duration waitFor) {
        if (waitFor.isZero() || waitFor.isNegative()) {
            return RetryPolicy.builder().maxRetries(0).build();
        }
        return RetryPolicy.builder()
                .includes(ExternalServiceUnavailableException.class, InitialAdminNotFoundException.class)
                .maxRetries(Long.MAX_VALUE)
                .timeout(waitFor)
                .delay(Duration.ofSeconds(1))
                .multiplier(2)
                .maxDelay(Duration.ofSeconds(15))
                .build();
    }
}
