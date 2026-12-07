package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import com.accenture.meetspace.bootstrap.infrastructure.persistence.BaseModel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEventModel extends BaseModel {

    private static final int LAST_ERROR_LENGTH = 1000;
    private static final TypeReference<Map<String, String>> TRACE_CONTEXT = new TypeReference<>() {
    };

    @Column(insertable = false, updatable = false)
    private Long sequence;

    @Column(nullable = false, length = 36, updatable = false)
    private String eventId;

    @Column(nullable = false, length = 64, updatable = false)
    private String entityType;

    @Column(nullable = false, length = 36, updatable = false)
    private String entityId;

    @Column(nullable = false, length = 128, updatable = false)
    private String eventType;

    @Column(nullable = false, updatable = false)
    private int schemaVersion;

    @Column(nullable = false, columnDefinition = "json", updatable = false)
    private String payload;

    @Column(columnDefinition = "json", updatable = false)
    private String traceContext;

    @Column(nullable = false, updatable = false)
    private Instant occurredOn;

    private Instant publishedAt;

    @Column(nullable = false)
    private int attempts;

    @Column(length = LAST_ERROR_LENGTH)
    private String lastError;

    OutboxEventModel(UUID eventId, String entityType, UUID entityId, String eventType, int schemaVersion,
                     String payload, Map<String, String> traceContext, Instant occurredOn) {
        setId(UUID.randomUUID().toString());
        this.eventId = eventId.toString();
        this.entityType = entityType;
        this.entityId = entityId.toString();
        this.eventType = eventType;
        this.schemaVersion = schemaVersion;
        this.payload = payload;
        this.traceContext = traceContext.isEmpty() ? null : JsonMapper.shared().writeValueAsString(traceContext);
        this.occurredOn = occurredOn;
    }

    OutboxMessage toMessage() {
        return new OutboxMessage(UUID.fromString(eventId), eventType, schemaVersion, entityType,
                UUID.fromString(entityId), sequence, occurredOn, payload, traceContext());
    }

    private Map<String, String> traceContext() {
        return traceContext == null ? Map.of() : JsonMapper.shared().readValue(traceContext, TRACE_CONTEXT);
    }

    void markPublished(Instant now) {
        publishedAt = now;
        lastError = null;
    }

    void recordRefusal(Exception refusal) {
        attempts++;
        var message = refusal.getClass().getName() + ": " + refusal.getMessage();
        lastError = message.length() > LAST_ERROR_LENGTH ? message.substring(0, LAST_ERROR_LENGTH) : message;
    }

    boolean isParked(int maxAttempts) {
        return attempts >= maxAttempts;
    }
}
