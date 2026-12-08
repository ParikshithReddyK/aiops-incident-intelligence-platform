
package com.aiops.incidentplatform.logs.repository;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LogEventRepository
        extends JpaRepository<LogEventEntity, UUID>,
                JpaSpecificationExecutor<LogEventEntity> {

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

    Page<LogEventEntity> findByLevel(
            LogLevel level,
            Pageable pageable
    );

    Page<LogEventEntity> findByServiceName(
            String serviceName,
            Pageable pageable
    );

    Page<LogEventEntity> findByLevelAndServiceName(
            LogLevel level,
            String serviceName,
            Pageable pageable
    );
}
