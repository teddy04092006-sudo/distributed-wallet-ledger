package com.fintech.walletledger.controller;

import com.fintech.walletledger.dto.ApiResponse;
import com.fintech.walletledger.dto.ReconciliationReportResponse;
import com.fintech.walletledger.entity.BankStatement;
import com.fintech.walletledger.service.ReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reconcile")
@Tag(name = "Bank Reconciliation", description = "Automated cross-checking between Wallet Transactions and Bank Statements")
public class ReconciliationController {

    private final ReconciliationService reconciliationService;

    public ReconciliationController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @PostMapping("/run")
    @Operation(summary = "Trigger bank reconciliation engine immediately")
    public ResponseEntity<ApiResponse<ReconciliationReportResponse>> runReconciliation() {
        ReconciliationReportResponse report = reconciliationService.runReconciliation();
        return ResponseEntity.ok(ApiResponse.ok("Reconciliation completed", report));
    }

    @GetMapping("/reports")
    @Operation(summary = "Get all historical reconciliation reports")
    public ResponseEntity<ApiResponse<List<ReconciliationReportResponse>>> getReports() {
        return ResponseEntity.ok(ApiResponse.ok(reconciliationService.getAllReports()));
    }

    @GetMapping("/reports/latest")
    @Operation(summary = "Get the latest reconciliation report")
    public ResponseEntity<ApiResponse<ReconciliationReportResponse>> getLatestReport() {
        return ResponseEntity.ok(ApiResponse.ok(reconciliationService.getLatestReport().orElse(null)));
    }

    @GetMapping("/bank-statements")
    @Operation(summary = "List bank statement records")
    public ResponseEntity<ApiResponse<List<BankStatement>>> getBankStatements() {
        return ResponseEntity.ok(ApiResponse.ok(reconciliationService.getAllBankStatements()));
    }
}
