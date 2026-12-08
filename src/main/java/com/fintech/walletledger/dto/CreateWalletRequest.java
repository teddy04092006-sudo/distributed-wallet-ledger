package com.fintech.walletledger.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

public record CreateWalletRequest(
        @NotBlank(message = "userId is required")
        String userId,

        @NotBlank(message = "ownerName is required")
        String ownerName,

        @NotBlank(message = "accountNumber is required")
        String accountNumber,

        @DecimalMin(value = "0.00", message = "initialBalance must be >= 0")
        BigDecimal initialBalance,

        String currency
) {
}
