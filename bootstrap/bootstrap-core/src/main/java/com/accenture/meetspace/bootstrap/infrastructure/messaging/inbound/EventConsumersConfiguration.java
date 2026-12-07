package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EventConsumerProperties.class)
public class EventConsumersConfiguration {

    @Bean
    Declarables eventConsumersTopology(ObjectProvider<EventSubscription> subscriptions,
                                       OutboxProperties outboxProperties, EventConsumerProperties properties) {
        var all = distinct(subscriptions);
        if (all.isEmpty()) {
            return new Declarables();
        }
        DirectExchange deadLetters = ExchangeBuilder.directExchange(properties.deadLetterExchange())
                .durable(true)
                .build();
        var declarables = new ArrayList<Declarable>();
        declarables.add(deadLetters);
        for (var subscription : all) {
            var queue = QueueBuilder.durable(subscription.queue())
                    .singleActiveConsumer()
                    .deadLetterExchange(properties.deadLetterExchange())
                    .deadLetterRoutingKey(subscription.queue())
                    .build();
            var deadLetterQueue = QueueBuilder.durable(subscription.deadLetterQueue()).build();
            declarables.add(queue);
            declarables.add(deadLetterQueue);
            subscription.handlers().forEach(handler -> declarables.add(new Binding(subscription.queue(),
                    Binding.DestinationType.QUEUE, outboxProperties.exchange(), handler.eventType(), null)));
            declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(subscription.queue()));
        }
        return new Declarables(declarables);
    }

    @Bean
    EventConsumers eventConsumers(ObjectProvider<EventSubscription> subscriptions, ConnectionFactory connectionFactory,
                                  Inbox inbox, JsonMapper jsonMapper, EventConsumerProperties properties,
                                  ApplicationContext applicationContext) {
        return new EventConsumers(distinct(subscriptions).stream()
                .map(subscription -> container(subscription, connectionFactory, inbox, jsonMapper, properties,
                        applicationContext))
                .toList());
    }

    private static SimpleMessageListenerContainer container(EventSubscription subscription,
                                                            ConnectionFactory connectionFactory, Inbox inbox,
                                                            JsonMapper jsonMapper,
                                                            EventConsumerProperties properties,
                                                            ApplicationContext applicationContext) {
        var container = new SimpleMessageListenerContainer(connectionFactory);
        container.setApplicationContext(applicationContext);
        container.setObservationEnabled(true);
        container.setQueueNames(subscription.queue());
        container.setMessageListener(new InboundEventListener(subscription, inbox, jsonMapper));
        container.setPrefetchCount(1);
        container.setDefaultRequeueRejected(false);
        container.setAutoStartup(false);
        container.setAdviceChain(RetryInterceptorBuilder.stateless()
                .configureRetryPolicy(policy -> policy
                        .maxRetries(properties.maxRetries())
                        .delay(properties.retryDelay())
                        .multiplier(2)
                        .maxDelay(properties.maxRetryDelay())
                        .excludes(UnreadableEventException.class))
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());
        container.afterPropertiesSet();
        return container;
    }

    private static List<EventSubscription> distinct(ObjectProvider<EventSubscription> subscriptions) {
        var all = subscriptions.orderedStream().toList();
        all.stream()
                .collect(Collectors.groupingBy(EventSubscription::queue, Collectors.counting()))
                .forEach((queue, count) -> {
                    if (count > 1) {
                        throw new IllegalStateException("Several subscriptions consume the queue " + queue);
                    }
                });
        return all;
    }
}
