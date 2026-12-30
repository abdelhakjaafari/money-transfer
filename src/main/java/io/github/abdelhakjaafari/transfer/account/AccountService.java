package io.github.abdelhakjaafari.transfer.account;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import io.github.abdelhakjaafari.transfer.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountService {

    private final AccountRepository accounts;
    private final LedgerRepository ledger;

    AccountService(AccountRepository accounts, LedgerRepository ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    Account open(UUID ownerId, String currency) {
        return accounts.save(new Account(ownerId, currency));
    }

    List<Account> findAll(UUID ownerId) {
        return accounts.findByOwnerIdOrderByCreatedAt(ownerId);
    }

    List<LedgerEntry> history(UUID ownerId, UUID accountId) {
        accounts.findById(accountId)
                .filter(account -> account.getOwnerId().equals(ownerId))
                .orElseThrow(AccountService::notFound);
        return ledger.findTop50ByAccountIdOrderByIdDesc(accountId);
    }

    @Transactional
    Account deposit(UUID accountId, BigDecimal amount) {
        Account account = accounts.lockAll(List.of(accountId)).stream().findFirst()
                .orElseThrow(AccountService::notFound);
        account.deposit(amount);
        ledger.save(new LedgerEntry(accountId, null, amount));
        return account;
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Account not found");
    }
}
