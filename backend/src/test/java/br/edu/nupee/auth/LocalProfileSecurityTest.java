package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.nupee.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("local")
@Import(TestcontainersConfiguration.class)
class LocalProfileSecurityTest {

	@Autowired
	private SecurityProperties securityProperties;

	@Test
	void shouldEnableLocalDevelopmentDefaultsOnlyWhenLocalProfileIsActive() {
		assertThat(securityProperties.cookieSecure()).isFalse();
		assertThat(securityProperties.cookieSameSite()).isEqualTo("Lax");
		assertThat(securityProperties.corsAllowedOrigins()).containsExactly("http://localhost:5173");
	}
}
