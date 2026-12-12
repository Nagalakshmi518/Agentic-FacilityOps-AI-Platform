package com.facilityops.governance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.UUID;

public interface AgentRecommendationRepository extends JpaRepository<AgentRecommendation, UUID>, JpaSpecificationExecutor<AgentRecommendation> {
}
