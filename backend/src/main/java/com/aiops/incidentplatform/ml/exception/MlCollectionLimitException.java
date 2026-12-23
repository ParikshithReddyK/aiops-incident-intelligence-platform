package com.aiops.incidentplatform.ml.exception;

public final class MlCollectionLimitException
        extends RuntimeException {

    public enum LimitType {

        WINDOW,

        ANALYSIS
    }

    private final LimitType limitType;

    public MlCollectionLimitException(
            LimitType limitType
    ) {

        super(
                "ML log collection limit exceeded: "
                + limitType
        );

        this.limitType = limitType;
    }

    public LimitType getLimitType() {

        return limitType;
    }
}
