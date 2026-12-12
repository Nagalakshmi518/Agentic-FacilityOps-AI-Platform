package com.facilityops.intelligence;

import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AgentStatusTracker {

    public static final List<String> ALL_AGENTS = List.of(
            "ENERGY_AGENT",
            "MAINTENANCE_AGENT",
            "OCCUPANCY_AGENT",
            "SECURITY_AGENT",
            "COST_AGENT"
    );

    public record AgentStatusSnapshot(
            UUID facilityId,
            String agentName,
            String status,
            int attempts,
            long durationMs,
            Instant updatedAt,
            String errorMessage
    ) {}

    private final Map<String, AgentStatusSnapshot> snapshots = new ConcurrentHashMap<>();

    public void update(UUID facilityId, String agentName, String status, int attempts, long durationMs, String error) {
        String key = facilityId + "::" + agentName;
        snapshots.put(key, new AgentStatusSnapshot(facilityId, agentName, status, attempts, durationMs, Instant.now(), error));
    }

    public List<AgentStatusSnapshot> getForFacility(UUID facilityId) {
        List<AgentStatusSnapshot> list = new ArrayList<>();
        for (String agent : ALL_AGENTS) {
            AgentStatusSnapshot snap = snapshots.get(facilityId + "::" + agent);
            list.add(snap != null ? snap : new AgentStatusSnapshot(facilityId, agent, "IDLE", 0, 0L, null, null));
        }
        return list;
    }

    public List<AgentStatusSnapshot> getAll() {
        return new ArrayList<>(snapshots.values());
    }
}
