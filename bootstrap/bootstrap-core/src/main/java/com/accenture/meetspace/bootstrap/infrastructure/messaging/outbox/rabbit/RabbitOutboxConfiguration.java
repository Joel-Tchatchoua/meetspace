package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.rabbit;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "meetspace.outbox.sender", havingValue = "rabbit", matchIfMissing = true)
public class RabbitOutboxConfiguration {

    @Bean
    TopicExchange meetspaceEventsExchange(OutboxProperties properties) {
        return ExchangeBuilder.topicExchange(properties.exchange()).durable(true).build();
    }

    @Bean
    RabbitOutboxMessageSender rabbitOutboxMessageSender(ConnectionFactory connectionFactory,
                                                        OutboxProperties properties) {
        return new RabbitOutboxMessageSender(connectionFactory, properties);
    }
}
