package com.facilityops.intelligence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

@Component
public class RetryExecutor {
    private static final Logger log = LoggerFactory.getLogger(RetryExecutor.class);

    public record RetryResult<T>(T value, int attemptsUsed) {}

    public <T> RetryResult<T> execute(
            String operationName,
            int maxAttempts,
            long backoffMs,
            IntConsumer onRetryAttempt,
            Supplier<T> action) {
        int attempts = Math.max(1, maxAttempts);
        RuntimeException lastEx = null;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                T result = action.get();
                return new RetryResult<>(result, attempt);
            } catch (RuntimeException ex) {
                lastEx = ex;
                log.warn("Attempt {}/{} failed for {}: {}", attempt, attempts, operationName, ex.getMessage());
                if (attempt < attempts) {
                    if (onRetryAttempt != null) onRetryAttempt.accept(attempt);
                    if (backoffMs > 0) {
                        try {
                            Thread.sleep(backoffMs * attempt);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            throw ex;
                        }
                    }
                }
            }
        }
        throw lastEx != null ? lastEx : new IllegalStateException("Retry failed for " + operationName);
    }
}
