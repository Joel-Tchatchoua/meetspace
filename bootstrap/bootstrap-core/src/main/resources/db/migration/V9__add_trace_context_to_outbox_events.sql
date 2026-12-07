alter table outbox_events
    add column trace_context json null after payload;
