package com.fintech.walletledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;

public record StressTestRequest(
        Long fromWalletId,
        Long toWalletId,

        @DecimalMin(value = "1.00", message = "amountPerThread must be >= 1.00")
        BigDecimal amountPerThread,

        @Min(value = 2, message = "threads must be at least 2")
        @Max(value = 50, message = "threads must be at most 50")
        Integer threads
) {
}
