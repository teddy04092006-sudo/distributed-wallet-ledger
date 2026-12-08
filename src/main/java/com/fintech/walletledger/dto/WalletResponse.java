package com.fintech.walletledger.dto;

import com.fintech.walletledger.entity.Wallet;
import com.fintech.walletledger.entity.WalletStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WalletResponse(
        Long id,
        String userId,
        String ownerName,
        String accountNumber,
        BigDecimal balance,
        String currency,
        WalletStatus status,
        Long version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static WalletResponse from(Wallet wallet) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getUserId(),
                wallet.getOwnerName(),
                wallet.getAccountNumber(),
                wallet.getBalance(),
                wallet.getCurrency(),
                wallet.getStatus(),
                wallet.getVersion(),
                wallet.getCreatedAt(),
                wallet.getUpdatedAt()
        );
    }
}
