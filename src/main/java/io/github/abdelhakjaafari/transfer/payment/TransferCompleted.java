package io.github.abdelhakjaafari.transfer.payment;

import java.math.BigDecimal;
import java.util.UUID;

/** The message sent to Kafka once the money has moved. */
public record TransferCompleted(UUID transferId, UUID fromUserId, UUID toUserId, BigDecimal amount, String currency) {
}
