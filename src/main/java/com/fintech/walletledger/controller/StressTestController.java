package com.fintech.walletledger.controller;

import com.fintech.walletledger.dto.ApiResponse;
import com.fintech.walletledger.dto.StressTestRequest;
import com.fintech.walletledger.dto.StressTestResult;
import com.fintech.walletledger.service.StressTestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/test")
@Tag(name = "Concurrency & Integrity Stress Test", description = "Simulates concurrent multi-threaded transfers to prove deadlock-freedom and zero negative balances")
public class StressTestController {

    private final StressTestService stressTestService;

    public StressTestController(StressTestService stressTestService) {
        this.stressTestService = stressTestService;
    }

    @PostMapping("/concurrent-transfer")
    @Operation(summary = "Fire concurrent transfer threads simultaneously (default: 10 threads)")
    public ResponseEntity<ApiResponse<StressTestResult>> runConcurrentTransfer(
            @Valid @RequestBody(required = false) StressTestRequest request) {
        StressTestResult result = stressTestService.runConcurrentTransferTest(request);
        return ResponseEntity.ok(ApiResponse.ok("Concurrent transfer stress test completed", result));
    }
}
