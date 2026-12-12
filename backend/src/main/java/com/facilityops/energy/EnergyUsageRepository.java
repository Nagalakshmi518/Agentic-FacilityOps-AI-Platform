package com.facilityops.energy;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.util.UUID;

public interface EnergyUsageRepository extends JpaRepository<EnergyUsage, UUID>, JpaSpecificationExecutor<EnergyUsage> {
    List<EnergyUsage> findByFacilityIdOrderByRecordedAtDesc(UUID facilityId, Pageable pageable);
    List<EnergyUsage> findByAnomalyDetectedTrueOrderByRecordedAtDesc(Pageable pageable);
}
