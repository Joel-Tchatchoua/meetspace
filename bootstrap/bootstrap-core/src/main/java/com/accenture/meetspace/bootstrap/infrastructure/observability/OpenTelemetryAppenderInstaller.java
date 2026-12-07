package com.accenture.meetspace.bootstrap.infrastructure.observability;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;

class OpenTelemetryAppenderInstaller implements SmartInitializingSingleton {

    private final ObjectProvider<OpenTelemetry> openTelemetry;

    OpenTelemetryAppenderInstaller(ObjectProvider<OpenTelemetry> openTelemetry) {
        this.openTelemetry = openTelemetry;
    }

    @Override
    public void afterSingletonsInstantiated() {
        openTelemetry.ifAvailable(OpenTelemetryAppender::install);
    }
}
