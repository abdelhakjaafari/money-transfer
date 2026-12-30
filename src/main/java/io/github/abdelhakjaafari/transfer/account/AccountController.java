package io.github.abdelhakjaafari.transfer.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AccountController {

    record OpenRequest(@NotNull @Pattern(regexp = "MAD|EUR|USD", message = "must be MAD, EUR or USD") String currency) {
    }

    record DepositRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount) {
    }

    record AccountResponse(UUID id, String currency, BigDecimal balance) {

        static AccountResponse of(Account account) {
            return new AccountResponse(account.getId(), account.getCurrency(), account.getBalance());
        }
    }

    record EntryResponse(UUID transferId, BigDecimal amount, Instant createdAt) {
    }

    private final AccountService accounts;

    AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping("/api/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse open(@AuthenticationPrincipal Jwt user, @Valid @RequestBody OpenRequest request) {
        return AccountResponse.of(accounts.open(UUID.fromString(user.getSubject()), request.currency()));
    }

    @GetMapping("/api/accounts")
    List<AccountResponse> findAll(@AuthenticationPrincipal Jwt user) {
        return accounts.findAll(UUID.fromString(user.getSubject())).stream().map(AccountResponse::of).toList();
    }

    @GetMapping("/api/accounts/{id}/entries")
    List<EntryResponse> history(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return accounts.history(UUID.fromString(user.getSubject()), id).stream()
                .map(entry -> new EntryResponse(entry.getTransferId(), entry.getAmount(), entry.getCreatedAt()))
                .toList();
    }

    @PostMapping("/api/admin/accounts/{id}/deposits")
    AccountResponse deposit(@PathVariable UUID id, @Valid @RequestBody DepositRequest request) {
        return AccountResponse.of(accounts.deposit(id, request.amount()));
    }
}
