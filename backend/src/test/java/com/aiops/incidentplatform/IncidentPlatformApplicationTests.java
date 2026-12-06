package com.aiops.incidentplatform;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import com.aiops.incidentplatform.config.PostgresTestConfiguration;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class IncidentPlatformApplicationTests {

	@Test
	void contextLoads() {
	}

}
