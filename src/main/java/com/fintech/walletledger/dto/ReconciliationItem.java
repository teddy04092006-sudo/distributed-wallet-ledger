package com.fintech.walletledger.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReconciliationItem(
        String referenceCode,
        String accountNumber,
        BigDecimal ledgerAmount,
        BigDecimal bankAmount,
        String matchStatus,
        String reason,
        LocalDateTime transactionTime
) {
}
