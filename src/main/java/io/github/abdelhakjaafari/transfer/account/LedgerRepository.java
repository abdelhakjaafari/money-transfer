package io.github.abdelhakjaafari.transfer.account;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findTop50ByAccountIdOrderByIdDesc(UUID accountId);
}
