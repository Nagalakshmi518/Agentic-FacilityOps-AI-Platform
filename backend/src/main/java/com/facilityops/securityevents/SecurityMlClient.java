package com.facilityops.securityevents;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class SecurityMlClient {

    public record SecurityAnalyzeReq(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("zone_sensitivity") int zoneSensitivity,
            @JsonProperty("hour_of_day") int hourOfDay,
            @JsonProperty("day_of_week") int dayOfWeek,
            @JsonProperty("is_after_hours") boolean isAfterHours,
            @JsonProperty("failed_attempts_15m") int failedAttempts15m,
            @JsonProperty("door_held_seconds") double doorHeldSeconds,
            @JsonProperty("door_forced") boolean doorForced,
            @JsonProperty("events_last_hour") int eventsLastHour
    ) {}

    public record SecurityAnalyzeResp(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("anomaly_score") double anomalyScore,
            @JsonProperty("unusual_access_detected") boolean unusualAccessDetected,
            String severity,
            @JsonProperty("alert_recommended") boolean alertRecommended,
            @JsonProperty("risk_factors") List<String> riskFactors,
            @JsonProperty("recommendation_title") String recommendationTitle,
            @JsonProperty("recommendation_text") String recommendationText,
            @JsonProperty("model_version") String modelVersion
    ) {}

    private final RestClient restClient;
    private final String apiKey;

    public SecurityMlClient(
            @Value("${app.ml-service.base-url}") String baseUrl,
            @Value("${app.ml-service.api-key:}") String apiKey,
            @Value("${app.ml-service.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${app.ml-service.read-timeout-ms:8000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey;
    }

    public SecurityAnalyzeResp analyzeStrict(SecurityAnalyzeReq req) {
        RestClient.RequestBodySpec spec = restClient.post().uri("/security/analyze").contentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
        SecurityAnalyzeResp resp = spec.body(req).retrieve().body(SecurityAnalyzeResp.class);
        if (resp == null) throw new IllegalStateException("Empty response from /security/analyze");
        return resp;
    }
}
