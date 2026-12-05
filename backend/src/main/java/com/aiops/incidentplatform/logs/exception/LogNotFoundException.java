package com.aiops.incidentplatform.logs.exception;

import java.util.UUID;

public class LogNotFoundException extends RuntimeException {

    public LogNotFoundException(UUID id) {
        super("Log not found with ID: " + id);
    }
}
