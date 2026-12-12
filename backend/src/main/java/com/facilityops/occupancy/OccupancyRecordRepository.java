package com.facilityops.occupancy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.UUID;

public interface OccupancyRecordRepository extends JpaRepository<OccupancyRecord, UUID>, JpaSpecificationExecutor<OccupancyRecord> {
}
