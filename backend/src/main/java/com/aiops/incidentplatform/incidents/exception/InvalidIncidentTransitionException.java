
package com.aiops.incidentplatform.incidents.exception;

public class InvalidIncidentTransitionException
        extends RuntimeException {

    public InvalidIncidentTransitionException(String message) {
        super(message);
    }
}
