package com.fintech.walletledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.walletledger.dto.ReconciliationItem;
import com.fintech.walletledger.dto.ReconciliationReportResponse;
import com.fintech.walletledger.entity.*;
import com.fintech.walletledger.repository.BankStatementRepository;
import com.fintech.walletledger.repository.ReconciliationReportRepository;
import com.fintech.walletledger.repository.TransactionRepository;
import com.fintech.walletledger.repository.WalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReconciliationService {

    public static final String STATUS_MATCHED = "MATCHED";
    public static final String STATUS_AMOUNT_MISMATCH = "AMOUNT_MISMATCH";
    public static final String STATUS_MISSING_RECORD = "MISSING_RECORD";

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final TransactionRepository transactionRepository;
    private final BankStatementRepository bankStatementRepository;
    private final ReconciliationReportRepository reconciliationReportRepository;
    private final WalletRepository walletRepository;
    private final ObjectMapper objectMapper;

    public ReconciliationService(TransactionRepository transactionRepository,
                                 BankStatementRepository bankStatementRepository,
                                 ReconciliationReportRepository reconciliationReportRepository,
                                 WalletRepository walletRepository,
                                 ObjectMapper objectMapper) {
        this.transactionRepository = transactionRepository;
        this.bankStatementRepository = bankStatementRepository;
        this.reconciliationReportRepository = reconciliationReportRepository;
        this.walletRepository = walletRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ReconciliationReportResponse runReconciliation() {
        List<Transaction> allTransactions = transactionRepository.findAllByOrderByCreatedAtDescIdDesc();
        List<BankStatement> bankStatements = bankStatementRepository.findAllByOrderByTransactionTimeDescIdDesc();
        Map<Long, Wallet> walletMap = walletRepository.findAll().stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));

        Map<String, BankStatement> statementByRef = bankStatements.stream()
                .collect(Collectors.toMap(BankStatement::getBankRefCode, Function.identity(), (a, b) -> a));

        // External rail transactions (DEPOSIT & WITHDRAW) or any tx explicitly referenced in bank statements
        List<Transaction> reconcilableTxs = allTransactions.stream()
                .filter(tx -> tx.getStatus() == TransactionStatus.SUCCESS)
                .filter(tx -> tx.getType() == TransactionType.DEPOSIT
                        || tx.getType() == TransactionType.WITHDRAW
                        || statementByRef.containsKey(tx.getReferenceCode()))
                .toList();

        Set<String> seenTxRefs = new HashSet<>();
        List<ReconciliationItem> items = new ArrayList<>();
        int matched = 0;
        int mismatched = 0;

        for (Transaction tx : reconcilableTxs) {
            seenTxRefs.add(tx.getReferenceCode());
            String accountNumber = resolveAccountNumber(tx, walletMap);
            BankStatement stmt = statementByRef.get(tx.getReferenceCode());

            if (stmt == null) {
                mismatched++;
                items.add(new ReconciliationItem(
                        tx.getReferenceCode(),
                        accountNumber,
                        tx.getAmount(),
                        null,
                        STATUS_MISSING_RECORD,
                        "Transaction exists in internal ledger but is missing from bank statement.",
                        tx.getCreatedAt()
                ));
            } else if (tx.getAmount().compareTo(stmt.getAmount()) != 0) {
                mismatched++;
                items.add(new ReconciliationItem(
                        tx.getReferenceCode(),
                        stmt.getAccountNumber(),
                        tx.getAmount(),
                        stmt.getAmount(),
                        STATUS_AMOUNT_MISMATCH,
                        String.format("Amount discrepancy: Ledger=%s VND vs Bank=%s VND",
                                tx.getAmount().stripTrailingZeros().toPlainString(),
                                stmt.getAmount().stripTrailingZeros().toPlainString()),
                        tx.getCreatedAt()
                ));
            } else if (stmt.getStatus() != BankStatementStatus.SETTLED) {
                mismatched++;
                items.add(new ReconciliationItem(
                        tx.getReferenceCode(),
                        stmt.getAccountNumber(),
                        tx.getAmount(),
                        stmt.getAmount(),
                        STATUS_AMOUNT_MISMATCH,
                        "Bank statement status is " + stmt.getStatus() + " instead of SETTLED.",
                        stmt.getTransactionTime()
                ));
            } else {
                matched++;
                items.add(new ReconciliationItem(
                        tx.getReferenceCode(),
                        stmt.getAccountNumber(),
                        tx.getAmount(),
                        stmt.getAmount(),
                        STATUS_MATCHED,
                        "Exact match between internal ledger and bank statement.",
                        tx.getCreatedAt()
                ));
            }
        }

        // Detect orphan bank statements missing from internal ledger
        for (BankStatement stmt : bankStatements) {
            if (!seenTxRefs.contains(stmt.getBankRefCode())) {
                mismatched++;
                items.add(new ReconciliationItem(
                        stmt.getBankRefCode(),
                        stmt.getAccountNumber(),
                        null,
                        stmt.getAmount(),
                        STATUS_MISSING_RECORD,
                        "Orphan bank statement: record settled at bank but missing in internal wallet ledger.",
                        stmt.getTransactionTime()
                ));
            }
        }

        // Sort discrepancies first so critical alerts appear at the top
        items.sort(Comparator.comparing((ReconciliationItem i) -> STATUS_MATCHED.equals(i.matchStatus()) ? 1 : 0)
                .thenComparing(ReconciliationItem::referenceCode));

        String detailsJson = serializeItems(items);
        ReconciliationReport savedReport = reconciliationReportRepository.save(
                new ReconciliationReport(LocalDate.now(), matched, mismatched, detailsJson)
        );

        log.info("Reconciliation completed reportId={} matched={} mismatched={}",
                savedReport.getId(), matched, mismatched);

        return toResponse(savedReport, items);
    }

    @Transactional(readOnly = true)
    public List<ReconciliationReportResponse> getAllReports() {
        return reconciliationReportRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(report -> toResponse(report, deserializeItems(report.getDetailsJson())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<ReconciliationReportResponse> getLatestReport() {
        return reconciliationReportRepository.findTopByOrderByCreatedAtDescIdDesc()
                .map(report -> toResponse(report, deserializeItems(report.getDetailsJson())));
    }

    @Transactional(readOnly = true)
    public List<BankStatement> getAllBankStatements() {
        return bankStatementRepository.findAllByOrderByTransactionTimeDescIdDesc();
    }

    private String resolveAccountNumber(Transaction tx, Map<Long, Wallet> walletMap) {
        Long walletId = tx.getTargetWalletId() != null ? tx.getTargetWalletId() : tx.getSourceWalletId();
        if (walletId == null) {
            return "N/A";
        }
        Wallet w = walletMap.get(walletId);
        return w != null ? w.getAccountNumber() : "WALLET-" + walletId;
    }

    private String serializeItems(List<ReconciliationItem> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize reconciliation details", ex);
        }
    }

    private List<ReconciliationItem> deserializeItems(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            log.warn("Failed to deserialize reconciliation report details: {}", ex.getMessage());
            return List.of();
        }
    }

    private ReconciliationReportResponse toResponse(ReconciliationReport report, List<ReconciliationItem> items) {
        return new ReconciliationReportResponse(
                report.getId(),
                report.getReconcileDate(),
                report.getTotalMatched(),
                report.getTotalMismatched(),
                items.size(),
                report.getCreatedAt(),
                items
        );
    }
}
