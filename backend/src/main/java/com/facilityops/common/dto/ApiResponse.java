package com.facilityops.common.dto;

import org.slf4j.MDC;
import java.time.Instant;

public record ApiResponse<T>(
        boolean success,
        Instant timestamp,
        String correlationId,
        T data
) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, Instant.now(), MDC.get("correlationId"), data);
    }
}

