
package com.aiops.incidentplatform.logs.repository;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LogEventRepository
        extends JpaRepository<LogEventEntity, UUID> {

    List<LogEventEntity> findByLevel(
            LogLevel level,
            Sort sort
    );

    List<LogEventEntity> findByServiceName(
            String serviceName,
            Sort sort
    );

    List<LogEventEntity> findByLevelAndServiceName(
            LogLevel level,
            String serviceName,
            Sort sort
    );
}
