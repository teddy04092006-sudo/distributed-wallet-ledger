package com.fintech.walletledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record DepositRequest(
        @NotNull(message = "walletId is required")
        Long walletId,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "1.00", message = "amount must be >= 1.00")
        BigDecimal amount,

        String description
) {
}
