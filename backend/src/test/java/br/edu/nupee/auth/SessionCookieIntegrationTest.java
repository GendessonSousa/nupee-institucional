package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.nupee.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {
				"nupee.security.cookie-secure=true",
				"server.servlet.session.cookie.secure=true",
				"server.servlet.session.cookie.same-site=lax",
				"server.servlet.session.cookie.http-only=true"
		})
@Import(TestcontainersConfiguration.class)
class SessionCookieIntegrationTest {

	@LocalServerPort
	private int port;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private final HttpClient httpClient = HttpClient.newHttpClient();

	@BeforeEach
	void setUp() {
		adminUserRepository.deleteAllInBatch();
		adminUserRepository.saveAndFlush(new AdminUser(
				"Admin Cookie",
				"cookie@nupee.edu.br",
				passwordEncoder.encode("senhacookie123"),
				true));
	}

	@AfterEach
	void tearDown() {
		adminUserRepository.deleteAllInBatch();
	}

	@Test
	void shouldEmitExpectedHttpOnlySecureSameSiteSessionCookieAndNonHttpOnlyCsrfCookie() throws Exception {
		HttpResponse<String> csrfResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(csrfResponse.statusCode()).isEqualTo(204);
		String initialXsrfHeader = lastHeaderStartingWith(csrfResponse, "XSRF-TOKEN=");
		assertThat(initialXsrfHeader).contains("Secure");
		assertThat(initialXsrfHeader.toLowerCase()).contains("samesite=lax");
		assertThat(initialXsrfHeader.toLowerCase()).doesNotContain("httponly");
		String initialXsrfValue = cookieValue(initialXsrfHeader, "XSRF-TOKEN");

		HttpResponse<String> loginResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header(HttpHeaders.COOKIE, "XSRF-TOKEN=" + initialXsrfValue)
						.header("X-XSRF-TOKEN", initialXsrfValue)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "cookie@nupee.edu.br", "password": "senhacookie123"}
								"""))
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(loginResponse.statusCode()).isEqualTo(200);
		assertThat(loginResponse.body()).contains("cookie@nupee.edu.br").doesNotContain("passwordHash");

		String sessionCookieHeader = lastHeaderStartingWith(loginResponse, "JSESSIONID=");
		assertThat(sessionCookieHeader).contains("HttpOnly").contains("Secure");
		assertThat(sessionCookieHeader.toLowerCase()).contains("samesite=lax");
		String jsessionId = cookieValue(sessionCookieHeader, "JSESSIONID");
		assertThat(jsessionId).isNotBlank();

		String rotatedXsrfHeader = lastHeaderStartingWith(loginResponse, "XSRF-TOKEN=");
		assertThat(rotatedXsrfHeader).contains("Secure");
		assertThat(rotatedXsrfHeader.toLowerCase()).contains("samesite=lax");
		assertThat(rotatedXsrfHeader.toLowerCase()).doesNotContain("httponly");
		String rotatedXsrfValue = cookieValue(rotatedXsrfHeader, "XSRF-TOKEN");
		assertThat(rotatedXsrfValue).isNotBlank().isNotEqualTo(initialXsrfValue);

		// Novo login enviando o JSESSIONID existente deve rotacionar o ID de sessão no Tomcat (session fixation)
		HttpResponse<String> reloginResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + jsessionId + "; XSRF-TOKEN=" + rotatedXsrfValue)
						.header("X-XSRF-TOKEN", rotatedXsrfValue)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "cookie@nupee.edu.br", "password": "senhacookie123"}
								"""))
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(reloginResponse.statusCode()).isEqualTo(200);
		String reloginSessionHeader = lastHeaderStartingWith(reloginResponse, "JSESSIONID=");
		String rotatedJsessionId = cookieValue(reloginSessionHeader, "JSESSIONID");
		assertThat(rotatedJsessionId).isNotBlank().isNotEqualTo(jsessionId);
		String reloginXsrfValue = cookieValue(lastHeaderStartingWith(reloginResponse, "XSRF-TOKEN="), "XSRF-TOKEN");
		assertThat(reloginXsrfValue).isNotBlank().isNotEqualTo(rotatedXsrfValue);

		jsessionId = rotatedJsessionId;
		rotatedXsrfValue = reloginXsrfValue;

		HttpResponse<String> meResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/me"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + jsessionId + "; XSRF-TOKEN=" + rotatedXsrfValue)
						.GET()
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(meResponse.statusCode()).isEqualTo(200);
		assertThat(meResponse.body()).contains("cookie@nupee.edu.br");

		// Desativação no meio da sessão deve invalidar imediatamente também no servlet container real
		AdminUser activeAdmin = adminUserRepository.findByEmailIgnoreCase("cookie@nupee.edu.br").orElseThrow();
		activeAdmin.setActive(false);
		adminUserRepository.saveAndFlush(activeAdmin);

		HttpResponse<String> deactivatedMeResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/me"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + jsessionId + "; XSRF-TOKEN=" + rotatedXsrfValue)
						.GET()
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(deactivatedMeResponse.statusCode()).isEqualTo(401);
		String invalidatedCookieHeader = lastHeaderStartingWith(deactivatedMeResponse, "JSESSIONID=");
		assertThat(invalidatedCookieHeader).contains("Max-Age=0").contains("HttpOnly").contains("Secure");
		assertThat(invalidatedCookieHeader.toLowerCase()).contains("samesite=lax");

		// Reativa apenas para testar o fluxo de logout completo em outra sessão válida
		activeAdmin.setActive(true);
		adminUserRepository.saveAndFlush(activeAdmin);

		HttpResponse<String> logoutLoginResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header(HttpHeaders.COOKIE, "XSRF-TOKEN=" + initialXsrfValue)
						.header("X-XSRF-TOKEN", initialXsrfValue)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "cookie@nupee.edu.br", "password": "senhacookie123"}
								"""))
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(logoutLoginResponse.statusCode()).isEqualTo(200);
		String logoutSessionId = cookieValue(lastHeaderStartingWith(logoutLoginResponse, "JSESSIONID="), "JSESSIONID");
		String logoutXsrfValue = cookieValue(lastHeaderStartingWith(logoutLoginResponse, "XSRF-TOKEN="), "XSRF-TOKEN");

		HttpResponse<String> logoutResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/logout"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + logoutSessionId + "; XSRF-TOKEN=" + logoutXsrfValue)
						.header("X-XSRF-TOKEN", logoutXsrfValue)
						.POST(HttpRequest.BodyPublishers.noBody())
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(logoutResponse.statusCode()).isEqualTo(204);
		String clearedSessionHeader = lastHeaderStartingWith(logoutResponse, "JSESSIONID=");
		assertThat(clearedSessionHeader).contains("Max-Age=0").contains("HttpOnly").contains("Secure");
		assertThat(clearedSessionHeader.toLowerCase()).contains("samesite=lax");
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private String lastHeaderStartingWith(HttpResponse<?> response, String prefix) {
		List<String> cookies = response.headers().allValues(HttpHeaders.SET_COOKIE);
		return cookies.stream()
				.filter(header -> header.startsWith(prefix))
				.reduce((first, second) -> second)
				.orElseThrow(() -> new AssertionError("Cabeçalho Set-Cookie com prefixo " + prefix + " não encontrado: " + cookies));
	}

	private String cookieValue(String setCookieHeader, String name) {
		String prefix = name + "=";
		int start = setCookieHeader.indexOf(prefix);
		int valueStart = start + prefix.length();
		int end = setCookieHeader.indexOf(';', valueStart);
		return end >= 0 ? setCookieHeader.substring(valueStart, end) : setCookieHeader.substring(valueStart);
	}
}
