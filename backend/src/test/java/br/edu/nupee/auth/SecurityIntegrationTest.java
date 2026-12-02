package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
		"nupee.security.cors-allowed-origins=https://app.nupee.edu.br"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityIntegrationTest {

	private static final String ADMIN_EMAIL = "seguranca@nupee.edu.br";
	private static final String ADMIN_PASSWORD = "senhafortenupee";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private TeamMemberRepository teamMemberRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private AdminUser seededAdmin;

	@BeforeEach
	void setUp() {
		teamMemberRepository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
		seededAdmin = adminUserRepository.saveAndFlush(new AdminUser(
				"Admin Segurança",
				ADMIN_EMAIL,
				passwordEncoder.encode(ADMIN_PASSWORD),
				true));
	}

	@AfterEach
	void tearDown() {
		teamMemberRepository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
	}

	@Test
	void shouldAllowPublicEndpointsRejectUnauthenticatedAndNotCreateSessionInRequestCache() throws Exception {
		mockMvc.perform(get("/api/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));

		mockMvc.perform(get("/api/public/institutional"))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/public/team"))
				.andExpect(status().isOk());

		for (String protectedGetPath : List.of("/api/auth/me", "/api/admin/institutional", "/api/admin/team")) {
			MvcResult unauthGet = mockMvc.perform(get(protectedGetPath)
							.accept(MediaType.TEXT_HTML))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.timestamp").isNotEmpty())
					.andExpect(jsonPath("$.status").value(401))
					.andExpect(jsonPath("$.message").value("Autenticação necessária."))
					.andExpect(jsonPath("$.fieldErrors").isArray())
					.andReturn();

			assertThat(unauthGet.getRequest().getSession(false)).isNull();
			assertThat(unauthGet.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
					.noneMatch(header -> header.startsWith("JSESSIONID="));
		}

		String xsrfToken = fetchCsrfToken(null);
		mockMvc.perform(post("/api/admin/team")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void shouldProtectPhotoUploadAndDeleteEndpointsWithAuthenticationAndCsrf() throws Exception {
		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Docente Foto", TeamMemberCategory.FACULTY, false, true, 1));
		MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[] {1, 2, 3});

		String anonymousXsrf = fetchCsrfToken(null);

		mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(file)
						.cookie(new Cookie("XSRF-TOKEN", anonymousXsrf))
						.header("X-XSRF-TOKEN", anonymousXsrf))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));

		mockMvc.perform(delete("/api/admin/team/{id}/photo", member.getId())
						.cookie(new Cookie("XSRF-TOKEN", anonymousXsrf))
						.header("X-XSRF-TOKEN", anonymousXsrf))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));

		AuthenticatedSession authSession = performLogin(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(file)
						.session(authSession.session()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));

		mockMvc.perform(delete("/api/admin/team/{id}/photo", member.getId())
						.session(authSession.session())
						.cookie(new Cookie("XSRF-TOKEN", authSession.xsrfToken()))
						.header("X-XSRF-TOKEN", "token-invalido"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void shouldRequireCsrfAndRotateBothSessionIdAndCsrfTokenAcrossLoginAndProtectedCalls() throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isNoContent())
				.andReturn();

		String initialSetCookie = lastXsrfSetCookieHeader(csrfResult.getResponse());
		Cookie initialXsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		assertThat(initialXsrfCookie).isNotNull();
		assertThat(initialXsrfCookie.isHttpOnly()).isFalse();
		assertThat(initialXsrfCookie.getAttribute("SameSite")).isEqualTo("Lax");
		assertThat(initialSetCookie.toLowerCase()).doesNotContain("httponly");
		String initialXsrfToken = extractCookieValue(initialSetCookie, "XSRF-TOKEN");
		assertThat(initialXsrfToken).isNotBlank();

		// Login sem CSRF deve ser bloqueado com 403
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.message").isNotEmpty());

		MockHttpSession preAuthSession = new MockHttpSession();
		String initialSessionId = preAuthSession.getId();

		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.session(preAuthSession)
						.with(req -> {
							req.setRequestedSessionId(initialSessionId);
							req.setRequestedSessionIdFromCookie(true);
							req.setRequestedSessionIdValid(true);
							return req;
						})
						.cookie(
								new Cookie("JSESSIONID", initialSessionId),
								new Cookie("XSRF-TOKEN", initialXsrfToken))
						.header("X-XSRF-TOKEN", initialXsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "  SEGURANCA@NUPEE.EDU.BR ", "password": "%s"}
								""".formatted(ADMIN_PASSWORD)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(String.valueOf(seededAdmin.getId())))
				.andExpect(jsonPath("$.name").value("Admin Segurança"))
				.andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andExpect(content().string(not(containsString("$2"))))
				.andReturn();

		MockHttpSession authenticatedSession = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(authenticatedSession).isNotNull();
		assertThat(authenticatedSession.getId()).isNotEqualTo(initialSessionId);

		String rotatedSetCookie = lastXsrfSetCookieHeader(loginResult.getResponse());
		String rotatedXsrfToken = extractCookieValue(rotatedSetCookie, "XSRF-TOKEN");
		assertThat(rotatedXsrfToken).isNotBlank().isNotEqualTo(initialXsrfToken);

		// Após a rotação do cookie no login, o cabeçalho CSRF antigo ou ausente deve ser rejeitado com 403
		mockMvc.perform(post("/api/admin/team")
						.session(authenticatedSession)
						.cookie(new Cookie("XSRF-TOKEN", rotatedXsrfToken))
						.header("X-XSRF-TOKEN", initialXsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Docente CSRF Antigo",
								  "roleTitle": "Pesquisador",
								  "category": "FACULTY",
								  "coordinator": false,
								  "active": true
								}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));

		mockMvc.perform(post("/api/admin/team")
						.session(authenticatedSession)
						.cookie(new Cookie("XSRF-TOKEN", rotatedXsrfToken))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Docente Sem CSRF",
								  "roleTitle": "Pesquisador",
								  "category": "FACULTY",
								  "coordinator": false,
								  "active": true
								}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));

		mockMvc.perform(get("/api/auth/me")
						.session(authenticatedSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(String.valueOf(seededAdmin.getId())))
				.andExpect(jsonPath("$.name").value("Admin Segurança"))
				.andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		String createdMemberJson = mockMvc.perform(post("/api/admin/team")
						.session(authenticatedSession)
						.cookie(new Cookie("XSRF-TOKEN", rotatedXsrfToken))
						.header("X-XSRF-TOKEN", rotatedXsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Docente Protegido",
								  "roleTitle": "Pesquisador",
								  "category": "FACULTY",
								  "coordinator": false,
								  "active": true
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Docente Protegido"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		String createdId = JsonPath.read(createdMemberJson, "$.id");
		assertThat(createdId).isNotBlank();

		mockMvc.perform(get("/api/admin/institutional")
						.session(authenticatedSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").isNotEmpty());

		mockMvc.perform(patch("/api/admin/team/{id}/status", createdId)
						.session(authenticatedSession)
						.cookie(new Cookie("XSRF-TOKEN", rotatedXsrfToken))
						.header("X-XSRF-TOKEN", rotatedXsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"active\": false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));
	}

	@Test
	void shouldEnforce72Utf8ByteLimitAndReturnIdentical401ForInvalidCredentials() throws Exception {
		String exact72Bytes = "p".repeat(72);
		adminUserRepository.saveAndFlush(new AdminUser(
				"Admin 72 Bytes",
				"limite72@nupee.edu.br",
				passwordEncoder.encode(exact72Bytes),
				true));

		String xsrfToken = fetchCsrfToken(null);

		// Exatamente 72 bytes deve autenticar normalmente
		mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "limite72@nupee.edu.br", "password": "%s"}
								""".formatted(exact72Bytes)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("limite72@nupee.edu.br"));

		// 73 bytes (mesmo prefixo válido de 72 bytes) NÃO deve sofrer truncamento silencioso
		String over72Body = mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "limite72@nupee.edu.br", "password": "%s"}
								""".formatted(exact72Bytes + "x")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Credenciais inválidas."))
				.andReturn()
				.getResponse()
				.getContentAsString();

		// Multibyte UTF-8 acima de 72 bytes mesmo com menos de 72 caracteres
		mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "limite72@nupee.edu.br", "password": "%s"}
								""".formatted("😀".repeat(19))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Credenciais inválidas."));

		String wrongPasswordBody = mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "senha-incorreta"}
								""".formatted(ADMIN_EMAIL)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Credenciais inválidas."))
				.andExpect(content().string(not(containsString("$2"))))
				.andReturn()
				.getResponse()
				.getContentAsString();

		String nonexistentEmailBody = mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "naoexiste@nupee.edu.br", "password": "senha-incorreta"}
								"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Credenciais inválidas."))
				.andReturn()
				.getResponse()
				.getContentAsString();

		assertThat((String) JsonPath.read(wrongPasswordBody, "$.message"))
				.isEqualTo(JsonPath.read(nonexistentEmailBody, "$.message"))
				.isEqualTo(JsonPath.read(over72Body, "$.message"));
	}

	@Test
	void shouldRequireCsrfInvalidateSessionAndAllowFreshCsrfAndReloginAfterLogout() throws Exception {
		AuthenticatedSession authSession = performLogin(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(post("/api/auth/logout")
						.session(authSession.session()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));

		MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
						.session(authSession.session())
						.cookie(new Cookie("XSRF-TOKEN", authSession.xsrfToken()))
						.header("X-XSRF-TOKEN", authSession.xsrfToken()))
				.andExpect(status().isNoContent())
				.andReturn();

		assertThat(authSession.session().isInvalid()).isTrue();
		List<String> setCookies = logoutResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
		assertThat(setCookies).anySatisfy(header -> assertThat(header)
				.startsWith("JSESSIONID=")
				.contains("Max-Age=0")
				.contains("HttpOnly")
				.contains("Secure")
				.contains("SameSite=Lax"));
		assertThat(setCookies).anySatisfy(header -> assertThat(header)
				.startsWith("XSRF-TOKEN=")
				.contains("Max-Age=0"));

		mockMvc.perform(get("/api/auth/me")
						.session(authSession.session()))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));

		mockMvc.perform(get("/api/admin/team")
						.session(authSession.session()))
				.andExpect(status().isUnauthorized());

		// Após logout, cliente consegue obter novo token CSRF e realizar novo login
		String freshXsrf = fetchCsrfToken(null);
		mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", freshXsrf))
						.header("X-XSRF-TOKEN", freshXsrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(ADMIN_EMAIL));
	}

	@Test
	void shouldInvalidateSessionAndClearBothSessionAndCsrfCookiesWhenAdminIsDeactivatedMidSession() throws Exception {
		AuthenticatedSession authSession = performLogin(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(get("/api/auth/me")
						.session(authSession.session()))
				.andExpect(status().isOk());

		seededAdmin.setActive(false);
		adminUserRepository.saveAndFlush(seededAdmin);

		MvcResult blockedResult = mockMvc.perform(get("/api/auth/me")
						.session(authSession.session()))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Autenticação necessária."))
				.andReturn();

		assertThat(authSession.session().isInvalid()).isTrue();
		List<String> blockedCookies = blockedResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
		assertThat(blockedCookies)
				.anySatisfy(header -> assertThat(header)
						.startsWith("JSESSIONID=")
						.contains("Max-Age=0")
						.contains("HttpOnly")
						.contains("Secure")
						.contains("SameSite=Lax"));
		assertThat(blockedCookies)
				.anySatisfy(header -> assertThat(header)
						.startsWith("XSRF-TOKEN=")
						.contains("Max-Age=0"));

		// Mesmo após reativar a conta, a sessão antiga já invalidada permanece recusada
		seededAdmin.setActive(true);
		adminUserRepository.saveAndFlush(seededAdmin);

		mockMvc.perform(get("/api/admin/institutional")
						.session(authSession.session()))
				.andExpect(status().isUnauthorized());

		// E conta inativa também falha em novo login
		seededAdmin.setActive(false);
		adminUserRepository.saveAndFlush(seededAdmin);

		String xsrfToken = fetchCsrfToken(null);
		mockMvc.perform(post("/api/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Credenciais inválidas."));
	}

	@Test
	void shouldAllowConfiguredCorsOriginWithCredentialsAndRejectUnauthorizedOriginsOnPreflightAndRequests()
			throws Exception {
		mockMvc.perform(options("/api/auth/login")
						.header(HttpHeaders.ORIGIN, "https://app.nupee.edu.br")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type,X-XSRF-TOKEN"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.nupee.edu.br"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

		mockMvc.perform(options("/api/auth/login")
						.header(HttpHeaders.ORIGIN, "https://atacante.example.com")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

		mockMvc.perform(get("/api/public/institutional")
						.header(HttpHeaders.ORIGIN, "https://atacante.example.com"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

		String xsrfToken = fetchCsrfToken(null);
		mockMvc.perform(post("/api/auth/login")
						.header(HttpHeaders.ORIGIN, "https://atacante.example.com")
						.cookie(new Cookie("XSRF-TOKEN", xsrfToken))
						.header("X-XSRF-TOKEN", xsrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	private String fetchCsrfToken(MockHttpSession session) throws Exception {
		var request = get("/api/auth/csrf");
		if (session != null) {
			request.session(session);
		}
		MvcResult result = mockMvc.perform(request)
				.andExpect(status().isNoContent())
				.andReturn();
		return extractCookieValue(lastXsrfSetCookieHeader(result.getResponse()), "XSRF-TOKEN");
	}

	private AuthenticatedSession performLogin(String email, String password) throws Exception {
		MockHttpSession session = new MockHttpSession();
		String initialXsrf = fetchCsrfToken(session);

		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.session(session)
						.cookie(new Cookie("XSRF-TOKEN", initialXsrf))
						.header("X-XSRF-TOKEN", initialXsrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "%s", "password": "%s"}
								""".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn();

		MockHttpSession activeSession = (MockHttpSession) loginResult.getRequest().getSession(false);
		String rotatedXsrf = extractCookieValue(lastXsrfSetCookieHeader(loginResult.getResponse()), "XSRF-TOKEN");
		return new AuthenticatedSession(activeSession, rotatedXsrf);
	}

	private String lastXsrfSetCookieHeader(MockHttpServletResponse response) {
		return response.getHeaders(HttpHeaders.SET_COOKIE).stream()
				.filter(header -> header.startsWith("XSRF-TOKEN="))
				.reduce((first, second) -> second)
				.orElseThrow(() -> new AssertionError("Cabeçalho Set-Cookie para XSRF-TOKEN não encontrado."));
	}

	private String extractCookieValue(String setCookieHeader, String cookieName) {
		String prefix = cookieName + "=";
		int start = setCookieHeader.indexOf(prefix);
		if (start < 0) {
			throw new AssertionError("Cookie " + cookieName + " ausente em: " + setCookieHeader);
		}
		int valueStart = start + prefix.length();
		int end = setCookieHeader.indexOf(';', valueStart);
		return end >= 0 ? setCookieHeader.substring(valueStart, end) : setCookieHeader.substring(valueStart);
	}

	private record AuthenticatedSession(MockHttpSession session, String xsrfToken) {
	}
}
