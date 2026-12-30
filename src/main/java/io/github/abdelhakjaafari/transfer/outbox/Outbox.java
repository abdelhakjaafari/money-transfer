package io.github.abdelhakjaafari.transfer.outbox;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Stores messages in the caller's transaction. {@link OutboxPublisher} sends them to Kafka afterwards. */
@Component
public class Outbox {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    Outbox(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void add(String key, Object message) {
        jdbc.sql("insert into outbox_event (event_key, payload, created_at) values (?, ?, now())")
                .params(key, json.writeValueAsString(message))
                .update();
    }
}
