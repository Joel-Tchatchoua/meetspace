package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbox.Inbox;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.messaging.UserDeactivatedListener;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "meetspace.reservation.listeners.enabled", matchIfMissing = true)
public class ReservationMessagingConfiguration {

    private static final String DEAD_LETTER_QUEUE = UserDeactivatedListener.QUEUE + ".dlq";

    @Bean
    Declarables userDeactivatedTopology(OutboxProperties outboxProperties, ReservationProperties properties) {
        var deadLetterExchange = properties.listeners().deadLetterExchange();
        DirectExchange deadLetters = ExchangeBuilder.directExchange(deadLetterExchange).durable(true).build();
        var deadLetterQueue = QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
        var queue = QueueBuilder.durable(UserDeactivatedListener.QUEUE)
                .singleActiveConsumer()
                .deadLetterExchange(deadLetterExchange)
                .deadLetterRoutingKey(UserDeactivatedListener.QUEUE)
                .build();
        return new Declarables(deadLetters, deadLetterQueue, queue,
                new Binding(UserDeactivatedListener.QUEUE, Binding.DestinationType.QUEUE,
                        outboxProperties.exchange(), UserDeactivatedListener.EVENT_TYPE, null),
                BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(UserDeactivatedListener.QUEUE));
    }

    @Bean
    SimpleMessageListenerContainer userDeactivatedListenerContainer(ConnectionFactory connectionFactory, Inbox inbox,
                                                                    CommandBus commandBus, JsonMapper jsonMapper,
                                                                    ReservationProperties properties) {
        var settings = properties.listeners();
        var container = new SimpleMessageListenerContainer(connectionFactory);
        container.setQueueNames(UserDeactivatedListener.QUEUE);
        container.setMessageListener(new UserDeactivatedListener(inbox, commandBus, jsonMapper));
        container.setPrefetchCount(1);
        container.setDefaultRequeueRejected(false);
        container.setAdviceChain(RetryInterceptorBuilder.stateless()
                .configureRetryPolicy(policy -> policy
                        .maxRetries(settings.maxRetries())
                        .delay(settings.retryDelay())
                        .multiplier(2)
                        .maxDelay(settings.maxRetryDelay())
                        .excludes(AmqpRejectAndDontRequeueException.class))
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());
        return container;
    }
}
