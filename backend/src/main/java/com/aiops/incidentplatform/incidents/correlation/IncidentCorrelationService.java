
package com.aiops.incidentplatform.incidents.correlation;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.exception.IncidentNotFoundException;
import com.aiops.incidentplatform.incidents.exception.InvalidIncidentQueryException;
import com.aiops.incidentplatform.incidents.repository.IncidentRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class IncidentCorrelationService {

    private static final int MAX_GAP_MINUTES = 60;

    private static final int MAX_PAGE_SIZE = 100;

    private static final String CORRELATION_TYPE =
            "SAME_SERVICE_TEMPORAL_PROXIMITY";

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc("windowStart"),
            Sort.Order.asc("id")
    );

    private final IncidentRepository incidentRepository;

    public IncidentCorrelationService(
            IncidentRepository incidentRepository) {

        this.incidentRepository = incidentRepository;
    }

    @Transactional(readOnly = true)
    public IncidentCorrelationResponse findRelatedIncidents(
            UUID incidentId,
            int maxGapMinutes,
            int page,
            int size) {

        validateQuery(
                maxGapMinutes,
                page,
                size
        );

        IncidentEntity referenceIncident =
                incidentRepository.findById(incidentId)
                        .orElseThrow(() ->
                                new IncidentNotFoundException(
                                        incidentId
                                )
                        );

        Instant lowerBound =
                referenceIncident.getWindowStart()
                        .minus(
                                maxGapMinutes,
                                ChronoUnit.MINUTES
                        );

        Instant upperBound =
                referenceIncident.getWindowEnd()
                        .plus(
                                maxGapMinutes,
                                ChronoUnit.MINUTES
                        );

        Specification<IncidentEntity> specification =
                buildCorrelationSpecification(
                        referenceIncident,
                        lowerBound,
                        upperBound
                );

        Page<IncidentEntity> relatedIncidents =
                incidentRepository.findAll(
                        specification,
                        PageRequest.of(
                                page,
                                size,
                                DEFAULT_SORT
                        )
                );

        return new IncidentCorrelationResponse(
                referenceIncident.getId(),
                referenceIncident.getServiceName(),
                referenceIncident.getWindowStart(),
                referenceIncident.getWindowEnd(),
                maxGapMinutes,
                CORRELATION_TYPE,
                relatedIncidents.getContent()
                        .stream()
                        .map(this::toRelatedIncident)
                        .toList(),
                relatedIncidents.getNumber(),
                relatedIncidents.getSize(),
                relatedIncidents.getTotalElements(),
                relatedIncidents.getTotalPages(),
                relatedIncidents.isFirst(),
                relatedIncidents.isLast()
        );
    }

    private Specification<IncidentEntity>
    buildCorrelationSpecification(
            IncidentEntity referenceIncident,
            Instant lowerBound,
            Instant upperBound) {

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.and(

                        criteriaBuilder.notEqual(
                                root.get("id"),
                                referenceIncident.getId()
                        ),

                        criteriaBuilder.equal(
                                root.get("serviceName"),
                                referenceIncident.getServiceName()
                        ),

                        criteriaBuilder.lessThanOrEqualTo(
                                root.<Instant>get("windowStart"),
                                upperBound
                        ),

                        criteriaBuilder.greaterThanOrEqualTo(
                                root.<Instant>get("windowEnd"),
                                lowerBound
                        )
                );
    }

    private void validateQuery(
            int maxGapMinutes,
            int page,
            int size) {

        if (maxGapMinutes < 0
                || maxGapMinutes > MAX_GAP_MINUTES) {

            throw new InvalidIncidentQueryException(
                    "Maximum correlation gap must be "
                            + "between 0 and 60 minutes"
            );
        }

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
    }

    private IncidentCorrelationResponse.RelatedIncident
    toRelatedIncident(IncidentEntity incident) {

        return new IncidentCorrelationResponse.RelatedIncident(
                incident.getId(),
                incident.getRuleCode(),
                incident.getTitle(),
                incident.getSeverity(),
                incident.getStatus(),
                incident.getEventCount(),
                incident.getWindowStart(),
                incident.getWindowEnd(),
                incident.getDetectedAt()
        );
    }
}
