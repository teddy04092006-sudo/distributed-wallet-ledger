package com.fintech.walletledger.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.walletledger.dto.ReconciliationReportResponse;
import com.fintech.walletledger.dto.TransactionResponse;
import com.fintech.walletledger.dto.TransferRequest;
import com.fintech.walletledger.entity.*;
import com.fintech.walletledger.exception.InsufficientBalanceException;
import com.fintech.walletledger.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferAndReconciliationTest {

    @Mock
    private WalletRepository walletRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private LedgerEntryRepository ledgerEntryRepository;
    @Mock
    private BankStatementRepository bankStatementRepository;
    @Mock
    private ReconciliationReportRepository reconciliationReportRepository;

    @Test
    void transferLocksWalletsInAscendingOrderAndCreatesDoubleEntry() {
        TransferService transferService = new TransferService(
                walletRepository, transactionRepository, ledgerEntryRepository);

        Wallet wallet1 = new Wallet("U1", "Alice", "1001", new BigDecimal("1000.0000"), "VND", WalletStatus.ACTIVE);
        wallet1.setId(1L);
        Wallet wallet5 = new Wallet("U5", "Bob", "1005", new BigDecimal("500.0000"), "VND", WalletStatus.ACTIVE);
        wallet5.setId(5L);

        // Request sends from 5 -> 1 (descending), service must lock 1 then 5 (ascending)
        when(transactionRepository.findByIdempotencyKey("KEY-1")).thenReturn(Optional.empty());
        when(walletRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(wallet1));
        when(walletRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(wallet5));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction tx = inv.getArgument(0);
            tx.setId(99L);
            return tx;
        });

        TransactionResponse res = transferService.transfer(
                new TransferRequest(5L, 1L, new BigDecimal("200.00"), "Test P2P"),
                "KEY-1"
        );

        InOrder inOrder = inOrder(walletRepository);
        inOrder.verify(walletRepository).findByIdForUpdate(1L);
        inOrder.verify(walletRepository).findByIdForUpdate(5L);

        assertThat(wallet5.getBalance()).isEqualByComparingTo("300.0000");
        assertThat(wallet1.getBalance()).isEqualByComparingTo("1200.0000");
        assertThat(res.status()).isEqualTo(TransactionStatus.SUCCESS);
        verify(ledgerEntryRepository, times(1)).saveAll(argThat(entries -> {
            List<LedgerEntry> list = (List<LedgerEntry>) entries;
            return list.size() == 2
                    && list.stream().anyMatch(e -> e.getEntryType() == EntryType.DEBIT && e.getWalletId().equals(5L))
                    && list.stream().anyMatch(e -> e.getEntryType() == EntryType.CREDIT && e.getWalletId().equals(1L));
        }));
    }

    @Test
    void transferRejectsInsufficientBalanceWithoutMutatingState() {
        TransferService transferService = new TransferService(
                walletRepository, transactionRepository, ledgerEntryRepository);

        Wallet wallet1 = new Wallet("U1", "Alice", "1001", new BigDecimal("100.0000"), "VND", WalletStatus.ACTIVE);
        wallet1.setId(1L);
        Wallet wallet2 = new Wallet("U2", "Bob", "1002", new BigDecimal("500.0000"), "VND", WalletStatus.ACTIVE);
        wallet2.setId(2L);

        when(transactionRepository.findByIdempotencyKey("KEY-2")).thenReturn(Optional.empty());
        when(walletRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(wallet1));
        when(walletRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(wallet2));

        assertThatThrownBy(() -> transferService.transfer(
                new TransferRequest(1L, 2L, new BigDecimal("500.00"), "Overdraft"),
                "KEY-2"
        )).isInstanceOf(InsufficientBalanceException.class);

        verify(transactionRepository, never()).save(any());
        verify(ledgerEntryRepository, never()).saveAll(anyList());
    }

    @Test
    void reconciliationClassifiesMatchedMismatchAndMissingRecords() {
        ReconciliationService service = new ReconciliationService(
                transactionRepository, bankStatementRepository,
                reconciliationReportRepository, walletRepository, new ObjectMapper().findAndRegisterModules());

        Wallet w1 = new Wallet("U1", "Alice", "1001", BigDecimal.TEN, "VND", WalletStatus.ACTIVE);
        w1.setId(1L);

        Transaction txMatched = new Transaction("REF-1", "K1", TransactionType.DEPOSIT,
                new BigDecimal("1000.0000"), TransactionStatus.SUCCESS, null, 1L, "Matched");
        txMatched.setCreatedAt(LocalDateTime.now());

        Transaction txMismatch = new Transaction("REF-2", "K2", TransactionType.DEPOSIT,
                new BigDecimal("2000.0000"), TransactionStatus.SUCCESS, null, 1L, "Mismatch");
        txMismatch.setCreatedAt(LocalDateTime.now());

        Transaction txMissingBank = new Transaction("REF-3", "K3", TransactionType.DEPOSIT,
                new BigDecimal("3000.0000"), TransactionStatus.SUCCESS, null, 1L, "Missing Bank");
        txMissingBank.setCreatedAt(LocalDateTime.now());

        BankStatement stmt1 = new BankStatement("REF-1", "1001", new BigDecimal("1000.0000"), LocalDateTime.now(), BankStatementStatus.SETTLED);
        BankStatement stmt2 = new BankStatement("REF-2", "1001", new BigDecimal("1900.0000"), LocalDateTime.now(), BankStatementStatus.SETTLED);
        BankStatement stmtOrphan = new BankStatement("BANK-4", "1001", new BigDecimal("500.0000"), LocalDateTime.now(), BankStatementStatus.SETTLED);

        when(transactionRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(txMatched, txMismatch, txMissingBank));
        when(bankStatementRepository.findAllByOrderByTransactionTimeDescIdDesc()).thenReturn(List.of(stmt1, stmt2, stmtOrphan));
        when(walletRepository.findAll()).thenReturn(List.of(w1));
        when(reconciliationReportRepository.save(any(ReconciliationReport.class))).thenAnswer(inv -> {
            ReconciliationReport r = inv.getArgument(0);
            r.setId(1L);
            r.setReconcileDate(LocalDate.now());
            r.setCreatedAt(LocalDateTime.now());
            return r;
        });

        ReconciliationReportResponse report = service.runReconciliation();

        assertThat(report.totalMatched()).isEqualTo(1);
        assertThat(report.totalMismatched()).isEqualTo(3);
        assertThat(report.items()).extracting("matchStatus")
                .containsExactlyInAnyOrder("MATCHED", "AMOUNT_MISMATCH", "MISSING_RECORD", "MISSING_RECORD");
    }
}
