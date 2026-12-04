package br.edu.nupee.auth;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import com.jayway.jsonpath.JsonPath;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {
			"nupee.security.cookie-secure=false",
			"server.servlet.session.cookie.secure=false"
		})
@Import(TestcontainersConfiguration.class)
class AdminPermissionsRegressionIntegrationTest {

	private static final String ADMIN_EMAIL = "permissions-admin@nupee.edu.br";
	private static final String ADMIN_PASSWORD = "SenhaSeguraPermissions123!";

	@TempDir
	static Path tempUploadsDir;

	@DynamicPropertySource
	static void configureStorage(DynamicPropertyRegistry registry) {
		registry.add("nupee.storage.photos.team-dir", () -> tempUploadsDir.toString());
	}

	@LocalServerPort
	private int port;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private TeamMemberRepository teamMemberRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private final HttpClient rawHttpClient = HttpClient.newHttpClient();
	private AdminUser adminUser;
	private TeamMember coordinator;
	private TeamMember researcher;

	@BeforeEach
	void setUp() throws IOException {
		cleanUpState();
		adminUser = adminUserRepository.saveAndFlush(new AdminUser(
				"Admin Permissões",
				ADMIN_EMAIL,
				passwordEncoder.encode(ADMIN_PASSWORD),
				true));

		TeamMember first = new TeamMember("Profa. Dra. Ana Costa", TeamMemberCategory.FACULTY, true, true, 0);
		first.setRole("Coordenadora");
		first.setBio("Coordenação do núcleo.");
		first.setLattesUrl("https://lattes.cnpq.br/1111111111111111");
		coordinator = teamMemberRepository.saveAndFlush(first);

		TeamMember second = new TeamMember("Lucas Ferreira", TeamMemberCategory.STUDENT, false, true, 1);
		second.setRole("Bolsista");
		second.setBio("Pesquisa aplicada.");
		researcher = teamMemberRepository.saveAndFlush(second);
	}

	@AfterEach
	void tearDown() throws IOException {
		cleanUpState();
	}

	@Test
	void unauthenticatedRequestsToAdminEndpointsShouldReturn401WithoutMutatingState() throws Exception {
		StateSnapshot before = captureStateSnapshot();

		CookieManager anonymousCookies = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);
		HttpClient anonymousClient = HttpClient.newBuilder().cookieHandler(anonymousCookies).build();
		String anonymousXsrf = fetchCsrfToken(anonymousClient, anonymousCookies);

		List<EndpointRequest> matrix = adminRequestMatrix();
		for (EndpointRequest endpoint : matrix) {
			HttpRequest.Builder builder = HttpRequest.newBuilder(uri(endpoint.path()))
					.method(endpoint.method(), bodyPublisher(endpoint.body()))
					.header("X-XSRF-TOKEN", anonymousXsrf);
			if (endpoint.body() != null) {
				builder.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
			}

			HttpResponse<String> response = anonymousClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());

			assertErrorResponse(response, 401, endpoint.description());
			assertThat(response.headers().allValues(HttpHeaders.SET_COOKIE))
					.as("Nenhuma sessão deve ser criada em %s", endpoint.description())
					.noneMatch(header -> header.startsWith("JSESSIONID="));
		}

		assertStateUnchanged(before);
	}

	@Test
	void authenticatedRequestsWithoutOrWithInvalidCsrfShouldReturn403WithoutMutatingState() throws Exception {
		CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);
		HttpClient adminClient = HttpClient.newBuilder().cookieHandler(cookieManager).build();
		login(adminClient, cookieManager, ADMIN_EMAIL, ADMIN_PASSWORD);
		uploadValidMemberPhoto(adminClient, cookieManager, coordinator.getId());

		StateSnapshot before = captureStateSnapshot();

		List<EndpointRequest> mutableMatrix = List.of(
				updateTeamMemberRequest(coordinator.getId()),
				updateMemberStatusRequest(researcher.getId(), false),
				reorderTeamRequest(researcher.getId(), coordinator.getId()),
				updateInstitutionalRequest());

		for (EndpointRequest endpoint : mutableMatrix) {
			HttpResponse<String> missingHeaderResponse = sendJsonWithCookieJar(
					adminClient, endpoint.method(), endpoint.path(), endpoint.body(), null);
			assertErrorResponse(missingHeaderResponse, 403, endpoint.description() + " (CSRF ausente)");

			HttpResponse<String> invalidHeaderResponse = sendJsonWithCookieJar(
					adminClient, endpoint.method(), endpoint.path(), endpoint.body(), "csrf-invalido-" + UUID.randomUUID());
			assertErrorResponse(invalidHeaderResponse, 403, endpoint.description() + " (CSRF inválido)");
		}

		assertStateUnchanged(before);
	}

	@Test
	void deactivatedAdminWithActiveSessionShouldBeRejectedAndSessionInvalidatedEvenAfterReactivation()
			throws Exception {
		CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);
		HttpClient adminClient = HttpClient.newBuilder().cookieHandler(cookieManager).build();
		login(adminClient, cookieManager, ADMIN_EMAIL, ADMIN_PASSWORD);
		uploadValidMemberPhoto(adminClient, cookieManager, coordinator.getId());

		String activeSessionCookie = requireCookieValue(cookieManager, "JSESSIONID");
		String activeXsrfToken = requireCookieValue(cookieManager, "XSRF-TOKEN");
		StateSnapshot before = captureStateSnapshot();

		adminUser.setActive(false);
		adminUser = adminUserRepository.saveAndFlush(adminUser);

		EndpointRequest updateMember = updateTeamMemberRequest(coordinator.getId());
		HttpResponse<String> firstRejected = sendJsonWithCookieJar(
				adminClient, updateMember.method(), updateMember.path(), updateMember.body(), activeXsrfToken);

		assertErrorResponse(firstRejected, 401, "PUT /api/admin/team/{id} após desativação");
		assertCookiesCleared(firstRejected, cookieManager);

		for (EndpointRequest endpoint : List.of(
				updateMember,
				updateMemberStatusRequest(researcher.getId(), false),
				reorderTeamRequest(researcher.getId(), coordinator.getId()),
				updateInstitutionalRequest())) {
			HttpResponse<String> replayRejected = sendRawJsonWithSessionCookies(
					endpoint.method(),
					endpoint.path(),
					endpoint.body(),
					activeSessionCookie,
					activeXsrfToken);
			assertErrorResponse(replayRejected, 401, "Replay com sessão desativada em " + endpoint.description());
		}

		MultipartPayload replacementPhoto = buildMultipartPayload("file", "blocked-photo.png", "image/png", createPngBytes(32, 32));
		HttpResponse<String> multipartRejected = rawHttpClient.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + coordinator.getId() + "/photo"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + activeSessionCookie + "; XSRF-TOKEN=" + activeXsrfToken)
						.header("X-XSRF-TOKEN", activeXsrfToken)
						.header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + replacementPhoto.boundary())
						.POST(HttpRequest.BodyPublishers.ofByteArray(replacementPhoto.body()))
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertErrorResponse(multipartRejected, 401, "POST /api/admin/team/{id}/photo com sessão desativada");

		adminUser.setActive(true);
		adminUser = adminUserRepository.saveAndFlush(adminUser);

		for (EndpointRequest endpoint : List.of(
				new EndpointRequest("GET", "/api/admin/team/" + coordinator.getId(), null, "GET /api/admin/team/{id}"),
				new EndpointRequest("GET", "/api/admin/institutional", null, "GET /api/admin/institutional"),
				updateMember,
				updateInstitutionalRequest())) {
			HttpResponse<String> afterReactivationReplay = sendRawJsonWithSessionCookies(
					endpoint.method(),
					endpoint.path(),
					endpoint.body(),
					activeSessionCookie,
					activeXsrfToken);
			assertErrorResponse(
					afterReactivationReplay,
					401,
					"Replay da sessão antiga após reativação em " + endpoint.description());

			HttpResponse<String> cookieJarAfterReactivation = sendJsonWithCookieJar(
					adminClient, endpoint.method(), endpoint.path(), endpoint.body(), activeXsrfToken);
			assertThat(cookieJarAfterReactivation.statusCode())
					.as("Cliente sem cookies válidos após logout forçado não deve acessar %s", endpoint.description())
					.isIn(401, 403);
		}

		assertStateUnchanged(before);

		login(adminClient, cookieManager, ADMIN_EMAIL, ADMIN_PASSWORD);
		String renewedSessionCookie = requireCookieValue(cookieManager, "JSESSIONID");
		assertThat(renewedSessionCookie).isNotEqualTo(activeSessionCookie);

		HttpResponse<String> freshLoginAccess = adminClient.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + coordinator.getId())).GET().build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(freshLoginAccess.statusCode()).isEqualTo(200);
	}

	private List<EndpointRequest> adminRequestMatrix() {
		return List.of(
				new EndpointRequest("GET", "/api/admin/team/" + coordinator.getId(), null, "GET /api/admin/team/{id}"),
				updateTeamMemberRequest(coordinator.getId()),
				updateMemberStatusRequest(researcher.getId(), false),
				reorderTeamRequest(researcher.getId(), coordinator.getId()),
				updateInstitutionalRequest());
	}

	private EndpointRequest updateTeamMemberRequest(Long id) {
		return new EndpointRequest(
				"PUT",
				"/api/admin/team/" + id,
				"""
						{
						  "name": "Nome Alterado Indevidamente",
						  "category": "FACULTY",
						  "isCoordinator": false,
						  "role": "Cargo Alterado",
						  "bio": "Biografia alterada.",
						  "lattesUrl": "https://lattes.cnpq.br/9999999999999999",
						  "active": false,
						  "displayOrder": 9
						}
						""",
				"PUT /api/admin/team/{id}");
	}

	private EndpointRequest updateMemberStatusRequest(Long id, boolean active) {
		return new EndpointRequest(
				"PATCH",
				"/api/admin/team/" + id + "/status",
				"{\"active\": " + active + "}",
				"PATCH /api/admin/team/{id}/status");
	}

	private EndpointRequest reorderTeamRequest(Long firstId, Long secondId) {
		return new EndpointRequest(
				"PATCH",
				"/api/admin/team/reorder",
				"""
						{
						  "items": [
						    { "id": %d, "displayOrder": 0 },
						    { "id": %d, "displayOrder": 1 }
						  ]
						}
						""".formatted(firstId, secondId),
				"PATCH /api/admin/team/reorder");
	}

	private EndpointRequest updateInstitutionalRequest() {
		return new EndpointRequest(
				"PUT",
				"/api/admin/institutional",
				"""
						{
						  "heroEyebrow": "Alterado sem autorização",
						  "heroDescription": "Descrição alterada indevidamente.",
						  "quoteText": "Citação alterada.",
						  "quoteAuthor": "Autor alterado",
						  "aboutSummary": "Resumo alterado.",
						  "partner": {
						    "name": "Parceiro Alterado",
						    "description": "Descrição parceria alterada.",
						    "url": "https://parceiro-alterado.edu.br"
						  },
						  "teachingDescription": "Ensino alterado.",
						  "researchDescription": "Pesquisa alterada.",
						  "extensionDescription": "Extensão alterada.",
						  "mission": "Missão alterada.",
						  "vision": "Visão alterada.",
						  "values": "Valores alterados.",
						  "objectives": "Objetivos alterados.",
						  "footerSummary": "Rodapé alterado.",
						  "contact": {
						    "email": "alterado@nupee.edu.br",
						    "instagramHandle": "@alterado",
						    "instagramUrl": "https://instagram.com/alterado"
						  }
						}
						""",
				"PUT /api/admin/institutional");
	}

	private String fetchCsrfToken(HttpClient client, CookieManager cookieManager) throws Exception {
		HttpResponse<String> csrfResponse = client.send(
				HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(csrfResponse.statusCode()).isEqualTo(204);
		assertThat(csrfResponse.headers().allValues(HttpHeaders.SET_COOKIE))
				.noneMatch(header -> header.startsWith("JSESSIONID="));
		return requireCookieValue(cookieManager, "XSRF-TOKEN");
	}

	private void login(HttpClient client, CookieManager cookieManager, String email, String password) throws Exception {
		String initialXsrf = fetchCsrfToken(client, cookieManager);

		HttpResponse<String> loginResponse = client.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header("X-XSRF-TOKEN", initialXsrf)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "%s", "password": "%s"}
								""".formatted(email, password)))
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(loginResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(loginResponse.body(), "$.email")).isEqualTo(email);
		assertThat(JsonPath.<String>read(loginResponse.body(), "$.id")).isNotBlank();
	}

	private void uploadValidMemberPhoto(HttpClient client, CookieManager cookieManager, Long memberId)
			throws Exception {
		String xsrfToken = requireCookieValue(cookieManager, "XSRF-TOKEN");
		MultipartPayload payload = buildMultipartPayload(
				"file",
				"initial-photo.png",
				"image/png",
				createPngBytes(48, 48));
		HttpResponse<String> uploadResponse = client.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header("X-XSRF-TOKEN", xsrfToken)
						.header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + payload.boundary())
						.POST(HttpRequest.BodyPublishers.ofByteArray(payload.body()))
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(uploadResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(uploadResponse.body(), "$.photoUrl"))
				.startsWith("/api/public/media/team/");
	}

	private HttpResponse<String> sendJsonWithCookieJar(
			HttpClient client,
			String method,
			String path,
			String body,
			String xsrfHeader) throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
				.method(method, bodyPublisher(body));
		if (body != null) {
			builder.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
		}
		if (xsrfHeader != null) {
			builder.header("X-XSRF-TOKEN", xsrfHeader);
		}
		return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> sendRawJsonWithSessionCookies(
			String method,
			String path,
			String body,
			String jsessionId,
			String xsrfToken) throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
				.method(method, bodyPublisher(body))
				.header(HttpHeaders.COOKIE, "JSESSIONID=" + jsessionId + "; XSRF-TOKEN=" + xsrfToken)
				.header("X-XSRF-TOKEN", xsrfToken);
		if (body != null) {
			builder.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
		}
		return rawHttpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpRequest.BodyPublisher bodyPublisher(String body) {
		return body == null
				? HttpRequest.BodyPublishers.noBody()
				: HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
	}

	private void assertErrorResponse(HttpResponse<String> response, int expectedStatus, String scenario) {
		assertThat(response.statusCode()).as(scenario).isEqualTo(expectedStatus);
		assertThat(JsonPath.<Integer>read(response.body(), "$.status"))
				.as("Corpo status em %s", scenario)
				.isEqualTo(expectedStatus);
		assertThat(JsonPath.<String>read(response.body(), "$.message"))
				.as("Mensagem de erro em %s", scenario)
				.isNotBlank();
	}

	private void assertCookiesCleared(HttpResponse<?> response, CookieManager cookieManager) {
		List<String> setCookies = response.headers().allValues(HttpHeaders.SET_COOKIE);
		assertThat(setCookies)
				.anySatisfy(header -> {
					assertThat(header).startsWith("JSESSIONID=;");
					assertThat(header).contains("Max-Age=0");
				})
				.anySatisfy(header -> {
					assertThat(header).startsWith("XSRF-TOKEN=;");
					assertThat(header).satisfiesAnyOf(
							value -> assertThat(value).contains("Max-Age=0"),
							value -> assertThat(value).contains("Expires=Thu, 01 Jan 1970"));
				});
		assertThat(cookieManager.getCookieStore().getCookies())
				.extracting(HttpCookie::getName)
				.doesNotContain("JSESSIONID", "XSRF-TOKEN");
	}

	private String requireCookieValue(CookieManager cookieManager, String cookieName) {
		return cookieManager.getCookieStore().getCookies().stream()
				.filter(cookie -> cookieName.equals(cookie.getName()) && !cookie.getValue().isBlank())
				.map(HttpCookie::getValue)
				.reduce((first, second) -> second)
				.orElseThrow(() -> new AssertionError("Cookie obrigatório não encontrado: " + cookieName));
	}

	private StateSnapshot captureStateSnapshot() throws IOException {
		List<Map<String, Object>> teamRows = jdbcTemplate.queryForList("SELECT * FROM team_members ORDER BY id");
		List<Map<String, Object>> institutionalRows = jdbcTemplate.queryForList(
				"SELECT * FROM institutional_info ORDER BY id");
		Map<String, byte[]> storedFiles = new LinkedHashMap<>();
		if (Files.exists(tempUploadsDir)) {
			try (Stream<Path> walk = Files.walk(tempUploadsDir)) {
				for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
					storedFiles.put(tempUploadsDir.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
				}
			}
		}
		return new StateSnapshot(teamRows, institutionalRows, storedFiles);
	}

	private void assertStateUnchanged(StateSnapshot before) throws IOException {
		StateSnapshot after = captureStateSnapshot();
		assertThat(after.teamRows()).isEqualTo(before.teamRows());
		assertThat(after.institutionalRows()).isEqualTo(before.institutionalRows());
		assertThat(after.storedFiles().keySet()).isEqualTo(before.storedFiles().keySet());
		for (String path : before.storedFiles().keySet()) {
			assertThat(after.storedFiles().get(path))
					.as("Conteúdo de arquivo alterado: %s", path)
					.isEqualTo(before.storedFiles().get(path));
		}
	}

	private byte[] createPngBytes(int width, int height) throws IOException {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				image.setRGB(x, y, new Color((x * 7) % 255, (y * 11) % 255, 120).getRGB());
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}

	private MultipartPayload buildMultipartPayload(
			String fieldName,
			String filename,
			String contentType,
			byte[] fileBytes) throws IOException {
		String boundary = "----NupeePermissionsBoundary" + UUID.randomUUID().toString().replace("-", "");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		String header = "--" + boundary + "\r\n"
				+ "Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + filename + "\"\r\n"
				+ "Content-Type: " + contentType + "\r\n\r\n";
		out.write(header.getBytes(StandardCharsets.UTF_8));
		out.write(fileBytes);
		out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return new MultipartPayload(boundary, out.toByteArray());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private void cleanUpState() throws IOException {
		teamMemberRepository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
		if (Files.exists(tempUploadsDir)) {
			try (Stream<Path> paths = Files.walk(tempUploadsDir)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
					if (!path.equals(tempUploadsDir)) {
						Files.deleteIfExists(path);
					}
				}
			}
		}
	}

	private record EndpointRequest(String method, String path, String body, String description) {
	}

	private record MultipartPayload(String boundary, byte[] body) {
	}

	private record StateSnapshot(
			List<Map<String, Object>> teamRows,
			List<Map<String, Object>> institutionalRows,
			Map<String, byte[]> storedFiles) {
	}
}
