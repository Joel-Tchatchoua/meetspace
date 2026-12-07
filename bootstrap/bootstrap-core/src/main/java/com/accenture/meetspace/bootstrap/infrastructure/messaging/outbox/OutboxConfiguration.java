package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@AutoConfigurationPackage
@EnableConfigurationProperties(OutboxProperties.class)
public class OutboxConfiguration {
}
