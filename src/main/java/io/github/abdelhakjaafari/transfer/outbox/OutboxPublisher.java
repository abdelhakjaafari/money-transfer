package io.github.abdelhakjaafari.transfer.outbox;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends waiting messages in order. A message is marked only after Kafka confirms it, so a crash in between can send it
 * twice but can never lose it. Consumers must therefore accept duplicates.
 */
@Component
class OutboxPublisher {

    private record Event(long id, String eventKey, String payload) {
    }

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;

    OutboxPublisher(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
        this.jdbc = jdbc;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${app.outbox-delay}")
    @Transactional
    void publish() {
        // Only one instance of the application publishes at a time, which keeps the messages in order.
        if (!jdbc.sql("select pg_try_advisory_xact_lock(4207)").query(Boolean.class).single()) {
            return;
        }
        List<Event> events = jdbc.sql("""
                select id, event_key, payload from outbox_event
                where published_at is null order by id limit 50
                """).query(Event.class).list();
        for (Event event : events) {
            try {
                kafka.send(Topics.TRANSFERS, event.eventKey(), event.payload()).get(15, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Kafka is unavailable, message {} stays in the outbox: {}", event.id(), e.getMessage());
                return;
            }
            jdbc.sql("update outbox_event set published_at = now() where id = ?").param(event.id()).update();
        }
    }
}
