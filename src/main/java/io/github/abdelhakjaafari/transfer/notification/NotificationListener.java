package io.github.abdelhakjaafari.transfer.notification;

import java.util.UUID;

import io.github.abdelhakjaafari.transfer.outbox.Topics;
import io.github.abdelhakjaafari.transfer.payment.TransferCompleted;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
class NotificationListener {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    NotificationListener(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @KafkaListener(topics = Topics.TRANSFERS)
    @Transactional
    public void on(String message) {
        TransferCompleted event = json.readValue(message, TransferCompleted.class);
        String money = event.amount().toPlainString() + " " + event.currency();
        if (event.fromUserId().equals(event.toUserId())) {
            save(event.fromUserId(), event.transferId(), "You moved " + money + " between your accounts");
            return;
        }
        save(event.fromUserId(), event.transferId(), "You sent " + money);
        save(event.toUserId(), event.transferId(), "You received " + money);
    }

    /** The same message can arrive twice, so a second copy is ignored. */
    private void save(UUID userId, UUID transferId, String text) {
        jdbc.sql("""
                insert into notification (user_id, transfer_id, message, created_at) values (?, ?, ?, now())
                on conflict (user_id, transfer_id) do nothing
                """).params(userId, transferId, text).update();
    }
}
