package com.accenture.meetspace.reservation.units.stubs;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;

import java.util.ArrayList;
import java.util.List;

public final class InMemoryDomainEventPublisher implements DomainEventPublisher {

    private final List<DomainEvent> published = new ArrayList<>();

    @Override
    public void publish(List<DomainEvent> events) {
        published.addAll(events);
    }

    public void clear() {
        published.clear();
    }

    public List<DomainEvent> published() {
        return List.copyOf(published);
    }
}
