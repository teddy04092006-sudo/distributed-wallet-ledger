package com.fintech.walletledger.service;

import com.fintech.walletledger.dto.StressTestRequest;
import com.fintech.walletledger.dto.StressTestResult;
import com.fintech.walletledger.dto.TransactionResponse;
import com.fintech.walletledger.dto.TransferRequest;
import com.fintech.walletledger.entity.Wallet;
import com.fintech.walletledger.exception.BusinessValidationException;
import com.fintech.walletledger.exception.ResourceNotFoundException;
import com.fintech.walletledger.repository.WalletRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class StressTestService {

    private final WalletRepository walletRepository;
    private final IdempotencyService idempotencyService;
    private final TransferService transferService;

    public StressTestService(WalletRepository walletRepository,
                             IdempotencyService idempotencyService,
                             TransferService transferService) {
        this.walletRepository = walletRepository;
        this.idempotencyService = idempotencyService;
        this.transferService = transferService;
    }

    public StressTestResult runConcurrentTransferTest(StressTestRequest request) {
        Long fromWalletId = request != null && request.fromWalletId() != null ? request.fromWalletId() : 1L;
        Long toWalletId = request != null && request.toWalletId() != null ? request.toWalletId() : 2L;
        int threads = request != null && request.threads() != null ? request.threads() : 10;
        BigDecimal amountPerThread = (request != null && request.amountPerThread() != null
                ? request.amountPerThread()
                : new BigDecimal("1500000.00")).setScale(4, RoundingMode.HALF_UP);

        if (fromWalletId.equals(toWalletId)) {
            throw new BusinessValidationException("SAME_WALLET_STRESS_TEST",
                    "fromWalletId and toWalletId must be different for concurrent stress test.");
        }

        Wallet initialSource = walletRepository.findById(fromWalletId)
                .orElseThrow(() -> new ResourceNotFoundException("Source wallet not found with id=" + fromWalletId));
        Wallet initialTarget = walletRepository.findById(toWalletId)
                .orElseThrow(() -> new ResourceNotFoundException("Target wallet not found with id=" + toWalletId));

        BigDecimal initialSourceBalance = initialSource.getBalance();
        BigDecimal initialTargetBalance = initialTarget.getBalance();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failedCount = new AtomicInteger(0);
        List<String> threadLogs = Collections.synchronizedList(new ArrayList<>());

        long startTime = System.currentTimeMillis();

        for (int i = 1; i <= threads; i++) {
            final int workerIdx = i;
            pool.submit(() -> {
                readyLatch.countDown();
                try {
                    startGate.await();
                    String idempotencyKey = "STRESS-" + workerIdx + "-" + UUID.randomUUID();
                    TransferRequest txReq = new TransferRequest(
                            fromWalletId,
                            toWalletId,
                            amountPerThread,
                            "Concurrent stress test worker #" + workerIdx
                    );
                    TransactionResponse res = idempotencyService.executeIdempotently(
                            idempotencyKey,
                            () -> transferService.transfer(txReq, idempotencyKey)
                    );
                    successCount.incrementAndGet();
                    threadLogs.add(String.format("Thread-%02d: SUCCESS (ref=%s, amount=%s)",
                            workerIdx, res.referenceCode(), amountPerThread.stripTrailingZeros().toPlainString()));
                } catch (Exception ex) {
                    failedCount.incrementAndGet();
                    threadLogs.add(String.format("Thread-%02d: REJECTED (%s)", workerIdx, ex.getMessage()));
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        try {
            readyLatch.await(10, TimeUnit.SECONDS);
            startGate.countDown(); // Unleash all N threads simultaneously
            doneLatch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Stress test interrupted", ex);
        } finally {
            pool.shutdown();
        }

        long durationMs = System.currentTimeMillis() - startTime;

        Wallet finalSource = walletRepository.findById(fromWalletId).orElseThrow();
        Wallet finalTarget = walletRepository.findById(toWalletId).orElseThrow();

        BigDecimal totalTransferred = amountPerThread.multiply(BigDecimal.valueOf(successCount.get()));
        boolean noNegativeBalance = finalSource.getBalance().compareTo(BigDecimal.ZERO) >= 0;
        boolean sourceMatches = initialSourceBalance.subtract(totalTransferred).compareTo(finalSource.getBalance()) == 0;
        boolean targetMatches = initialTargetBalance.add(totalTransferred).compareTo(finalTarget.getBalance()) == 0;
        boolean integrityVerified = noNegativeBalance && sourceMatches && targetMatches;

        Collections.sort(threadLogs);

        return new StressTestResult(
                fromWalletId,
                toWalletId,
                threads,
                successCount.get(),
                failedCount.get(),
                amountPerThread,
                initialSourceBalance,
                finalSource.getBalance(),
                initialTargetBalance,
                finalTarget.getBalance(),
                totalTransferred,
                integrityVerified,
                durationMs,
                threadLogs
        );
    }
}
