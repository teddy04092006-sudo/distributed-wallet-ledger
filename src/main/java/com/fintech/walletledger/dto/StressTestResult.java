package com.fintech.walletledger.dto;

import java.math.BigDecimal;
import java.util.List;

public record StressTestResult(
        Long fromWalletId,
        Long toWalletId,
        int totalThreads,
        int successCount,
        int failedCount,
        BigDecimal amountPerThread,
        BigDecimal initialSourceBalance,
        BigDecimal finalSourceBalance,
        BigDecimal initialTargetBalance,
        BigDecimal finalTargetBalance,
        BigDecimal totalTransferred,
        boolean balanceIntegrityVerified,
        long durationMs,
        List<String> threadLogs
) {
}
