package com.aiops.incidentplatform.ml.exception;

public final class MlServiceException extends RuntimeException {

    public enum FailureType {
        HTTP_ERROR,
        UNAVAILABLE,
        PROTOCOL_ERROR
    }

    private final FailureType failureType;

    private final Integer httpStatus;

    private MlServiceException(
            FailureType failureType,
            Integer httpStatus,
            String message
    ) {
        super(message);

        this.failureType = failureType;
        this.httpStatus = httpStatus;
    }

    public static MlServiceException httpError(
            int status
    ) {

        return new MlServiceException(
                FailureType.HTTP_ERROR,
                status,
                "ML service returned HTTP status " + status
        );
    }

    public static MlServiceException unavailable() {

        return new MlServiceException(
                FailureType.UNAVAILABLE,
                null,
                "ML service is unavailable or the request timed out"
        );
    }

    public static MlServiceException protocolError() {

        return new MlServiceException(
                FailureType.PROTOCOL_ERROR,
                null,
                "ML service communication contained an invalid or empty payload"
        );
    }

    public FailureType getFailureType() {
        return failureType;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }
}
