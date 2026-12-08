package com.fintech.walletledger.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.walletledger.dto.TransactionResponse;
import com.fintech.walletledger.entity.Transaction;
import com.fintech.walletledger.exception.BusinessValidationException;
import com.fintech.walletledger.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);
    private static final String CACHE_KEY_PREFIX = "idempotency:tx:";
    private static final String LOCK_KEY_PREFIX = "idempotency:lock:";
    private static final Duration LOCK_TTL = Duration.ofSeconds(30);

    private final StringRedisTemplate redisTemplate;
    private final TransactionRepository transactionRepository;
    private final ObjectMapper objectMapper;
    private final Duration cacheTtl;

    public IdempotencyService(StringRedisTemplate redisTemplate,
                              TransactionRepository transactionRepository,
                              ObjectMapper objectMapper,
                              @Value("${app.idempotency.ttl-hours:24}") long ttlHours) {
        this.redisTemplate = redisTemplate;
        this.transactionRepository = transactionRepository;
        this.objectMapper = objectMapper;
        this.cacheTtl = Duration.ofHours(ttlHours);
    }

    public TransactionResponse executeIdempotently(String idempotencyKey, Supplier<TransactionResponse> action) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessValidationException(
                    "MISSING_IDEMPOTENCY_KEY",
                    "Header 'X-Idempotency-Key' is required and cannot be blank.",
                    HttpStatus.BAD_REQUEST
            );
        }

        String trimmedKey = idempotencyKey.trim();

        // 1. Fast path: check Redis cache
        Optional<TransactionResponse> cached = getFromRedis(trimmedKey);
        if (cached.isPresent()) {
            log.info("Idempotency HIT (Redis) for key={}", trimmedKey);
            return cached.get().asReplay();
        }

        // 2. Acquire short-lived distributed Redis lock to prevent concurrent duplicate execution
        String lockKey = LOCK_KEY_PREFIX + trimmedKey;
        String lockToken = UUID.randomUUID().toString();
        boolean lockAcquired = tryAcquireLock(lockKey, lockToken);

        if (!lockAcquired) {
            throw new BusinessValidationException(
                    "IDEMPOTENCY_CONFLICT",
                    "A transaction with X-Idempotency-Key '" + trimmedKey + "' is currently being processed.",
                    HttpStatus.CONFLICT
            );
        }

        try {
            // Double-check Redis after acquiring lock
            Optional<TransactionResponse> cachedAfterLock = getFromRedis(trimmedKey);
            if (cachedAfterLock.isPresent()) {
                log.info("Idempotency HIT (Redis after lock) for key={}", trimmedKey);
                return cachedAfterLock.get().asReplay();
            }

            // 3. Fallback check in PostgreSQL (e.g., if Redis was restarted/evicted)
            Optional<Transaction> existingTx = transactionRepository.findByIdempotencyKey(trimmedKey);
            if (existingTx.isPresent()) {
                log.info("Idempotency HIT (PostgreSQL fallback) for key={}", trimmedKey);
                TransactionResponse response = TransactionResponse.from(existingTx.get(), true);
                saveToRedis(trimmedKey, response);
                return response;
            }

            // 4. Execute transactional business operation
            TransactionResponse result = action.get();

            // 5. Persist response in Redis for 24h
            saveToRedis(trimmedKey, result);
            return result;
        } finally {
            releaseLock(lockKey, lockToken);
        }
    }

    private Optional<TransactionResponse> getFromRedis(String idempotencyKey) {
        try {
            String json = redisTemplate.opsForValue().get(CACHE_KEY_PREFIX + idempotencyKey);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, TransactionResponse.class));
        } catch (Exception ex) {
            log.warn("Redis read failed for idempotencyKey={}: {}", idempotencyKey, ex.getMessage());
            return Optional.empty();
        }
    }

    private void saveToRedis(String idempotencyKey, TransactionResponse response) {
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(CACHE_KEY_PREFIX + idempotencyKey, json, cacheTtl);
        } catch (JsonProcessingException ex) {
            log.error("Failed to serialize TransactionResponse for Redis cache", ex);
        } catch (Exception ex) {
            log.warn("Redis write failed for idempotencyKey={}: {}", idempotencyKey, ex.getMessage());
        }
    }

    private boolean tryAcquireLock(String lockKey, String lockToken) {
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, LOCK_TTL);
            return Boolean.TRUE.equals(acquired);
        } catch (Exception ex) {
            log.warn("Redis lock acquisition unavailable ({}); falling back to DB uniqueness.", ex.getMessage());
            return true;
        }
    }

    private void releaseLock(String lockKey, String lockToken) {
        try {
            String current = redisTemplate.opsForValue().get(lockKey);
            if (lockToken.equals(current)) {
                redisTemplate.delete(lockKey);
            }
        } catch (Exception ex) {
            log.debug("Redis lock release ignored: {}", ex.getMessage());
        }
    }
}
