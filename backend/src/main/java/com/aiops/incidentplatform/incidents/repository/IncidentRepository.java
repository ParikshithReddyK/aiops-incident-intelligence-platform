
package com.aiops.incidentplatform.incidents.repository;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface IncidentRepository
        extends JpaRepository<IncidentEntity, UUID> {

    boolean existsByServiceNameAndRuleCodeAndWindowStartAndWindowEnd(
            String serviceName,
            String ruleCode,
            Instant windowStart,
            Instant windowEnd
    );
}
