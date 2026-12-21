package com.darshan.circl.common.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes with Postgres LISTEN/NOTIFY for hosts that have no broker (a free container host, for
 * example). The notification carries only the outbox row id: NOTIFY payloads are capped at 8000
 * bytes, and the row is already durable, so the bridge reads the event back instead of shipping it
 * through the channel. The outbox is still the source of truth, so the guarantees do not change.
 */
@Component
@ConditionalOnProperty(name = "circl.events.transport", havingValue = "postgres")
public class PostgresEventPublisher implements EventPublisher {

    static final String CHANNEL = "circl_events";

    private final JdbcTemplate jdbc;

    public PostgresEventPublisher(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void publish(String key, ActivityEvent event) {
        jdbc.query("SELECT pg_notify(?, ?)", ps -> {
            ps.setString(1, CHANNEL);
            ps.setString(2, event.eventId().toString());
        }, rs -> { });
    }
}
