
package com.aiops.incidentplatform.incidents.specification;

import com.aiops.incidentplatform.incidents.entity.IncidentEntity;
import com.aiops.incidentplatform.incidents.model.IncidentSeverity;
import com.aiops.incidentplatform.incidents.model.IncidentStatus;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class IncidentSpecification {

    private IncidentSpecification() {
    }

    public static Specification<IncidentEntity> withFilters(
            IncidentStatus status,
            IncidentSeverity severity,
            String serviceName) {

        return (root, query, criteriaBuilder) -> {

            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("status"),
                        status
                ));
            }

            if (severity != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("severity"),
                        severity
                ));
            }

            if (serviceName != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("serviceName"),
                        serviceName.trim()
                ));
            }

            return criteriaBuilder.and(
                    predicates.toArray(new Predicate[0])
            );
        };
    }
}
