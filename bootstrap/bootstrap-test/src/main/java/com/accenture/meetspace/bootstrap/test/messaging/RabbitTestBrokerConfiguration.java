package com.accenture.meetspace.bootstrap.test.messaging;

import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class RabbitTestBrokerConfiguration {

    @Bean(destroyMethod = "")
    @Primary
    ConnectionFactory rabbitTestBrokerConnectionFactory() {
        return RabbitTestBroker.connectionFactory();
    }
}
