package com.fintech.walletledger.service;

import com.fintech.walletledger.dto.*;
import com.fintech.walletledger.entity.*;
import com.fintech.walletledger.exception.BusinessValidationException;
import com.fintech.walletledger.exception.ResourceNotFoundException;
import com.fintech.walletledger.repository.LedgerEntryRepository;
import com.fintech.walletledger.repository.TransactionRepository;
import com.fintech.walletledger.repository.WalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public WalletService(WalletRepository walletRepository,
                         TransactionRepository transactionRepository,
                         LedgerEntryRepository ledgerEntryRepository) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional
    public WalletResponse createWallet(CreateWalletRequest request) {
        if (walletRepository.existsByAccountNumber(request.accountNumber().trim())) {
            throw new BusinessValidationException("DUPLICATE_ACCOUNT_NUMBER",
                    "Account number '" + request.accountNumber() + "' already exists.");
        }

        BigDecimal initialBalance = request.initialBalance() != null
                ? request.initialBalance().setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        String currency = (request.currency() != null && !request.currency().isBlank())
                ? request.currency().trim().toUpperCase()
                : "VND";

        Wallet wallet = new Wallet(
                request.userId().trim(),
                request.ownerName().trim(),
                request.accountNumber().trim(),
                initialBalance,
                currency,
                WalletStatus.ACTIVE
        );
        Wallet saved = walletRepository.save(wallet);

        if (initialBalance.compareTo(BigDecimal.ZERO) > 0) {
            String refCode = generateReferenceCode("DEP");
            Transaction tx = transactionRepository.save(new Transaction(
                    refCode,
                    "INIT-" + UUID.randomUUID(),
                    TransactionType.DEPOSIT,
                    initialBalance,
                    TransactionStatus.SUCCESS,
                    null,
                    saved.getId(),
                    "Initial wallet opening deposit"
            ));
            ledgerEntryRepository.save(new LedgerEntry(
                    tx.getId(),
                    saved.getId(),
                    EntryType.CREDIT,
                    initialBalance,
                    saved.getBalance()
            ));
        }

        return WalletResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<WalletResponse> getAllWallets() {
        return walletRepository.findAllByOrderByIdAsc().stream()
                .map(WalletResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletById(Long id) {
        Wallet wallet = walletRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found with id=" + id));
        return WalletResponse.from(wallet);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse deposit(DepositRequest request, String idempotencyKey) {
        Transaction existing = transactionRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            return TransactionResponse.from(existing, true);
        }

        Wallet wallet = walletRepository.findByIdForUpdate(request.walletId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found with id=" + request.walletId()));

        if (wallet.getStatus() != WalletStatus.ACTIVE) {
            throw new BusinessValidationException("WALLET_FROZEN",
                    "Wallet " + wallet.getAccountNumber() + " is not ACTIVE.");
        }

        BigDecimal amount = request.amount().setScale(4, RoundingMode.HALF_UP);
        BigDecimal updatedBalance = wallet.getBalance().add(amount);
        wallet.setBalance(updatedBalance);
        walletRepository.save(wallet);

        String refCode = generateReferenceCode("DEP");
        String desc = (request.description() != null && !request.description().isBlank())
                ? request.description()
                : "Deposit to wallet " + wallet.getAccountNumber();

        Transaction savedTx = transactionRepository.save(new Transaction(
                refCode,
                idempotencyKey,
                TransactionType.DEPOSIT,
                amount,
                TransactionStatus.SUCCESS,
                null,
                wallet.getId(),
                desc
        ));

        ledgerEntryRepository.save(new LedgerEntry(
                savedTx.getId(),
                wallet.getId(),
                EntryType.CREDIT,
                amount,
                updatedBalance
        ));

        return TransactionResponse.from(savedTx, false);
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getLedgerEntries(Long walletId) {
        List<LedgerEntry> entries = (walletId != null)
                ? ledgerEntryRepository.findByWalletIdOrderByCreatedAtDescIdDesc(walletId)
                : ledgerEntryRepository.findAllByOrderByCreatedAtDescIdDesc();

        Map<Long, Wallet> walletMap = walletRepository.findAll().stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));
        Map<Long, Transaction> txMap = transactionRepository.findAll().stream()
                .collect(Collectors.toMap(Transaction::getId, Function.identity()));

        return entries.stream().map(entry -> {
            Wallet w = walletMap.get(entry.getWalletId());
            Transaction tx = txMap.get(entry.getTransactionId());
            return new LedgerEntryResponse(
                    entry.getId(),
                    entry.getTransactionId(),
                    tx != null ? tx.getReferenceCode() : "N/A",
                    entry.getWalletId(),
                    w != null ? w.getAccountNumber() : "N/A",
                    w != null ? w.getOwnerName() : "N/A",
                    entry.getEntryType(),
                    entry.getAmount(),
                    entry.getBalanceAfter(),
                    tx != null ? tx.getDescription() : "",
                    entry.getCreatedAt()
            );
        }).toList();
    }

    public static String generateReferenceCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
