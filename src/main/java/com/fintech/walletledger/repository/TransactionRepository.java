package com.fintech.walletledger.repository;

import com.fintech.walletledger.entity.Transaction;
import com.fintech.walletledger.entity.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    Optional<Transaction> findByReferenceCode(String referenceCode);

    List<Transaction> findAllByOrderByCreatedAtDescIdDesc();

    List<Transaction> findByStatusOrderByCreatedAtDesc(TransactionStatus status);
}
