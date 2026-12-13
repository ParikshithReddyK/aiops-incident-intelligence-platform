package com.aiops.incidentplatform.common.exception;

import com.aiops.incidentplatform.logs.exception.LogNotFoundException;

import jakarta.servlet.http.HttpServletRequest;

import com.aiops.incidentplatform.logs.exception.InvalidLogQueryException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.aiops.incidentplatform.incidents.exception.IncidentNotFoundException;
import com.aiops.incidentplatform.incidents.exception.InvalidIncidentQueryException;
import com.aiops.incidentplatform.incidents.exception.InvalidIncidentTransitionException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        Map<String, String> errors = new LinkedHashMap<>();

        ex.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage()
                ));

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED",
                "Request validation failed",
                request.getRequestURI(),
                errors
        );
    }


@ExceptionHandler(IncidentNotFoundException.class)
public ResponseEntity<ApiErrorResponse> handleIncidentNotFound(
        IncidentNotFoundException ex,
        HttpServletRequest request) {

    return buildResponse(
            HttpStatus.NOT_FOUND,
            "INCIDENT_NOT_FOUND",
            ex.getMessage(),
            request.getRequestURI(),
            Map.of()
    );
}

@ExceptionHandler(InvalidIncidentQueryException.class)
public ResponseEntity<ApiErrorResponse> handleInvalidIncidentQuery(
        InvalidIncidentQueryException ex,
        HttpServletRequest request) {

    return buildResponse(
            HttpStatus.BAD_REQUEST,
            "INVALID_INCIDENT_QUERY",
            ex.getMessage(),
            request.getRequestURI(),
            Map.of()
    );
}


@ExceptionHandler(InvalidIncidentTransitionException.class)
public ResponseEntity<ApiErrorResponse> handleInvalidIncidentTransition(
        InvalidIncidentTransitionException ex,
        HttpServletRequest request) {

    return buildResponse(
            HttpStatus.CONFLICT,
            "INVALID_INCIDENT_TRANSITION",
            ex.getMessage(),
            request.getRequestURI(),
            Map.of()
    );
}


@ExceptionHandler(InvalidLogQueryException.class)
public ResponseEntity<ApiErrorResponse> handleInvalidLogQuery(
        InvalidLogQueryException ex,
        HttpServletRequest request) {

    return buildResponse(
            HttpStatus.BAD_REQUEST,
            "INVALID_LOG_QUERY",
            ex.getMessage(),
            request.getRequestURI(),
            Map.of()
    );
}


    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidRequestBody(
            HttpMessageNotReadableException ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_REQUEST_BODY",
                "Request body contains invalid or malformed data",
                request.getRequestURI(),
                Map.of()
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_PARAMETER",
                "Invalid value for parameter: " + ex.getName(),
                request.getRequestURI(),
                Map.of()
        );
    }

    @ExceptionHandler(LogNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleLogNotFound(
            LogNotFoundException ex,
            HttpServletRequest request) {

        return buildResponse(
                HttpStatus.NOT_FOUND,
                "LOG_NOT_FOUND",
                ex.getMessage(),
                request.getRequestURI(),
                Map.of()
        );
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status,
            String code,
            String message,
            String path,
            Map<String, String> errors) {

        ApiErrorResponse response = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                code,
                message,
                path,
                errors
        );

        return ResponseEntity.status(status).body(response);
    }
}
