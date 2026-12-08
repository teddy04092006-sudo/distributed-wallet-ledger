package com.fintech.walletledger.service;

import com.fintech.walletledger.dto.TransactionResponse;
import com.fintech.walletledger.dto.TransferRequest;
import com.fintech.walletledger.entity.*;
import com.fintech.walletledger.exception.BusinessValidationException;
import com.fintech.walletledger.exception.InsufficientBalanceException;
import com.fintech.walletledger.exception.ResourceNotFoundException;
import com.fintech.walletledger.repository.LedgerEntryRepository;
import com.fintech.walletledger.repository.TransactionRepository;
import com.fintech.walletledger.repository.WalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public TransferService(WalletRepository walletRepository,
                           TransactionRepository transactionRepository,
                           LedgerEntryRepository ledgerEntryRepository) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    /**
     * Executes an atomic P2P wallet transfer under REPEATABLE_READ isolation.
     * Acquires pessimistic row locks in deterministic ascending walletId order to prevent deadlocks,
     * updates balances, records Transaction, and inserts a balanced DEBIT/CREDIT pair into LedgerEntries.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse transfer(TransferRequest request, String idempotencyKey) {
        if (request.fromWalletId().equals(request.toWalletId())) {
            throw new BusinessValidationException("SAME_WALLET_TRANSFER",
                    "Source wallet and destination wallet must be different.");
        }

        // DB-level idempotency safety check inside transaction
        Transaction existing = transactionRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            return TransactionResponse.from(existing, true);
        }

        BigDecimal amount = request.amount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessValidationException("INVALID_AMOUNT", "Transfer amount must be positive.");
        }

        // Deterministic ascending lock ordering prevents AB-BA cyclic deadlocks
        Long firstLockId = Math.min(request.fromWalletId(), request.toWalletId());
        Long secondLockId = Math.max(request.fromWalletId(), request.toWalletId());

        Wallet firstLocked = walletRepository.findByIdForUpdate(firstLockId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found with id=" + firstLockId));
        Wallet secondLocked = walletRepository.findByIdForUpdate(secondLockId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found with id=" + secondLockId));

        Wallet sourceWallet = request.fromWalletId().equals(firstLocked.getId()) ? firstLocked : secondLocked;
        Wallet targetWallet = request.toWalletId().equals(firstLocked.getId()) ? firstLocked : secondLocked;

        if (sourceWallet.getStatus() != WalletStatus.ACTIVE) {
            throw new BusinessValidationException("SOURCE_WALLET_FROZEN",
                    "Source wallet " + sourceWallet.getAccountNumber() + " is not ACTIVE.");
        }
        if (targetWallet.getStatus() != WalletStatus.ACTIVE) {
            throw new BusinessValidationException("TARGET_WALLET_FROZEN",
                    "Target wallet " + targetWallet.getAccountNumber() + " is not ACTIVE.");
        }
        if (!sourceWallet.getCurrency().equals(targetWallet.getCurrency())) {
            throw new BusinessValidationException("CURRENCY_MISMATCH",
                    "Cross-currency transfers are not supported.");
        }
        if (sourceWallet.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    String.format("Insufficient balance in wallet %s (available=%s, required=%s)",
                            sourceWallet.getAccountNumber(), sourceWallet.getBalance(), amount));
        }

        BigDecimal newSourceBalance = sourceWallet.getBalance().subtract(amount);
        BigDecimal newTargetBalance = targetWallet.getBalance().add(amount);

        sourceWallet.setBalance(newSourceBalance);
        targetWallet.setBalance(newTargetBalance);

        walletRepository.save(sourceWallet);
        walletRepository.save(targetWallet);

        String refCode = WalletService.generateReferenceCode("TRF");
        String description = (request.description() != null && !request.description().isBlank())
                ? request.description()
                : String.format("P2P Transfer %s -> %s", sourceWallet.getAccountNumber(), targetWallet.getAccountNumber());

        Transaction tx = transactionRepository.save(new Transaction(
                refCode,
                idempotencyKey,
                TransactionType.TRANSFER,
                amount,
                TransactionStatus.SUCCESS,
                sourceWallet.getId(),
                targetWallet.getId(),
                description
        ));

        // Double-entry bookkeeping: balanced DEBIT (source) + CREDIT (target)
        LedgerEntry debitEntry = new LedgerEntry(
                tx.getId(),
                sourceWallet.getId(),
                EntryType.DEBIT,
                amount,
                newSourceBalance
        );
        LedgerEntry creditEntry = new LedgerEntry(
                tx.getId(),
                targetWallet.getId(),
                EntryType.CREDIT,
                amount,
                newTargetBalance
        );
        ledgerEntryRepository.saveAll(List.of(debitEntry, creditEntry));

        log.info("Transfer SUCCESS ref={} fromWallet={} toWallet={} amount={}",
                refCode, sourceWallet.getId(), targetWallet.getId(), amount);

        return TransactionResponse.from(tx, false);
    }
}
