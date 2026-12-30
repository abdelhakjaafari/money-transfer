package io.github.abdelhakjaafari.transfer.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID fromAccountId;
    private UUID toAccountId;
    private BigDecimal amount;
    private UUID initiatedBy;
    private String idempotencyKey;
    private Instant createdAt = Instant.now();

    protected Transfer() {
    }

    Transfer(UUID initiatedBy, String idempotencyKey, UUID fromAccountId, UUID toAccountId, BigDecimal amount) {
        this.initiatedBy = initiatedBy;
        this.idempotencyKey = idempotencyKey;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
    }

    boolean matches(UUID from, UUID to, BigDecimal otherAmount) {
        return fromAccountId.equals(from) && toAccountId.equals(to) && amount.compareTo(otherAmount) == 0;
    }

    UUID getId() {
        return id;
    }

    UUID getFromAccountId() {
        return fromAccountId;
    }

    UUID getToAccountId() {
        return toAccountId;
    }

    BigDecimal getAmount() {
        return amount;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
