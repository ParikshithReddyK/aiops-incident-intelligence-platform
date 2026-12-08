
package com.aiops.incidentplatform.logs.integration;

import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import com.aiops.incidentplatform.logs.entity.LogEventEntity;
import com.aiops.incidentplatform.logs.model.LogLevel;
import com.aiops.incidentplatform.logs.repository.LogEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class LogPaginationIntegrationTest {

    private static final String PATH = "/api/v1/logs/page";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LogEventRepository repository;

    private String serviceName;

    private UUID firstId;
    private UUID secondId;
    private UUID thirdId;

    @BeforeEach
    void setUp() {

        serviceName = "pagination-test-" + UUID.randomUUID();

        firstId = UUID.randomUUID();
        secondId = UUID.randomUUID();
        thirdId = UUID.randomUUID();

        repository.saveAllAndFlush(List.of(

                new LogEventEntity(
                        firstId,
                        serviceName,
                        LogLevel.ERROR,
                        "First event",
                        Instant.parse("2026-12-06T01:00:00Z"),
                        Instant.parse("2026-12-06T05:03:00Z")
                ),

                new LogEventEntity(
                        secondId,
                        serviceName,
                        LogLevel.WARN,
                        "Second event",
                        Instant.parse("2026-12-06T02:00:00Z"),
                        Instant.parse("2026-12-06T05:01:00Z")
                ),

                new LogEventEntity(
                        thirdId,
                        serviceName,
                        LogLevel.ERROR,
                        "Third event",
                        Instant.parse("2026-12-06T03:00:00Z"),
                        Instant.parse("2026-12-06T05:02:00Z")
                ),

                new LogEventEntity(
                        UUID.randomUUID(),
                        serviceName + "-other",
                        LogLevel.ERROR,
                        "Unrelated service event",
                        Instant.parse("2026-12-06T02:00:00Z"),
                        Instant.parse("2026-12-06T05:04:00Z")
                )
        ));
    }

    @Test
    void shouldReturnDefaultPagination() throws Exception {

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.first").value(true));
    }

    @Test
    void shouldReturnFirstPage() throws Exception {

        mockMvc.perform(request()
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false))
                .andExpect(jsonPath("$.content[0].id")
                        .value(firstId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(thirdId.toString()));
    }

    @Test
    void shouldReturnSecondPage() throws Exception {

        mockMvc.perform(request()
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true))
                .andExpect(jsonPath("$.content[0].id")
                        .value(secondId.toString()));
    }

    @Test
    void shouldSortByTimestampAscending() throws Exception {

        mockMvc.perform(request()
                        .param("sortBy", "timestamp")
                        .param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id")
                        .value(firstId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(secondId.toString()))
                .andExpect(jsonPath("$.content[2].id")
                        .value(thirdId.toString()));
    }

    @Test
    void shouldSortByTimestampDescending() throws Exception {

        mockMvc.perform(request()
                        .param("sortBy", "timestamp")
                        .param("direction", "DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id")
                        .value(thirdId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(secondId.toString()))
                .andExpect(jsonPath("$.content[2].id")
                        .value(firstId.toString()));
    }

    @Test
    void shouldSortByReceivedAtByDefault() throws Exception {

        mockMvc.perform(request())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id")
                        .value(firstId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(thirdId.toString()))
                .andExpect(jsonPath("$.content[2].id")
                        .value(secondId.toString()));
    }

    @Test
    void shouldUseIdAsSecondarySortField() throws Exception {

        String tieService = serviceName + "-tie";

        UUID lowerId = UUID.fromString(
                "00000000-0000-0000-0000-000000000001");

        UUID higherId = UUID.fromString(
                "00000000-0000-0000-0000-000000000002");

        Instant timestamp =
                Instant.parse("2026-12-06T06:00:00Z");

        repository.saveAllAndFlush(List.of(
                new LogEventEntity(
                        higherId,
                        tieService,
                        LogLevel.ERROR,
                        "Second UUID",
                        timestamp,
                        timestamp
                ),
                new LogEventEntity(
                        lowerId,
                        tieService,
                        LogLevel.ERROR,
                        "First UUID",
                        timestamp,
                        timestamp
                )
        ));

        mockMvc.perform(get(PATH)
                        .param("serviceName", tieService))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id")
                        .value(lowerId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(higherId.toString()));
    }

    @Test
    void shouldFilterByLevelAndServiceName() throws Exception {

        mockMvc.perform(request()
                        .param("level", "ERROR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].level")
                        .value("ERROR"))
                .andExpect(jsonPath("$.content[1].level")
                        .value("ERROR"))
                .andExpect(jsonPath("$.content[0].serviceName")
                        .value(serviceName))
                .andExpect(jsonPath("$.content[1].serviceName")
                        .value(serviceName));
    }

    @Test
    void shouldApplyInclusiveFromAndExclusiveTo() throws Exception {

        mockMvc.perform(request()
                        .param("from", "2026-12-06T02:00:00Z")
                        .param("to", "2026-12-06T03:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id")
                        .value(secondId.toString()));
    }

    @Test
    void shouldFilterUsingFromOnly() throws Exception {

        mockMvc.perform(request()
                        .param("from", "2026-12-06T02:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id")
                        .value(thirdId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(secondId.toString()));
    }

    @Test
    void shouldFilterUsingToOnly() throws Exception {

        mockMvc.perform(request()
                        .param("to", "2026-12-06T03:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id")
                        .value(firstId.toString()))
                .andExpect(jsonPath("$.content[1].id")
                        .value(secondId.toString()));
    }

    @Test
    void shouldCombineFiltersSortingAndPagination()
            throws Exception {

        mockMvc.perform(request()
                        .param("level", "ERROR")
                        .param("from", "2026-12-06T01:00:00Z")
                        .param("to", "2026-12-06T04:00:00Z")
                        .param("sortBy", "timestamp")
                        .param("direction", "ASC")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id")
                        .value(thirdId.toString()))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void shouldReturnEmptyResults() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("serviceName",
                                serviceName + "-missing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void shouldReturnEmptyContentForOutOfRangePage()
            throws Exception {

        mockMvc.perform(request()
                        .param("page", "10")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.page").value(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "page=-1",
            "size=0",
            "size=101",
            "sortBy=invalidField",
            "direction=INVALID",
            "from=invalid-date",
            "to=invalid-date",
            "from=2026-12-06T01:00:00.123456789Z"
    })
    void shouldRejectInvalidQueryParameter(String parameter)
            throws Exception {

        String[] parts = parameter.split("=", 2);

        mockMvc.perform(get(PATH)
                        .param(parts[0], parts[1]))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_LOG_QUERY"));
    }

    @Test
    void shouldRejectReversedTimeRange() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("from", "2026-12-07T00:00:00Z")
                        .param("to", "2026-12-06T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_LOG_QUERY"));
    }

    @Test
    void shouldRejectEqualTimeRange() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("from", "2026-12-06T00:00:00Z")
                        .param("to", "2026-12-06T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_LOG_QUERY"));
    }

    @Test
    void shouldRejectExcessivePageOffset() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("page", "2147483647")
                        .param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_LOG_QUERY"));
    }

    @Test
    void shouldRejectNonNumericPageNumber() throws Exception {

        mockMvc.perform(get(PATH)
                        .param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_PARAMETER"));
    }

    private MockHttpServletRequestBuilder request() {

        return get(PATH)
                .param("serviceName", serviceName);
    }
}
