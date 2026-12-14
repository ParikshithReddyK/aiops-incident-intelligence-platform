
package com.aiops.incidentplatform.incidents.service;

import com.aiops.incidentplatform.incidents.dto.IncidentPageResponse;
import com.aiops.incidentplatform.incidents.dto.IncidentResponse;
import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.exception.IncidentNotFoundException;
import com.aiops.incidentplatform.incidents.exception.InvalidIncidentQueryException;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;
import com.aiops.incidentplatform.incidents.specification.IncidentSpecification;
import com.aiops.incidentplatform.incidents.exception.InvalidIncidentTransitionException;
import com.aiops.incidentplatform.incidents.dto.IncidentHistoryResponse;
import com.aiops.incidentplatform.incidents.entity.IncidentHistoryEntity;
import com.aiops.incidentplatform.incidents.model.IncidentAction;
import com.aiops.incidentplatform.incidents.repository.IncidentHistoryRepository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class IncidentService {

    private static final int MAX_PAGE_SIZE = 100;

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.desc("detectedAt"),
            Sort.Order.asc("id")
    );

    
private final IncidentRepository incidentRepository;

private final IncidentHistoryRepository incidentHistoryRepository;

public IncidentService(
        IncidentRepository incidentRepository,
        IncidentHistoryRepository incidentHistoryRepository) {

    this.incidentRepository = incidentRepository;
    this.incidentHistoryRepository =
            incidentHistoryRepository;
}


private void recordTransition(
        IncidentEntity incident,
        IncidentAction action,
        IncidentStatus previousStatus) {

    IncidentHistoryEntity history =
            new IncidentHistoryEntity(
                    incident.getId(),
                    action,
                    previousStatus,
                    incident.getStatus()
            );

    incidentHistoryRepository.save(history);
}



    @Transactional(readOnly = true)
    public IncidentPageResponse getIncidents(
            IncidentStatus status,
            IncidentSeverity severity,
            String serviceName,
            int page,
            int size) {

        if (page < 0) {
            throw new InvalidIncidentQueryException(
                    "Page number must not be negative"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidIncidentQueryException(
                    "Page size must be between 1 and 100"
            );
        }

        if ((long) page * size > Integer.MAX_VALUE) {
            throw new InvalidIncidentQueryException(
                    "Requested page offset is too large"
            );
        }

        if (serviceName != null &&
                (serviceName.isBlank()
                        || serviceName.trim().length() > 100)) {

            throw new InvalidIncidentQueryException(
                    "Service name must contain 1 to 100 characters"
            );
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                DEFAULT_SORT
        );

        Page<IncidentEntity> incidents =
                incidentRepository.findAll(
                        IncidentSpecification.withFilters(
                                status,
                                severity,
                                serviceName
                        ),
                        pageable
                );

        return new IncidentPageResponse(
                incidents.getContent()
                        .stream()
                        .map(this::toResponse)
                        .toList(),
                incidents.getNumber(),
                incidents.getSize(),
                incidents.getTotalElements(),
                incidents.getTotalPages(),
                incidents.isFirst(),
                incidents.isLast()
        );
    }



@Transactional
public IncidentResponse acknowledgeIncident(UUID id) {

    IncidentEntity incident = findIncidentForUpdate(id);

    IncidentStatus previousStatus = incident.getStatus();

    try {
        incident.acknowledge();
    } catch (IllegalStateException ex) {
        throw new InvalidIncidentTransitionException(
                ex.getMessage()
        );
    }

    recordTransition(
            incident,
            IncidentAction.ACKNOWLEDGE,
            previousStatus
    );

    return toResponse(incident);
}



@Transactional
public IncidentResponse resolveIncident(UUID id) {

    IncidentEntity incident = findIncidentForUpdate(id);

    IncidentStatus previousStatus = incident.getStatus();

    try {
        incident.resolve();
    } catch (IllegalStateException ex) {
        throw new InvalidIncidentTransitionException(
                ex.getMessage()
        );
    }

    recordTransition(
            incident,
            IncidentAction.RESOLVE,
            previousStatus
    );

    return toResponse(incident);
}


@Transactional(readOnly = true)
public List<IncidentHistoryResponse> getIncidentHistory(
        UUID id) {

    if (!incidentRepository.existsById(id)) {

        throw new IncidentNotFoundException(id);
    }

    return incidentHistoryRepository
            .findAllByIncidentIdOrderByIdAsc(id)
            .stream()
            .map(history -> new IncidentHistoryResponse(
                    history.getId(),
                    history.getIncidentId(),
                    history.getAction(),
                    history.getPreviousStatus(),
                    history.getNewStatus(),
                    history.getTransitionedAt()
            ))
            .toList();
}



private IncidentEntity findIncidentForUpdate(UUID id) {

    return incidentRepository.findByIdForUpdate(id)
            .orElseThrow(() ->
                    new IncidentNotFoundException(id)
            );
}



    @Transactional(readOnly = true)
    public IncidentResponse getIncidentById(UUID id) {

        IncidentEntity incident =
                incidentRepository.findById(id)
                        .orElseThrow(() ->
                                new IncidentNotFoundException(id)
                        );

        return toResponse(incident);
    }

    private IncidentResponse toResponse(
            IncidentEntity incident) {

        return new IncidentResponse(
                incident.getId(),
                incident.getServiceName(),
                incident.getRuleCode(),
                incident.getTitle(),
                incident.getDescription(),
                incident.getSeverity(),
                incident.getStatus(),
                incident.getEventCount(),
                incident.getWindowStart(),
                incident.getWindowEnd(),
                incident.getDetectedAt()
        );
    }
}
