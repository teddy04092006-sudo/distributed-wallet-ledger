package com.fintech.walletledger.repository;

import com.fintech.walletledger.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findAllByOrderByCreatedAtDescIdDesc();

    List<LedgerEntry> findByWalletIdOrderByCreatedAtDescIdDesc(Long walletId);

    List<LedgerEntry> findByTransactionIdOrderByIdAsc(Long transactionId);
}
