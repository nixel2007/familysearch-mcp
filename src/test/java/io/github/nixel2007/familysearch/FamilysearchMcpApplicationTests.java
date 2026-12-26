package io.github.nixel2007.familysearch;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = { "app.public-url=http://localhost", "app.allowed-emails=owner@gmail.com",
		"GOOGLE_CLIENT_ID=test-google-client", "GOOGLE_CLIENT_SECRET=test-google-secret", "app.client-secret=test-client-secret-1234567890",
		"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
class FamilysearchMcpApplicationTests {

	@Test
	void contextLoads() {
	}

}
