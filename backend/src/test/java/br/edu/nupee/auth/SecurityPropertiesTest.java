package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class SecurityPropertiesTest {

	@Test
	void shouldAcceptValidSameSiteAndSecureCombinationsAndNormalizeValues() {
		SecurityProperties defaultProps = new SecurityProperties(List.of(), true, null, null, null, null);
		assertThat(defaultProps.cookieSameSite()).isEqualTo("Lax");

		SecurityProperties laxHttp = new SecurityProperties(List.of(), false, "lax", null, null, null);
		assertThat(laxHttp.cookieSameSite()).isEqualTo("Lax");

		SecurityProperties strictHttp = new SecurityProperties(List.of(), false, "STRICT", null, null, null);
		assertThat(strictHttp.cookieSameSite()).isEqualTo("Strict");

		SecurityProperties noneHttps = new SecurityProperties(List.of(), true, "none", null, null, null);
		assertThat(noneHttps.cookieSameSite()).isEqualTo("None");
	}

	@Test
	void shouldRejectSameSiteNoneWithoutSecureAndRejectUnsupportedSameSiteValues() {
		assertThatThrownBy(() -> new SecurityProperties(List.of(), false, "none", null, null, null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("SESSION_COOKIE_SECURE=true");

		assertThatThrownBy(() -> new SecurityProperties(List.of(), true, "invalid", null, null, null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("SESSION_COOKIE_SAME_SITE");
	}
}
