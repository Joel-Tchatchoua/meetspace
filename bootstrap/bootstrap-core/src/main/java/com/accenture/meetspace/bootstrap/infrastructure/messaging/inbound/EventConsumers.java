package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;

import java.util.List;

public final class EventConsumers implements SmartLifecycle, DisposableBean {

    private final List<SimpleMessageListenerContainer> containers;
    private volatile boolean running;

    EventConsumers(List<SimpleMessageListenerContainer> containers) {
        this.containers = List.copyOf(containers);
    }

    @Override
    public void start() {
        containers.forEach(SimpleMessageListenerContainer::start);
        running = true;
    }

    @Override
    public void stop() {
        containers.forEach(SimpleMessageListenerContainer::stop);
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    @Override
    public void destroy() {
        containers.forEach(SimpleMessageListenerContainer::destroy);
    }

    public int count() {
        return containers.size();
    }
}
