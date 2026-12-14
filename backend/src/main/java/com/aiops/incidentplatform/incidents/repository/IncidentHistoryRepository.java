
package com.aiops.incidentplatform.incidents.repository;

import com.aiops.incidentplatform.incidents.entity.IncidentHistoryEntity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface IncidentHistoryRepository
        extends JpaRepository<IncidentHistoryEntity, Long> {

    List<IncidentHistoryEntity>
    findAllByIncidentIdOrderByIdAsc(UUID incidentId);
}
