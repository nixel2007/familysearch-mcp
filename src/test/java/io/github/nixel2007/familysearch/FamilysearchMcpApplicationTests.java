package io.github.nixel2007.familysearch;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = { "app.public-url=http://localhost", "app.owner-name=owner",
		"app.owner-password=test-owner-password-123", "app.client-secret=test-client-secret-1234567890",
		"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
class FamilysearchMcpApplicationTests {

	@Test
	void contextLoads() {
	}

}
