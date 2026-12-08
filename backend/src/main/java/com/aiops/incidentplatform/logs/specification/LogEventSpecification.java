
package com.aiops.incidentplatform.logs.specification;

import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class LogEventSpecification {

    private LogEventSpecification() {
    }

    public static Specification<LogEventEntity> withFilters(
            LogLevel level,
            String serviceName,
            Instant from,
            Instant to) {

        return (root, query, criteriaBuilder) -> {

            List<Predicate> predicates = new ArrayList<>();

            if (level != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("level"),
                        level
                ));
            }

            if (serviceName != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("serviceName"),
                        serviceName.trim()
                ));
            }

            if (from != null) {
                predicates.add(
                        criteriaBuilder.greaterThanOrEqualTo(
                                root.<Instant>get("timestamp"),
                                from
                        )
                );
            }

            if (to != null) {
                predicates.add(
                        criteriaBuilder.lessThan(
                                root.<Instant>get("timestamp"),
                                to
                        )
                );
            }

            return criteriaBuilder.and(
                    predicates.toArray(new Predicate[0])
            );
        };
    }
}
