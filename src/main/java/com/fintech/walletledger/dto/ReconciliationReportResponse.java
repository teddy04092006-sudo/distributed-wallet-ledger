package com.fintech.walletledger.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ReconciliationReportResponse(
        Long id,
        LocalDate reconcileDate,
        int totalMatched,
        int totalMismatched,
        int totalItems,
        LocalDateTime createdAt,
        List<ReconciliationItem> items
) {
}
