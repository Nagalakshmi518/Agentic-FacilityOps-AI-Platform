package com.facilityops.occupancy;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class OccupancyMlClient {

    public record OccupancyAnalyzeReq(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("occupied_count") int occupiedCount,
            int capacity,
            @JsonProperty("temperature_c") double temperatureC,
            @JsonProperty("humidity_pct") double humidityPct,
            @JsonProperty("light_lux") double lightLux,
            @JsonProperty("co2_ppm") double co2Ppm,
            @JsonProperty("hour_of_day") int hourOfDay,
            @JsonProperty("day_of_week") int dayOfWeek,
            @JsonProperty("is_weekend") boolean isWeekend
    ) {}

    public record OccupancyAnalyzeResp(
            @JsonProperty("facility_id") String facilityId,
            @JsonProperty("zone_name") String zoneName,
            @JsonProperty("utilization_pct") double utilizationPct,
            @JsonProperty("occupied_probability") double occupiedProbability,
            @JsonProperty("overcrowding_detected") boolean overcrowdingDetected,
            @JsonProperty("underutilized_detected") boolean underutilizedDetected,
            @JsonProperty("iaq_warning") boolean iaqWarning,
            String status,
            @JsonProperty("alert_recommended") boolean alertRecommended,
            @JsonProperty("alert_severity") String alertSeverity,
            List<String> findings,
            @JsonProperty("recommendation_title") String recommendationTitle,
            @JsonProperty("recommendation_text") String recommendationText,
            @JsonProperty("model_version") String modelVersion
    ) {}

    private final RestClient restClient;
    private final String apiKey;

    public OccupancyMlClient(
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

    public OccupancyAnalyzeResp analyzeStrict(OccupancyAnalyzeReq req) {
        RestClient.RequestBodySpec spec = restClient.post().uri("/occupancy/analyze").contentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) spec = spec.header("X-Service-Key", apiKey);
        OccupancyAnalyzeResp resp = spec.body(req).retrieve().body(OccupancyAnalyzeResp.class);
        if (resp == null) throw new IllegalStateException("Empty response from /occupancy/analyze");
        return resp;
    }
}
