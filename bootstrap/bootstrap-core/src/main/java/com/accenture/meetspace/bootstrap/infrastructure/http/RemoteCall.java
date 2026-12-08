package com.accenture.meetspace.bootstrap.infrastructure.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public final class RemoteCall {

    private static final Logger LOGGER = LoggerFactory.getLogger(RemoteCall.class);
    private static final Set<HttpStatus> TRANSIENT_STATUSES = Set.of(HttpStatus.BAD_GATEWAY,
            HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.GATEWAY_TIMEOUT);
    private static final RetryPolicy POLICY = RetryPolicy.builder()
            .maxRetries(2)
            .delay(Duration.ofMillis(100))
            .multiplier(2)
            .predicate(RemoteCall::isTransient)
            .build();

    private final String service;
    private final RetryTemplate retryTemplate = new RetryTemplate(POLICY);

    public RemoteCall(String service) {
        this.service = service;
    }

    public <T> Optional<T> find(Supplier<T> call) {
        try {
            return Optional.ofNullable(retryTemplate.execute(call::get));
        } catch (RetryException failure) {
            var cause = failure.getCause();
            if (cause instanceof HttpClientErrorException.NotFound) {
                return Optional.empty();
            }
            if (isTransient(cause)) {
                LOGGER.warn("{} is unavailable after {} attempts: {}", service, failure.getRetryCount() + 1,
                        cause.getMessage());
            } else {
                LOGGER.error("{} refused the call, check the configuration of its client", service, cause);
            }
            throw new RemoteServiceUnavailableException(service, cause);
        }
    }

    private static boolean isTransient(Throwable failure) {
        return failure instanceof ResourceAccessException
                || failure instanceof HttpServerErrorException serverError
                && TRANSIENT_STATUSES.contains(HttpStatus.resolve(serverError.getStatusCode().value()));
    }
}
