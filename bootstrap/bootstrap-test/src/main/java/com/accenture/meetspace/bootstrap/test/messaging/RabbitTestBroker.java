package com.accenture.meetspace.bootstrap.test.messaging;

import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

public final class RabbitTestBroker {

    public static final String HOST_PROPERTY = "meetspace.test.rabbitmq.host";

    private static CachingConnectionFactory connectionFactory;

    private RabbitTestBroker() {
    }

    public static synchronized CachingConnectionFactory connectionFactory() {
        if (connectionFactory == null) {
            connectionFactory = System.getProperty(HOST_PROPERTY) == null ? fromContainer() : fromProperties();
            connectionFactory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
            connectionFactory.setPublisherReturns(true);
        }
        return connectionFactory;
    }

    private static CachingConnectionFactory fromProperties() {
        var factory = new CachingConnectionFactory(System.getProperty(HOST_PROPERTY),
                Integer.getInteger("meetspace.test.rabbitmq.port", 5672));
        factory.setUsername(System.getProperty("meetspace.test.rabbitmq.username", "guest"));
        factory.setPassword(System.getProperty("meetspace.test.rabbitmq.password", "guest"));
        return factory;
    }

    private static CachingConnectionFactory fromContainer() {
        var container = new RabbitMQContainer(DockerImageName.parse("rabbitmq:4.1-management"));
        container.start();
        try {
            container.execInContainer("rabbitmq-plugins", "enable", "rabbitmq_consistent_hash_exchange");
        } catch (Exception e) {
            throw new IllegalStateException("Cannot enable the consistent hash exchange plugin", e);
        }
        var factory = new CachingConnectionFactory(container.getHost(), container.getAmqpPort());
        factory.setUsername(container.getAdminUsername());
        factory.setPassword(container.getAdminPassword());
        return factory;
    }
}
