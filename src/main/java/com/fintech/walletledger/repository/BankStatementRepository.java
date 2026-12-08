package com.fintech.walletledger.repository;

import com.fintech.walletledger.entity.BankStatement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BankStatementRepository extends JpaRepository<BankStatement, Long> {

    Optional<BankStatement> findByBankRefCode(String bankRefCode);

    List<BankStatement> findAllByOrderByTransactionTimeDescIdDesc();
}
