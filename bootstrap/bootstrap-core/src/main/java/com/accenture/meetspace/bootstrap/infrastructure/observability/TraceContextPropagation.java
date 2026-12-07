package com.accenture.meetspace.bootstrap.infrastructure.observability;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

@Component
public class TraceContextPropagation {

    private final Tracer tracer;
    private final Propagator propagator;

    @Autowired
    public TraceContextPropagation(ObjectProvider<Tracer> tracer, ObjectProvider<Propagator> propagator) {
        this(tracer.getIfAvailable(() -> Tracer.NOOP), propagator.getIfAvailable(() -> Propagator.NOOP));
    }

    private TraceContextPropagation(Tracer tracer, Propagator propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    public static TraceContextPropagation disabled() {
        return new TraceContextPropagation(Tracer.NOOP, Propagator.NOOP);
    }

    public Map<String, String> current() {
        var context = tracer.currentTraceContext().context();
        var carrier = new HashMap<String, String>();
        if (context != null) {
            propagator.inject(context, carrier, Map::put);
        }
        return Map.copyOf(carrier);
    }

    public Optional<String> currentTraceId() {
        return Optional.ofNullable(tracer.currentSpan()).map(span -> span.context().traceId());
    }

    public <T> T continueTrace(Map<String, String> carrier, String spanName, Supplier<T> work) {
        var span = carrier.isEmpty()
                ? tracer.nextSpan().name(spanName).start()
                : propagator.extract(carrier, Map::get).name(spanName).start();
        try (var scope = tracer.withSpan(span)) {
            return work.get();
        } catch (RuntimeException failure) {
            span.error(failure);
            throw failure;
        } finally {
            span.end();
        }
    }
}
