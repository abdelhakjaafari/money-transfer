package io.github.abdelhakjaafari.transfer.payment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.abdelhakjaafari.transfer.account.Account;
import io.github.abdelhakjaafari.transfer.account.AccountRepository;
import io.github.abdelhakjaafari.transfer.account.LedgerEntry;
import io.github.abdelhakjaafari.transfer.account.LedgerRepository;
import io.github.abdelhakjaafari.transfer.common.ApiException;
import io.github.abdelhakjaafari.transfer.outbox.Outbox;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TransferService {

    record Result(Transfer transfer, boolean created) {
    }

    private final TransferRepository transfers;
    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final Outbox outbox;

    TransferService(TransferRepository transfers, AccountRepository accounts, LedgerRepository ledger, Outbox outbox) {
        this.transfers = transfers;
        this.accounts = accounts;
        this.ledger = ledger;
        this.outbox = outbox;
    }

    /**
     * Moves the money, writes the ledger and stores the Kafka message in one transaction: all of it happens or none of
     * it does.
     */
    @Transactional
    Result send(UUID userId, String key, UUID fromId, UUID toId, BigDecimal amount) {
        if (fromId.equals(toId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose two different accounts");
        }
        List<Account> locked = accounts.lockAll(List.of(fromId, toId));

        // Checked after locking: a second click waits for the first one, then finds its transfer here.
        Optional<Transfer> existing = transfers.findByInitiatedByAndIdempotencyKey(userId, key);
        if (existing.isPresent()) {
            if (!existing.get().matches(fromId, toId, amount)) {
                throw new ApiException(HttpStatus.CONFLICT, "This key was already used for a different transfer");
            }
            return new Result(existing.get(), false);
        }

        Account from = find(locked, fromId).filter(account -> account.getOwnerId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Your account was not found"));
        Account to = find(locked, toId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The receiving account was not found"));
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Both accounts must use the same currency");
        }

        from.withdraw(amount);
        to.deposit(amount);
        Transfer transfer = transfers.save(new Transfer(userId, key, fromId, toId, amount));
        ledger.save(new LedgerEntry(fromId, transfer.getId(), amount.negate()));
        ledger.save(new LedgerEntry(toId, transfer.getId(), amount));
        outbox.add(fromId.toString(), new TransferCompleted(transfer.getId(), from.getOwnerId(), to.getOwnerId(),
                amount, from.getCurrency()));
        return new Result(transfer, true);
    }

    private static Optional<Account> find(List<Account> accounts, UUID id) {
        return accounts.stream().filter(account -> account.getId().equals(id)).findFirst();
    }
}
