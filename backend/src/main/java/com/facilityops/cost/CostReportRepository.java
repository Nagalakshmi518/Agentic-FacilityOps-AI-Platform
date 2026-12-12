package com.facilityops.cost;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.UUID;

public interface CostReportRepository extends JpaRepository<CostReport, UUID>, JpaSpecificationExecutor<CostReport> {
}
