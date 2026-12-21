package com.darshan.circl.common.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** The default publisher: one event on the topic, keyed by activity id so its events stay in order. */
@Component
@ConditionalOnProperty(name = "circl.events.transport", havingValue = "kafka", matchIfMissing = true)
public class KafkaEventPublisher implements EventPublisher {

    private final KafkaTemplate<String, ActivityEvent> kafka;
    private final String topic;

    public KafkaEventPublisher(KafkaTemplate<String, ActivityEvent> kafka,
                               @Value("${circl.events.topic}") String topic) {
        this.kafka = kafka;
        this.topic = topic;
    }

    @Override
    public void publish(String key, ActivityEvent event) {
        try {
            kafka.send(topic, key, event).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while publishing", e);
        } catch (ExecutionException | TimeoutException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException("kafka send failed: " + cause.getMessage(), e);
        }
    }
}
