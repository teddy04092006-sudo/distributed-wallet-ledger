package com.fintech.walletledger.controller;

import com.fintech.walletledger.dto.*;
import com.fintech.walletledger.entity.Transaction;
import com.fintech.walletledger.repository.TransactionRepository;
import com.fintech.walletledger.service.IdempotencyService;
import com.fintech.walletledger.service.TransferService;
import com.fintech.walletledger.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Wallets & Double-Entry Ledger", description = "Wallet management, idempotent deposits, deadlock-free P2P transfers, and ledger inspection")
public class WalletController {

    private final WalletService walletService;
    private final TransferService transferService;
    private final IdempotencyService idempotencyService;
    private final TransactionRepository transactionRepository;

    public WalletController(WalletService walletService,
                            TransferService transferService,
                            IdempotencyService idempotencyService,
                            TransactionRepository transactionRepository) {
        this.walletService = walletService;
        this.transferService = transferService;
        this.idempotencyService = idempotencyService;
        this.transactionRepository = transactionRepository;
    }

    @GetMapping("/wallets")
    @Operation(summary = "List all wallets")
    public ResponseEntity<ApiResponse<List<WalletResponse>>> getAllWallets() {
        return ResponseEntity.ok(ApiResponse.ok(walletService.getAllWallets()));
    }

    @GetMapping("/wallets/{id}")
    @Operation(summary = "Get wallet by ID")
    public ResponseEntity<ApiResponse<WalletResponse>> getWallet(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(walletService.getWalletById(id)));
    }

    @PostMapping("/wallets")
    @Operation(summary = "Create a new wallet")
    public ResponseEntity<ApiResponse<WalletResponse>> createWallet(@Valid @RequestBody CreateWalletRequest request) {
        WalletResponse created = walletService.createWallet(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Wallet created successfully", created));
    }

    @PostMapping("/wallets/deposit")
    @Operation(summary = "Deposit funds into a wallet (requires X-Idempotency-Key header)")
    public ResponseEntity<ApiResponse<TransactionResponse>> deposit(
            @Parameter(description = "Unique idempotency key to prevent duplicate execution", required = true)
            @RequestHeader("X-Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        TransactionResponse result = idempotencyService.executeIdempotently(
                idempotencyKey,
                () -> walletService.deposit(request, idempotencyKey.trim())
        );
        String msg = result.idempotentReplay()
                ? "Idempotent replay: returning cached deposit result"
                : "Deposit completed successfully";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/wallets/transfer")
    @Operation(summary = "Execute P2P transfer between wallets (requires X-Idempotency-Key header)")
    public ResponseEntity<ApiResponse<TransactionResponse>> transfer(
            @Parameter(description = "Unique idempotency key to prevent duplicate execution", required = true)
            @RequestHeader("X-Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        TransactionResponse result = idempotencyService.executeIdempotently(
                idempotencyKey,
                () -> transferService.transfer(request, idempotencyKey.trim())
        );
        String msg = result.idempotentReplay()
                ? "Idempotent replay: duplicate transfer blocked, returning original transaction"
                : "Transfer completed successfully";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @GetMapping("/ledger")
    @Operation(summary = "Get double-entry ledger entries (optionally filtered by walletId)")
    public ResponseEntity<ApiResponse<List<LedgerEntryResponse>>> getLedgerEntries(
            @RequestParam(required = false) Long walletId) {
        return ResponseEntity.ok(ApiResponse.ok(walletService.getLedgerEntries(walletId)));
    }

    @GetMapping("/transactions")
    @Operation(summary = "List all transactions")
    public ResponseEntity<ApiResponse<List<TransactionResponse>>> getTransactions() {
        List<TransactionResponse> list = transactionRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(tx -> TransactionResponse.from(tx, false))
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }
}
