package com.facilityops.governance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.UUID;

public interface AgentExecutionLogRepository extends JpaRepository<AgentExecutionLog, UUID>, JpaSpecificationExecutor<AgentExecutionLog> {
}
