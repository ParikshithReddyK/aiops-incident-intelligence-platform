
package com.aiops.incidentplatform.logs.dto;

import java.util.List;

public record LogPageResponse(
        List<LogIngestionResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
}
