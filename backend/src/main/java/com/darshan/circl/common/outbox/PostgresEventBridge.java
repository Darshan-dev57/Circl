package com.darshan.circl.common.outbox;

import com.darshan.circl.activity.live.SeatStream;
import com.darshan.circl.notification.EventNotifier;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

/**
 * The consumer side of the LISTEN/NOTIFY transport: one dedicated connection sits on the channel and
 * hands each notified outbox row to the same two handlers the Kafka listeners call, so notifications
 * and live seat counts behave the same on a host without a broker.
 *
 * <p>Notifications are delivered only to sessions that are listening at the time, which is exactly
 * what Kafka's consumer group would not do: an event published while no instance is running is still
 * in the outbox table, so nothing is lost from the database, but the push is missed. That is why the
 * relay keeps marking rows published only after a successful publish.
 */
@Component
@ConditionalOnProperty(name = "circl.events.transport", havingValue = "postgres")
public class PostgresEventBridge {

    private static final Logger log = LoggerFactory.getLogger(PostgresEventBridge.class);

    private final DataSource dataSource;
    private final OutboxRepository events;
    private final EventNotifier notifier;
    private final SeatStream seats;
    private volatile boolean running = true;

    public PostgresEventBridge(DataSource dataSource, OutboxRepository events, EventNotifier notifier, SeatStream seats) {
        this.dataSource = dataSource;
        this.events = events;
        this.notifier = notifier;
        this.seats = seats;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        Thread thread = new Thread(this::listen, "circl-notify-bridge");
        thread.setDaemon(true);
        thread.start();
    }

    private void listen() {
        while (running) {
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                statement.execute("LISTEN " + PostgresEventPublisher.CHANNEL);
                PGConnection pg = connection.unwrap(PGConnection.class);
                log.info("Listening on {} for outbox events", PostgresEventPublisher.CHANNEL);
                while (running) {
                    PGNotification[] notes = pg.getNotifications(5000);
                    if (notes == null) {
                        continue;
                    }
                    for (PGNotification note : notes) {
                        dispatch(note.getParameter());
                    }
                }
            } catch (Exception e) {
                log.warn("Notify listener dropped ({}), reconnecting in 5s", e.getMessage());
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void dispatch(String eventId) {
        try {
            OutboxEvent row = events.findById(UUID.fromString(eventId)).orElse(null);
            if (row == null) {
                return;
            }
            ActivityEvent event = ActivityEvent.from(row);
            notifier.handle(event);
            if (SeatStream.SEAT_EVENTS.contains(event.type())) {
                seats.publish(List.of(event.activityId()));
            }
        } catch (RuntimeException e) {
            log.warn("Could not handle notified event {}: {}", eventId, e.getMessage());
        }
    }
}
