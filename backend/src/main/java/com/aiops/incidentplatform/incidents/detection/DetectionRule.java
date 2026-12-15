
package com.aiops.incidentplatform.incidents.detection;

import java.time.Instant;

public interface DetectionRule {

    String code();

    boolean enabled();

    int evaluate(Instant now);
}
