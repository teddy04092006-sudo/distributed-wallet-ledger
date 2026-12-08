package com.fintech.walletledger.dto;

import com.fintech.walletledger.entity.EntryType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LedgerEntryResponse(
        Long id,
        Long transactionId,
        String referenceCode,
        Long walletId,
        String accountNumber,
        String ownerName,
        EntryType entryType,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String description,
        LocalDateTime createdAt
) {
}
