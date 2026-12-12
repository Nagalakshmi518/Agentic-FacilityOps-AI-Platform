package com.facilityops.cost;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class CostMlClient {

    public record CostAnalyzeReq(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_code_id") int zoneCodeId,
            @JsonProperty("day_of_week") int dayOfWeek,
            @JsonProperty("is_weekend") boolean isWeekend,
            @JsonProperty("occupancy_rate_pct") double occupancyRatePct,
            @JsonProperty("tariff_tier") String tariffTier,
            @JsonProperty("tariff_rate_usd_kwh") double tariffRateUsdKwh,
            @JsonProperty("electricity_kwh") double electricityKwh,
            @JsonProperty("water_m3") double waterM3,
            @JsonProperty("actual_total_cost_usd") double actualTotalCostUsd,
            @JsonProperty("budget_threshold_usd") double budgetThresholdUsd
    ) {}

    public record CostAnalyzeResp(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("predicted_baseline_opex_usd") double predictedBaselineOpexUsd,
            @JsonProperty("actual_total_cost_usd") double actualTotalCostUsd,
            @JsonProperty("budget_threshold_usd") double budgetThresholdUsd,
            @JsonProperty("budget_violation_detected") boolean budgetViolationDetected,
            @JsonProperty("budget_variance_usd") double budgetVarianceUsd,
            @JsonProperty("estimated_savings_usd") double estimatedSavingsUsd,
            String priority,
            @JsonProperty("alert_recommended") boolean alertRecommended,
            List<String> findings,
            @JsonProperty("recommendation_title") String recommendationTitle,
            @JsonProperty("recommendation_text") String recommendationText,
            @JsonProperty("model_version") String modelVersion
    ) {}

    private final RestClient restClient;
    private final String apiKey;

    public CostMlClient(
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

    public CostAnalyzeResp analyzeStrict(CostAnalyzeReq req) {
        RestClient.RequestBodySpec spec = restClient.post().uri("/cost/analyze").contentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
        CostAnalyzeResp resp = spec.body(req).retrieve().body(CostAnalyzeResp.class);
        if (resp == null) throw new IllegalStateException("Empty response from /cost/analyze");
        return resp;
    }
}
