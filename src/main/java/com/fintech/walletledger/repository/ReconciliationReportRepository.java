package com.fintech.walletledger.repository;

import com.fintech.walletledger.entity.ReconciliationReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReconciliationReportRepository extends JpaRepository<ReconciliationReport, Long> {

    List<ReconciliationReport> findAllByOrderByCreatedAtDescIdDesc();

    Optional<ReconciliationReport> findTopByOrderByCreatedAtDescIdDesc();
}
