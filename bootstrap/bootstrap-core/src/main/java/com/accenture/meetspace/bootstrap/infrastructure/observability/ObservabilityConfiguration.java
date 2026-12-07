package com.accenture.meetspace.bootstrap.infrastructure.observability;

import io.micrometer.observation.ObservationPredicate;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.server.observation.ServerRequestObservationContext;

@Configuration(proxyBeanMethods = false)
public class ObservabilityConfiguration {

    private static final int AFTER_THE_HTTP_SERVER_OBSERVATION = Ordered.HIGHEST_PRECEDENCE + 2;

    @Bean
    FilterRegistrationBean<TraceIdFilter> traceIdFilter(TraceContextPropagation propagation) {
        var registration = new FilterRegistrationBean<>(new TraceIdFilter(propagation));
        registration.setOrder(AFTER_THE_HTTP_SERVER_OBSERVATION);
        return registration;
    }

    @Bean
    ObservationPredicate noObservationOfTheProbes() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext request
                && request.getCarrier().getRequestURI().startsWith("/actuator/"));
    }

    @Bean
    OpenTelemetryAppenderInstaller openTelemetryAppenderInstaller(ObjectProvider<OpenTelemetry> openTelemetry) {
        return new OpenTelemetryAppenderInstaller(openTelemetry);
    }
}
