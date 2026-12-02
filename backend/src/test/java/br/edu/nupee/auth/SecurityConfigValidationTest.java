package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

class SecurityConfigValidationTest {

	private final SecurityConfig securityConfig = new SecurityConfig();

	private static final List<String> LOCAL_ORIGINS = List.of(
			"http://localhost:5173",
			"http://127.0.0.1:5173",
			"http://[::1]:5173",
			"http://[0:0:0:0:0:0:0:1]:5173",
			"http://[0000:0000:0000:0000:0000:0000:0000:0001]:5173",
			"http://[0:0::1]:5173",
			"http://[::0:1]:5173");

	@Test
	void shouldAllowLocalOriginsOnlyWhenLocalProfileIsActiveAndBlockThemInDefaultAndProdProfiles() {
		MockEnvironment localEnv = new MockEnvironment();
		localEnv.setActiveProfiles("local");
		CorsConfigurationSource localSource = securityConfig.corsConfigurationSource(
				new SecurityProperties(
						List.of(
								"http://localhost:5173",
								"http://127.0.0.1:5173",
								"http://[::1]:5173",
								"http://[0:0:0:0:0:0:0:1]:5173",
								"https://nupee.edu.br"),
						false,
						"lax",
						null,
						null,
						null),
				localEnv);
		CorsConfiguration localConfig = localSource.getCorsConfiguration(
				new MockHttpServletRequest("GET", "/api/auth/me"));
		assertThat(localConfig).isNotNull();
		assertThat(localConfig.getAllowedOrigins()).containsExactly(
				"http://localhost:5173",
				"http://127.0.0.1:5173",
				"http://[::1]:5173",
				"http://[0:0:0:0:0:0:0:1]:5173",
				"https://nupee.edu.br");
		assertThat(localConfig.getAllowCredentials()).isTrue();

		MockEnvironment defaultEnv = new MockEnvironment();
		MockEnvironment prodEnv = new MockEnvironment();
		prodEnv.setActiveProfiles("prod");

		for (MockEnvironment nonLocalEnv : List.of(defaultEnv, prodEnv)) {
			CorsConfigurationSource validRemoteSource = securityConfig.corsConfigurationSource(
					new SecurityProperties(
							List.of(
									"https://nupee.edu.br",
									"https://admin.nupee.edu.br:8443",
									"https://nupee.edu.br:1",
									"https://nupee.edu.br:65535"),
							true,
							"lax",
							null,
							null,
							null),
					nonLocalEnv);
			CorsConfiguration remoteConfig = validRemoteSource.getCorsConfiguration(
					new MockHttpServletRequest("GET", "/api/auth/me"));
			assertThat(remoteConfig).isNotNull();
			assertThat(remoteConfig.getAllowedOrigins()).containsExactly(
					"https://nupee.edu.br",
					"https://admin.nupee.edu.br:8443",
					"https://nupee.edu.br:1",
					"https://nupee.edu.br:65535");

			for (String localOrigin : LOCAL_ORIGINS) {
				assertThatThrownBy(() -> securityConfig.corsConfigurationSource(
						new SecurityProperties(List.of(localOrigin), true, "lax", null, null, null),
						nonLocalEnv))
						.isInstanceOf(IllegalStateException.class)
						.hasMessageContaining("local");
			}
		}
	}

	@Test
	void shouldAllowNonLoopbackIpv6OriginWithoutDnsLookupInNonLocalProfile() {
		MockEnvironment prodEnv = new MockEnvironment();
		prodEnv.setActiveProfiles("prod");

		CorsConfigurationSource source = securityConfig.corsConfigurationSource(
				new SecurityProperties(List.of("https://[2001:db8::1]:8443"), true, "lax", null, null, null),
				prodEnv);
		CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/auth/me"));
		assertThat(config).isNotNull();
		assertThat(config.getAllowedOrigins()).containsExactly("https://[2001:db8::1]:8443");
	}

	@Test
	void shouldRejectInvalidPortsEmptyPortsWildcardsTrailingSlashesPathsAndInvalidSchemesInCorsOrigins() {
		MockEnvironment env = new MockEnvironment();

		for (String invalidOrigin : List.of(
				"*",
				"https://*.nupee.edu.br",
				"https://nupee.edu.br/",
				"https://nupee.edu.br/painel",
				"nupee.edu.br",
				"ftp://nupee.edu.br",
				"https://user:pass@nupee.edu.br",
				"https://nupee.edu.br?foo=bar",
				"https://nupee.edu.br#frag",
				"https://nupee.edu.br:0",
				"https://nupee.edu.br:65536",
				"https://nupee.edu.br:99999",
				"https://nupee.edu.br:",
				"https://nupee.edu.br:abc",
				"http://[::1]:")) {
			assertThatThrownBy(() -> securityConfig.corsConfigurationSource(
					new SecurityProperties(List.of(invalidOrigin), true, "lax", null, null, null),
					env))
					.isInstanceOf(IllegalStateException.class);
		}
	}
}
