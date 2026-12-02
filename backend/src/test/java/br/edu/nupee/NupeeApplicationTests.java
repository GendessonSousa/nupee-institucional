package br.edu.nupee;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.nupee.auth.SecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NupeeApplicationTests {

	@Autowired
	private SecurityProperties securityProperties;

	@Test
	void contextLoadsWithSafeProductionDefaults() {
		assertThat(securityProperties.cookieSecure()).isTrue();
		assertThat(securityProperties.cookieSameSite()).isEqualTo("Lax");
		assertThat(securityProperties.corsAllowedOrigins()).isEmpty();
	}
}
