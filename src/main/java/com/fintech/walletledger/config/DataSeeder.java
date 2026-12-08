package com.fintech.walletledger.config;

import com.fintech.walletledger.entity.*;
import com.fintech.walletledger.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final BankStatementRepository bankStatementRepository;

    public DataSeeder(WalletRepository walletRepository,
                      TransactionRepository transactionRepository,
                      LedgerEntryRepository ledgerEntryRepository,
                      BankStatementRepository bankStatementRepository) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.bankStatementRepository = bankStatementRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (walletRepository.count() > 0) {
            log.info("Database already seeded ({} wallets found). Skipping DataSeeder.", walletRepository.count());
            return;
        }

        log.info("Seeding initial 5 wallets, sample double-entry ledger records, and mock bank statements...");

        BigDecimal initialBalance = new BigDecimal("10000000.0000").setScale(4, RoundingMode.HALF_UP);

        List<Wallet> wallets = walletRepository.saveAll(List.of(
                new Wallet("USR-001", "Nguyen Van An", "1000000001", initialBalance, "VND", WalletStatus.ACTIVE),
                new Wallet("USR-002", "Tran Thi Binh", "1000000002", initialBalance, "VND", WalletStatus.ACTIVE),
                new Wallet("USR-003", "Le Minh Cuong", "1000000003", initialBalance, "VND", WalletStatus.ACTIVE),
                new Wallet("USR-004", "Pham Thu Dung", "1000000004", initialBalance, "VND", WalletStatus.ACTIVE),
                new Wallet("USR-005", "Hoang Gia Huy", "1000000005", initialBalance, "VND", WalletStatus.ACTIVE)
        ));

        LocalDateTime baseTime = LocalDateTime.now().minusHours(4);

        // Seed 5 initial DEPOSIT transactions + corresponding CREDIT ledger entries
        for (int i = 0; i < wallets.size(); i++) {
            Wallet wallet = wallets.get(i);
            String refCode = String.format("REF-DEP-00%d", i + 1);
            Transaction depTx = new Transaction(
                    refCode,
                    "SEED-" + refCode,
                    TransactionType.DEPOSIT,
                    initialBalance,
                    TransactionStatus.SUCCESS,
                    null,
                    wallet.getId(),
                    "Initial bank top-up for " + wallet.getOwnerName()
            );
            depTx.setCreatedAt(baseTime.plusMinutes(i * 10L));
            Transaction savedDep = transactionRepository.save(depTx);

            LedgerEntry creditEntry = new LedgerEntry(
                    savedDep.getId(),
                    wallet.getId(),
                    EntryType.CREDIT,
                    initialBalance,
                    initialBalance
            );
            creditEntry.setCreatedAt(savedDep.getCreatedAt());
            ledgerEntryRepository.save(creditEntry);
        }

        // Seed balanced P2P double-entry transfers so each wallet remains at 10,000,000.0000 VND
        Wallet w1 = wallets.get(0);
        Wallet w2 = wallets.get(1);
        BigDecimal sampleTransfer = new BigDecimal("500000.0000").setScale(4, RoundingMode.HALF_UP);

        Transaction trf1 = new Transaction(
                "REF-TRF-001",
                "SEED-REF-TRF-001",
                TransactionType.TRANSFER,
                sampleTransfer,
                TransactionStatus.SUCCESS,
                w1.getId(),
                w2.getId(),
                "Sample P2P transfer: An -> Binh"
        );
        trf1.setCreatedAt(baseTime.plusHours(1));
        trf1 = transactionRepository.save(trf1);

        BigDecimal w1AfterTrf1 = initialBalance.subtract(sampleTransfer);
        BigDecimal w2AfterTrf1 = initialBalance.add(sampleTransfer);

        LedgerEntry trf1Debit = new LedgerEntry(trf1.getId(), w1.getId(), EntryType.DEBIT, sampleTransfer, w1AfterTrf1);
        trf1Debit.setCreatedAt(trf1.getCreatedAt());
        LedgerEntry trf1Credit = new LedgerEntry(trf1.getId(), w2.getId(), EntryType.CREDIT, sampleTransfer, w2AfterTrf1);
        trf1Credit.setCreatedAt(trf1.getCreatedAt());
        ledgerEntryRepository.saveAll(List.of(trf1Debit, trf1Credit));

        Transaction trf2 = new Transaction(
                "REF-TRF-002",
                "SEED-REF-TRF-002",
                TransactionType.TRANSFER,
                sampleTransfer,
                TransactionStatus.SUCCESS,
                w2.getId(),
                w1.getId(),
                "Sample P2P settlement return: Binh -> An"
        );
        trf2.setCreatedAt(baseTime.plusHours(2));
        trf2 = transactionRepository.save(trf2);

        LedgerEntry trf2Debit = new LedgerEntry(trf2.getId(), w2.getId(), EntryType.DEBIT, sampleTransfer, initialBalance);
        trf2Debit.setCreatedAt(trf2.getCreatedAt());
        LedgerEntry trf2Credit = new LedgerEntry(trf2.getId(), w1.getId(), EntryType.CREDIT, sampleTransfer, initialBalance);
        trf2Credit.setCreatedAt(trf2.getCreatedAt());
        ledgerEntryRepository.saveAll(List.of(trf2Debit, trf2Credit));

        // Seed BankStatements with intentional reconciliation discrepancies:
        // 1-3: Exact MATCHED
        // 4: AMOUNT_MISMATCH (Ledger 10,000,000 vs Bank 9,850,000)
        // 5: REF-DEP-005 intentionally OMITTED from BankStatements -> MISSING_RECORD
        // 6: BANK-ORPHAN-006 present in BankStatements only -> MISSING_RECORD
        bankStatementRepository.saveAll(List.of(
                new BankStatement("REF-DEP-001", "1000000001", initialBalance, baseTime, BankStatementStatus.SETTLED),
                new BankStatement("REF-DEP-002", "1000000002", initialBalance, baseTime.plusMinutes(10), BankStatementStatus.SETTLED),
                new BankStatement("REF-DEP-003", "1000000003", initialBalance, baseTime.plusMinutes(20), BankStatementStatus.SETTLED),
                new BankStatement("REF-DEP-004", "1000000004", new BigDecimal("9850000.0000"), baseTime.plusMinutes(30), BankStatementStatus.SETTLED),
                new BankStatement("BANK-ORPHAN-006", "1000000001", new BigDecimal("2500000.0000"), baseTime.plusMinutes(45), BankStatementStatus.SETTLED)
        ));

        log.info("DataSeeder completed: 5 wallets (10,000,000 VND each), 7 transactions, 9 ledger entries, 5 bank statements (with intentional discrepancies).");
    }
}
