package com.aiops.incidentplatform.logs.repository;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import org.springframework.data.repository.query.Param;

import java.time.Instant;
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

    @Query("""
            SELECT DISTINCT e.serviceName
            FROM LogEventEntity e
            WHERE e.timestamp >= :windowStart
              AND e.timestamp < :windowEnd
            ORDER BY e.serviceName
            """)
    List<String> findActiveServiceNamesForMl(

            @Param("windowStart")
            Instant windowStart,

            @Param("windowEnd")
            Instant windowEnd,

            Pageable pageable
    );

    @Query("""
            SELECT e
            FROM LogEventEntity e
            WHERE e.serviceName = :serviceName
              AND e.timestamp >= :windowStart
              AND e.timestamp < :windowEnd
            ORDER BY e.timestamp ASC, e.id ASC
            """)
    List<LogEventEntity> findLogEventsForMl(

            @Param("serviceName")
            String serviceName,

            @Param("windowStart")
            Instant windowStart,

            @Param("windowEnd")
            Instant windowEnd,

            Pageable pageable
    );

    @Query("""
            SELECT e
            FROM LogEventEntity e
            WHERE e.serviceName = :serviceName
              AND e.level IN (:levels)
              AND e.timestamp >= :windowStart
              AND e.timestamp < :windowEnd
            ORDER BY e.timestamp ASC, e.id ASC
            """)
    List<LogEventEntity> findLogEventsForRootCauseAnalysis(

            @Param("serviceName")
            String serviceName,

            @Param("levels")
            List<LogLevel> levels,

            @Param("windowStart")
            Instant windowStart,

            @Param("windowEnd")
            Instant windowEnd,

            Pageable pageable
    );
}
