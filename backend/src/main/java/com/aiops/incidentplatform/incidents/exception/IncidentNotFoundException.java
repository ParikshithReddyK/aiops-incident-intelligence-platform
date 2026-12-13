
package com.aiops.incidentplatform.incidents.exception;

import java.util.UUID;

public class IncidentNotFoundException
        extends RuntimeException {

    public IncidentNotFoundException(UUID id) {
        super("Incident not found with ID: " + id);
    }
}
