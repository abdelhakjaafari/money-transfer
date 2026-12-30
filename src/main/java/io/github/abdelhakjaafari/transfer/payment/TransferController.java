package io.github.abdelhakjaafari.transfer.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TransferController {

    record SendRequest(@NotNull UUID fromAccountId, @NotNull UUID toAccountId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount) {
    }

    record TransferResponse(UUID id, UUID fromAccountId, UUID toAccountId, BigDecimal amount, Instant createdAt) {
    }

    private final TransferService transfers;

    TransferController(TransferService transfers) {
        this.transfers = transfers;
    }

    /** Answers 201 for a new transfer and 200 when the same request was already done. */
    @PostMapping("/api/transfers")
    ResponseEntity<TransferResponse> send(@AuthenticationPrincipal Jwt user,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String key,
            @Valid @RequestBody SendRequest request) {
        TransferService.Result result = transfers.send(UUID.fromString(user.getSubject()), key,
                request.fromAccountId(), request.toAccountId(), request.amount());
        Transfer transfer = result.transfer();
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new TransferResponse(transfer.getId(), transfer.getFromAccountId(), transfer.getToAccountId(),
                        transfer.getAmount(), transfer.getCreatedAt()));
    }
}
