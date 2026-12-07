package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("meetspace.messaging.consumers")
public record EventConsumerProperties(@DefaultValue("3") int maxRetries,
                                      @DefaultValue("1s") Duration retryDelay,
                                      @DefaultValue("10s") Duration maxRetryDelay,
                                      @DefaultValue("meetspace.events.dlx") String deadLetterExchange) {
}
