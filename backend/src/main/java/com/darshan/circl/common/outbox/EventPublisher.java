package com.darshan.circl.common.outbox;

/**
 * Where the outbox relay hands an event once it has been taken off the outbox table: Kafka in the
 * normal deployment, Postgres LISTEN/NOTIFY on a host that has no broker.
 */
public interface EventPublisher {

    void publish(String key, ActivityEvent event);
}
