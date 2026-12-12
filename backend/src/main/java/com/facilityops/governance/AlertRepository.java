package com.facilityops.governance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, UUID>, JpaSpecificationExecutor<Alert> {
    boolean existsByFacilityIdAndSourceAgentAndTitleAndStatusIn(UUID facilityId, String sourceAgent, String title, List<String> statuses);
    long countByStatusIn(List<String> statuses);
}
