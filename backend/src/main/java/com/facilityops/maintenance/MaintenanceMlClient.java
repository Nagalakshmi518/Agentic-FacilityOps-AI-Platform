package com.facilityops.maintenance;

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
public class MaintenanceMlClient {
    private static final Logger log = LoggerFactory.getLogger(MaintenanceMlClient.class);

    public record MaintAnalyzeReq(
            @JsonProperty("equipment_id") String equipmentId,
            @JsonProperty("asset_tag") String assetTag,
            @JsonProperty("equipment_type") String equipmentType,
            @JsonProperty("product_quality_tier") int productQualityTier,
            @JsonProperty("air_temp_c") double airTempC,
            @JsonProperty("process_temp_c") double processTempC,
            @JsonProperty("rotational_speed_rpm") int rotationalSpeedRpm,
            @JsonProperty("torque_nm") double torqueNm,
            @JsonProperty("tool_wear_min") int toolWearMin,
            @JsonProperty("runtime_hours") double runtimeHours
    ) {}

    public record MaintRecItem(
            String id,
            @JsonProperty("equipment_id") String equipmentId,
            @JsonProperty("asset_tag") String assetTag,
            String priority,
            @JsonProperty("schedule_window") String scheduleWindow,
            String title,
            String description,
            @JsonProperty("work_order_recommended") boolean workOrderRecommended
    ) {}

    public record MaintAnalyzeResp(
            @JsonProperty("equipment_id") String equipmentId,
            @JsonProperty("asset_tag") String assetTag,
            @JsonProperty("equipment_condition") String equipmentCondition,
            @JsonProperty("risk_level") String riskLevel,
            @JsonProperty("rule_health_score") double ruleHealthScore,
            @JsonProperty("health_score_breakdown") Map<String, Double> healthScoreBreakdown,
            @JsonProperty("health_score_methodology") String healthScoreMethodology,
            @JsonProperty("ml_failure_probability") double mlFailureProbability,
            @JsonProperty("ml_failure_flag") boolean mlFailureFlag,
            @JsonProperty("decision_threshold") double decisionThreshold,
            @JsonProperty("abnormal_conditions") List<String> abnormalConditions,
            @JsonProperty("explainable_reasons") List<String> explainableReasons,
            @JsonProperty("schedule_window") String scheduleWindow,
            @JsonProperty("work_order_recommended") boolean workOrderRecommended,
            @JsonProperty("alert_recommended") boolean alertRecommended,
            @JsonProperty("model_name") String modelName,
            @JsonProperty("model_version") String modelVersion,
            String disclaimer,
            List<MaintRecItem> recommendations
    ) {}

    public record MaintPredictResp(
            @JsonProperty("equipment_id") String equipmentId,
            @JsonProperty("ml_failure_probability") double mlFailureProbability,
            @JsonProperty("ml_failure_flag") boolean mlFailureFlag,
            @JsonProperty("decision_threshold") double decisionThreshold,
            @JsonProperty("risk_level") String riskLevel,
            @JsonProperty("explainable_reasons") List<String> explainableReasons,
            @JsonProperty("model_name") String modelName,
            @JsonProperty("model_version") String modelVersion,
            String disclaimer
    ) {}

    private final RestClient restClient;
    private final String apiKey;

    public MaintenanceMlClient(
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

    public Optional<MaintAnalyzeResp> analyze(MaintAnalyzeReq req) {
        return post("/maintenance/analyze", req, MaintAnalyzeResp.class);
    }

    public MaintAnalyzeResp analyzeStrict(MaintAnalyzeReq req) {
        RestClient.RequestBodySpec spec = restClient.post().uri("/maintenance/analyze").contentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
        MaintAnalyzeResp resp = spec.body(req).retrieve().body(MaintAnalyzeResp.class);
        if (resp == null) throw new IllegalStateException("Empty response from /maintenance/analyze");
        return resp;
    }

    public Optional<MaintPredictResp> predict(MaintAnalyzeReq req) {
        return post("/maintenance/predict", req, MaintPredictResp.class);
    }

    public Optional<Map<String, Object>> getMetrics() {
        return getMap("/maintenance/metrics");
    }

    private <T, R> Optional<R> post(String path, T body, Class<R> type) {
        try {
            RestClient.RequestBodySpec spec = restClient.post().uri(path).contentType(MediaType.APPLICATION_JSON);
            if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
            return Optional.ofNullable(spec.body(body).retrieve().body(type));
        } catch (Exception ex) {
            log.warn("FastAPI Maintenance call failed on {}: {}", path, ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<Map<String, Object>> getMap(String path) {
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient.get().uri(path);
            if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
            return Optional.ofNullable(spec.retrieve().body(new ParameterizedTypeReference<>() {}));
        } catch (Exception ex) {
            log.warn("FastAPI Maintenance GET failed on {}: {}", path, ex.getMessage());
            return Optional.empty();
        }
    }
}
