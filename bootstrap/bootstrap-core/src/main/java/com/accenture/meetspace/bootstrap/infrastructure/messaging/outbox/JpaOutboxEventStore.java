package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public class JpaOutboxEventStore {

    private static final String PENDING_HEADS = """
            select o.* from outbox_events o
            where o.published_at is null
              and o.deleted_at is null
              and o.attempts < :maxAttempts
              and not exists (
                  select 1 from outbox_events previous
                  where previous.entity_id = o.entity_id
                    and previous.published_at is null
                    and previous.deleted_at is null
                    and (previous.occurred_on < o.occurred_on
                         or (previous.occurred_on = o.occurred_on and previous.sequence < o.sequence)))
            order by o.occurred_on, o.sequence
            limit :limit
            for update of o skip locked
            """;

    private static final String PUBLISHED_BEFORE = """
            delete from outbox_events
            where published_at < :threshold
            limit :limit
            """;

    private final EntityManager entityManager;

    public JpaOutboxEventStore(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    void append(OutboxEventModel event) {
        entityManager.persist(event);
    }

    @SuppressWarnings("unchecked")
    List<OutboxEventModel> lockPendingHeads(int maxAttempts, int limit) {
        return entityManager.createNativeQuery(PENDING_HEADS, OutboxEventModel.class)
                .setParameter("maxAttempts", maxAttempts)
                .setParameter("limit", limit)
                .getResultList();
    }

    int deletePublishedBefore(Instant threshold, int limit) {
        return entityManager.createNativeQuery(PUBLISHED_BEFORE)
                .setParameter("threshold", threshold)
                .setParameter("limit", limit)
                .executeUpdate();
    }
}
