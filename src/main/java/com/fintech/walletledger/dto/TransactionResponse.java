package com.fintech.walletledger.dto;

import com.fintech.walletledger.entity.Transaction;
import com.fintech.walletledger.entity.TransactionStatus;
import com.fintech.walletledger.entity.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionResponse(
        Long id,
        String referenceCode,
        String idempotencyKey,
        TransactionType type,
        BigDecimal amount,
        TransactionStatus status,
        Long sourceWalletId,
        Long targetWalletId,
        String description,
        LocalDateTime createdAt,
        boolean idempotentReplay
) {
    public static TransactionResponse from(Transaction tx, boolean idempotentReplay) {
        return new TransactionResponse(
                tx.getId(),
                tx.getReferenceCode(),
                tx.getIdempotencyKey(),
                tx.getType(),
                tx.getAmount(),
                tx.getStatus(),
                tx.getSourceWalletId(),
                tx.getTargetWalletId(),
                tx.getDescription(),
                tx.getCreatedAt(),
                idempotentReplay
        );
    }

    public TransactionResponse asReplay() {
        return new TransactionResponse(
                id, referenceCode, idempotencyKey, type, amount, status,
                sourceWalletId, targetWalletId, description, createdAt, true
        );
    }
}
