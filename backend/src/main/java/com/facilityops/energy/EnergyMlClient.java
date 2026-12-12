package com.facilityops.energy;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class EnergyMlClient {
    private static final Logger log = LoggerFactory.getLogger(EnergyMlClient.class);

    public record EnergyAnalyzeReq(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            String timestamp,
            @JsonProperty("consumption_kwh") double consumptionKwh,
            @JsonProperty("expected_baseline_kwh") Double expectedBaselineKwh,
            @JsonProperty("lag_1h_kwh") Double lag1hKwh,
            @JsonProperty("rolling_3h_mean_kwh") Double rolling3hMeanKwh,
            @JsonProperty("reactive_power_kvar") double reactivePowerKvar,
            @JsonProperty("avg_voltage_v") double avgVoltageV,
            @JsonProperty("power_factor") double powerFactor,
            @JsonProperty("hvac_kwh") Double hvacKwh,
            @JsonProperty("water_m3") double waterM3,
            @JsonProperty("expected_water_m3") Double expectedWaterM3,
            @JsonProperty("hour_of_day") int hourOfDay,
            @JsonProperty("occupancy_count") int occupancyCount,
            @JsonProperty("data_source") String dataSource
    ) {}

    public record EnergyRecItem(
            String id,
            String category,
            String priority,
            String title,
            String description,
            @JsonProperty("estimated_kwh_saved") double estimatedKwhSaved,
            @JsonProperty("estimated_water_m3_saved") double estimatedWaterM3Saved,
            @JsonProperty("estimated_savings_usd") double estimatedSavingsUsd
    ) {}

    public record EnergyAnalyzeResp(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("anomaly_detected") boolean anomalyDetected,
            @JsonProperty("anomaly_score") double anomalyScore,
            @JsonProperty("wastage_detected") boolean wastageDetected,
            @JsonProperty("wastage_reasons") List<String> wastageReasons,
            @JsonProperty("electricity_status") String electricityStatus,
            @JsonProperty("water_status") String waterStatus,
            @JsonProperty("water_m3") double waterM3,
            @JsonProperty("hvac_share_pct") Double hvacSharePct,
            @JsonProperty("hvac_analysis") String hvacAnalysis,
            @JsonProperty("alert_recommended") boolean alertRecommended,
            @JsonProperty("alert_severity") String alertSeverity,
            @JsonProperty("model_version") String modelVersion,
            List<EnergyRecItem> recommendations
    ) {}

    public record EnergyPredictReq(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("hour_of_day") int hourOfDay,
            @JsonProperty("day_of_week") int dayOfWeek,
            int month,
            @JsonProperty("is_weekend") boolean isWeekend,
            @JsonProperty("lag_1h_kwh") double lag1hKwh,
            @JsonProperty("lag_24h_kwh") double lag24hKwh,
            @JsonProperty("rolling_3h_mean_kwh") double rolling3hMeanKwh,
            @JsonProperty("expected_baseline_kwh") Double expectedBaselineKwh,
            @JsonProperty("recent_water_m3") double recentWaterM3
    ) {}

    public record EnergyPredictResp(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("predicted_kwh") double predictedKwh,
            @JsonProperty("baseline_persistence_kwh") double baselinePersistenceKwh,
            @JsonProperty("predicted_water_m3") double predictedWaterM3,
            @JsonProperty("confidence_r2_reference") double confidenceR2Reference,
            @JsonProperty("model_algorithm") String modelAlgorithm,
            @JsonProperty("model_version") String modelVersion
    ) {}

    private final RestClient restClient;
    private final String apiKey;

    public EnergyMlClient(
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

    public Optional<EnergyAnalyzeResp> analyze(EnergyAnalyzeReq req) {
        return post("/energy/analyze", req, EnergyAnalyzeResp.class);
    }

    public EnergyAnalyzeResp analyzeStrict(EnergyAnalyzeReq req) {
        RestClient.RequestBodySpec spec = restClient.post().uri("/energy/analyze").contentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
        EnergyAnalyzeResp resp = spec.body(req).retrieve().body(EnergyAnalyzeResp.class);
        if (resp == null) throw new IllegalStateException("Empty response from /energy/analyze");
        return resp;
    }

    public Optional<EnergyPredictResp> predict(EnergyPredictReq req) {
        return post("/energy/predict", req, EnergyPredictResp.class);
    }

    public Optional<Map<String, Object>> getMetrics() {
        return getMap("/energy/metrics");
    }

    public Optional<Map<String, Object>> getAnomalies() {
        return getMap("/energy/anomalies");
    }

    private <T, R> Optional<R> post(String path, T body, Class<R> type) {
        try {
            RestClient.RequestBodySpec spec = restClient.post().uri(path).contentType(MediaType.APPLICATION_JSON);
            if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
            return Optional.ofNullable(spec.body(body).retrieve().body(type));
        } catch (Exception ex) {
            log.warn("FastAPI Energy call failed on {}: {}", path, ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<Map<String, Object>> getMap(String path) {
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient.get().uri(path);
            if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
            return Optional.ofNullable(spec.retrieve().body(new ParameterizedTypeReference<>() {}));
        } catch (Exception ex) {
            log.warn("FastAPI Energy GET failed on {}: {}", path, ex.getMessage());
            return Optional.empty();
        }
    }
}
