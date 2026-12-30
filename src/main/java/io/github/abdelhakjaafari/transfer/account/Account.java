package io.github.abdelhakjaafari.transfer.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.abdelhakjaafari.transfer.common.ApiException;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import org.springframework.http.HttpStatus;

@Entity
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID ownerId;
    private String currency;
    private BigDecimal balance = new BigDecimal("0.00");
    private Instant createdAt = Instant.now();

    protected Account() {
    }

    Account(UUID ownerId, String currency) {
        this.ownerId = ownerId;
        this.currency = currency;
    }

    public void withdraw(BigDecimal amount) {
        if (balance.compareTo(amount) < 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Not enough money on this account");
        }
        balance = balance.subtract(amount);
    }

    public void deposit(BigDecimal amount) {
        balance = balance.add(amount);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }
}
