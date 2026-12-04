package br.edu.nupee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserRepository;
import br.edu.nupee.media.LocalPhotoStorageService;
import br.edu.nupee.team.TeamMember;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {
			"nupee.security.cookie-secure=false",
			"server.servlet.session.cookie.secure=false"
		})
@Import(TestcontainersConfiguration.class)
class AdminWorkflowEndToEndIntegrationTest {

	private static final String ADMIN_EMAIL = "e2e-admin@nupee.edu.br";
	private static final String ADMIN_PASSWORD = "SenhaFluxoCompleto123!";
	private static final String MEDIA_PREFIX = "/api/public/media/team/";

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

	@MockitoSpyBean
	private LocalPhotoStorageService photoStorageService;

	private final HttpClient rawHttpClient = HttpClient.newHttpClient();
	private Map<String, Object> institutionalBaseline;

	@BeforeEach
	void setUp() throws IOException {
		institutionalBaseline = jdbcTemplate.queryForMap("SELECT * FROM institutional_info WHERE id = 1");
		cleanUpTeamAndUploads();
		adminUserRepository.saveAndFlush(new AdminUser(
				"Admin Fluxo E2E",
				ADMIN_EMAIL,
				passwordEncoder.encode(ADMIN_PASSWORD),
				true));
	}

	@AfterEach
	void tearDown() throws IOException {
		reset(photoStorageService);
		cleanUpTeamAndUploads();
		restoreInstitutionalBaseline();
	}

	@Test
	void completeAdministrativeFlowShouldPersistThroughApiDatabaseStorageAndPublicEndpointsAndEndOnLogout()
			throws Exception {
		CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);
		HttpClient client = HttpClient.newBuilder().cookieHandler(cookieManager).build();

		// 1. Login administrativo com sessão e CSRF reais
		String anonymousXsrf = fetchCsrfToken(client, cookieManager);
		HttpResponse<String> loginResponse = client.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header("X-XSRF-TOKEN", anonymousXsrf)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(loginResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(loginResponse.body(), "$.email")).isEqualTo(ADMIN_EMAIL);

		String activeSessionCookie = requireCookieValue(cookieManager, "JSESSIONID");
		String activeXsrf = requireCookieValue(cookieManager, "XSRF-TOKEN");
		assertThat(activeXsrf).isNotEqualTo(anonymousXsrf);

		// 2. Consulta dos dados institucionais
		HttpResponse<String> initialInstResponse = client.send(
				HttpRequest.newBuilder(uri("/api/admin/institutional")).GET().build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(initialInstResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(initialInstResponse.body(), "$.heroEyebrow")).isNotBlank();

		// 3. Atualização dos dados institucionais
		HttpResponse<String> updatedInstResponse = sendJson(
				client,
				cookieManager,
				"PUT",
				"/api/admin/institutional",
				"""
						{
						  "heroEyebrow": "NUPEE • Fluxo E2E Atualizado",
						  "heroDescription": "Descrição institucional atualizada no fluxo ponta a ponta.",
						  "quoteText": "Pesquisa aplicada com rigor metodológico.",
						  "quoteAuthor": "Equipe NUPEE",
						  "aboutSummary": "Resumo atualizado sobre o núcleo de pesquisa.",
						  "partner": {
						    "name": "Faculdade Parceira E2E",
						    "description": "Cooperação científica e tecnológica.",
						    "url": "https://parceira-e2e.edu.br"
						  },
						  "teachingDescription": "Ensino atualizado E2E.",
						  "researchDescription": "Pesquisa atualizada E2E.",
						  "extensionDescription": "Extensão atualizada E2E.",
						  "mission": "Missão E2E.",
						  "vision": "Visão E2E.",
						  "values": "Ética, rigor e colaboração.",
						  "objectives": "Consolidar evidências em endodontia.",
						  "footerSummary": "Rodapé E2E.",
						  "contact": {
						    "email": "e2e@nupee.edu.br",
						    "instagramHandle": "@nupee.e2e",
						    "instagramUrl": "https://instagram.com/nupee.e2e"
						  }
						}
						""");
		assertThat(updatedInstResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(updatedInstResponse.body(), "$.heroEyebrow"))
				.isEqualTo("NUPEE • Fluxo E2E Atualizado");
		assertThat(jdbcTemplate.queryForObject(
				"SELECT hero_eyebrow FROM institutional_info WHERE id = 1", String.class))
				.isEqualTo("NUPEE • Fluxo E2E Atualizado");

		// 4. Criação de integrantes (principal + secundário para validar reordenação)
		HttpResponse<String> createFirstResponse = sendJson(
				client,
				cookieManager,
				"POST",
				"/api/admin/team",
				"""
						{
						  "name": "Profa. Dra. Helena Ribeiro",
						  "category": "FACULTY",
						  "isCoordinator": false,
						  "role": "Pesquisadora Associada",
						  "bio": "Linha de pesquisa em instrumentação mecanizada.",
						  "lattesUrl": "https://lattes.cnpq.br/1234567890123456",
						  "active": true,
						  "displayOrder": 0
						}
						""");
		assertThat(createFirstResponse.statusCode()).isEqualTo(201);
		Long primaryId = Long.valueOf(JsonPath.read(createFirstResponse.body(), "$.id"));

		HttpResponse<String> createSecondResponse = sendJson(
				client,
				cookieManager,
				"POST",
				"/api/admin/team",
				"""
						{
						  "name": "Gabriel Almeida",
						  "category": "STUDENT",
						  "isCoordinator": false,
						  "role": "Iniciação Científica",
						  "bio": "Apoio experimental.",
						  "active": true,
						  "displayOrder": 1
						}
						""");
		assertThat(createSecondResponse.statusCode()).isEqualTo(201);
		Long secondaryId = Long.valueOf(JsonPath.read(createSecondResponse.body(), "$.id"));
		assertThat(teamMemberRepository.count()).isEqualTo(2);

		// 5. Upload de foto (PNG -> JPEG canônico)
		byte[] initialPng = createImageBytes("png", 160, 160, true, new Color(25, 110, 210, 220));
		HttpResponse<String> uploadFirstPhoto = sendPhotoUpload(
				client, cookieManager, primaryId, "foto1.png", "image/png", initialPng);
		assertThat(uploadFirstPhoto.statusCode()).isEqualTo(200);
		String firstPhotoUrl = JsonPath.read(uploadFirstPhoto.body(), "$.photoUrl");
		assertThat(firstPhotoUrl).startsWith(MEDIA_PREFIX).endsWith(".jpg");
		String firstFilename = extractFilename(firstPhotoUrl);
		byte[] firstStoredBytes = Files.readAllBytes(tempUploadsDir.resolve(firstFilename));
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().getPhotoFilename())
				.isEqualTo(firstFilename);

		// 6. Atualização dos dados do integrante via PUT, preservando a foto
		HttpResponse<String> updateMemberResponse = sendJson(
				client,
				cookieManager,
				"PUT",
				"/api/admin/team/" + primaryId,
				"""
						{
						  "name": "Profa. Dra. Helena Ribeiro Atualizada",
						  "category": "FACULTY",
						  "isCoordinator": false,
						  "role": "Pesquisadora Líder",
						  "bio": "Biografia atualizada via PUT preservando foto.",
						  "lattesUrl": "https://lattes.cnpq.br/6543210987654321",
						  "active": true,
						  "displayOrder": 0
						}
						""");
		assertThat(updateMemberResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(updateMemberResponse.body(), "$.name"))
				.isEqualTo("Profa. Dra. Helena Ribeiro Atualizada");
		assertThat(JsonPath.<String>read(updateMemberResponse.body(), "$.photoUrl")).isEqualTo(firstPhotoUrl);
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().getPhotoFilename())
				.isEqualTo(firstFilename);
		assertThat(Files.readAllBytes(tempUploadsDir.resolve(firstFilename))).isEqualTo(firstStoredBytes);

		// 7. Substituição da foto
		byte[] replacementJpeg = createImageBytes("jpg", 200, 200, false, new Color(210, 80, 30));
		HttpResponse<String> replacePhotoResponse = sendPhotoUpload(
				client, cookieManager, primaryId, "foto2.jpg", "image/jpeg", replacementJpeg);
		assertThat(replacePhotoResponse.statusCode()).isEqualTo(200);
		String secondPhotoUrl = JsonPath.read(replacePhotoResponse.body(), "$.photoUrl");
		String secondFilename = extractFilename(secondPhotoUrl);
		assertThat(secondFilename).isNotEqualTo(firstFilename);
		assertThat(Files.exists(tempUploadsDir.resolve(firstFilename))).isFalse();
		assertThat(Files.exists(tempUploadsDir.resolve(secondFilename))).isTrue();
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().getPhotoFilename())
				.isEqualTo(secondFilename);
		assertThat(sendRawGet(firstPhotoUrl).statusCode()).isEqualTo(404);

		// 8. Reordenação de integrantes
		HttpResponse<String> reorderResponse = sendJson(
				client,
				cookieManager,
				"PATCH",
				"/api/admin/team/reorder",
				"""
						{
						  "items": [
						    { "id": %d, "displayOrder": 0 },
						    { "id": %d, "displayOrder": 1 }
						  ]
						}
						""".formatted(secondaryId, primaryId));
		assertThat(reorderResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<List<String>>read(reorderResponse.body(), "$[*].id"))
				.containsExactly(String.valueOf(secondaryId), String.valueOf(primaryId));
		assertThat(teamMemberRepository.findById(secondaryId).orElseThrow().getDisplayOrder()).isEqualTo(0);
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().getDisplayOrder()).isEqualTo(1);

		// 9. Desativação e reativação
		HttpResponse<String> deactivateResponse = sendJson(
				client,
				cookieManager,
				"PATCH",
				"/api/admin/team/" + primaryId + "/status",
				"{\"active\": false}");
		assertThat(deactivateResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<Boolean>read(deactivateResponse.body(), "$.active")).isFalse();
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().isActive()).isFalse();

		HttpResponse<String> publicWhileInactive = sendRawGet("/api/public/team");
		assertThat(publicWhileInactive.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<List<String>>read(publicWhileInactive.body(), "$[*].id"))
				.containsExactly(String.valueOf(secondaryId));

		HttpResponse<String> reactivateResponse = sendJson(
				client,
				cookieManager,
				"PATCH",
				"/api/admin/team/" + primaryId + "/status",
				"{\"active\": true}");
		assertThat(reactivateResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<Boolean>read(reactivateResponse.body(), "$.active")).isTrue();
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().isActive()).isTrue();

		// 10. Consulta pública da equipe, foto e dados institucionais
		HttpResponse<String> publicTeam = sendRawGet("/api/public/team");
		assertThat(publicTeam.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<List<String>>read(publicTeam.body(), "$[*].id"))
				.containsExactly(String.valueOf(secondaryId), String.valueOf(primaryId));
		assertThat(JsonPath.<String>read(publicTeam.body(), "$[1].name"))
				.isEqualTo("Profa. Dra. Helena Ribeiro Atualizada");
		assertThat(JsonPath.<String>read(publicTeam.body(), "$[1].photoUrl")).isEqualTo(secondPhotoUrl);
		assertThat(JsonPath.<String>read(publicTeam.body(), "$[1].links.lattesUrl"))
				.isEqualTo("https://lattes.cnpq.br/6543210987654321");

		HttpResponse<byte[]> publicPhoto = rawHttpClient.send(
				HttpRequest.newBuilder(uri(secondPhotoUrl)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
		assertThat(publicPhoto.statusCode()).isEqualTo(200);
		assertThat(publicPhoto.headers().firstValue(HttpHeaders.CONTENT_TYPE))
				.contains(MediaType.IMAGE_JPEG_VALUE);
		assertThat(publicPhoto.body()[0] & 0xFF).isEqualTo(0xFF);
		assertThat(publicPhoto.body()[1] & 0xFF).isEqualTo(0xD8);

		HttpResponse<String> publicInst = sendRawGet("/api/public/institutional");
		assertThat(publicInst.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(publicInst.body(), "$.heroEyebrow"))
				.isEqualTo("NUPEE • Fluxo E2E Atualizado");
		assertThat(JsonPath.<String>read(publicInst.body(), "$.partner.name"))
				.isEqualTo("Faculdade Parceira E2E");
		assertThat(JsonPath.<String>read(publicInst.body(), "$.contact.email"))
				.isEqualTo("e2e@nupee.edu.br");

		// 11. Remoção da foto
		HttpResponse<String> deletePhotoResponse = client.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + primaryId + "/photo"))
						.header("X-XSRF-TOKEN", requireCookieValue(cookieManager, "XSRF-TOKEN"))
						.DELETE()
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(deletePhotoResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<Object>read(deletePhotoResponse.body(), "$.photoUrl")).isNull();
		assertThat(teamMemberRepository.findById(primaryId).orElseThrow().getPhotoFilename()).isNull();
		assertThat(listStoredFiles()).isEmpty();
		assertThat(sendRawGet(secondPhotoUrl).statusCode()).isEqualTo(404);
		assertThat(JsonPath.<Object>read(sendRawGet("/api/public/team").body(), "$[1].photoUrl")).isNull();

		// 12. Logout administrativo
		HttpResponse<String> logoutResponse = client.send(
				HttpRequest.newBuilder(uri("/api/auth/logout"))
						.header("X-XSRF-TOKEN", requireCookieValue(cookieManager, "XSRF-TOKEN"))
						.POST(HttpRequest.BodyPublishers.noBody())
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(logoutResponse.statusCode()).isEqualTo(204);
		assertThat(logoutResponse.headers().allValues(HttpHeaders.SET_COOKIE))
				.anySatisfy(header -> assertThat(header).startsWith("JSESSIONID=;").contains("Max-Age=0"));
		assertThat(cookieManager.getCookieStore().getCookies())
				.extracting(HttpCookie::getName)
				.doesNotContain("JSESSIONID", "XSRF-TOKEN");

		// 13. Tentativa de acesso administrativo após logout esperando 401
		HttpResponse<String> adminAfterLogoutJar = client.send(
				HttpRequest.newBuilder(uri("/api/admin/team")).GET().build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(adminAfterLogoutJar.statusCode()).isEqualTo(401);

		HttpResponse<String> adminReplayOldSession = rawHttpClient.send(
				HttpRequest.newBuilder(uri("/api/admin/institutional"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + activeSessionCookie + "; XSRF-TOKEN=" + activeXsrf)
						.GET()
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(adminReplayOldSession.statusCode()).isEqualTo(401);
	}

	@Test
	void failureToDeleteOldPhotoAfterCommitShouldNotFailRequestOrCorruptDatabaseState() throws Exception {
		CookieManager cookieManager = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);
		HttpClient client = HttpClient.newBuilder().cookieHandler(cookieManager).build();
		login(client, cookieManager);

		HttpResponse<String> createdMember = sendJson(
				client,
				cookieManager,
				"POST",
				"/api/admin/team",
				"""
						{
						  "name": "Docente Limpeza Pós-Commit",
						  "category": "FACULTY",
						  "isCoordinator": false,
						  "active": true,
						  "displayOrder": 0
						}
						""");
		assertThat(createdMember.statusCode()).isEqualTo(201);
		Long memberId = Long.valueOf(JsonPath.read(createdMember.body(), "$.id"));

		byte[] firstPng = createImageBytes("png", 100, 100, false, Color.BLUE);
		HttpResponse<String> firstUpload = sendPhotoUpload(
				client, cookieManager, memberId, "inicial.png", "image/png", firstPng);
		assertThat(firstUpload.statusCode()).isEqualTo(200);
		String firstFilename = extractFilename(JsonPath.read(firstUpload.body(), "$.photoUrl"));

		// Simula falha real de I/O ao tentar apagar o arquivo antigo após o commit da substituição
		doThrow(new IllegalStateException("Falha ao remover foto no armazenamento local."))
				.when(photoStorageService)
				.deleteTeamPhoto(firstFilename);

		byte[] secondJpeg = createImageBytes("jpg", 120, 120, false, Color.GREEN);
		HttpResponse<String> replacementUpload = sendPhotoUpload(
				client, cookieManager, memberId, "substituta.jpg", "image/jpeg", secondJpeg);
		assertThat(replacementUpload.statusCode()).isEqualTo(200);

		String secondPhotoUrl = JsonPath.read(replacementUpload.body(), "$.photoUrl");
		String secondFilename = extractFilename(secondPhotoUrl);
		assertThat(secondFilename).isNotEqualTo(firstFilename);

		// Registro no banco e consulta pública apontam corretamente para a nova foto (sem corrupção)
		TeamMember afterReplace = teamMemberRepository.findById(memberId).orElseThrow();
		assertThat(afterReplace.getPhotoFilename()).isEqualTo(secondFilename);
		assertThat(sendRawGet(secondPhotoUrl).statusCode()).isEqualTo(200);
		assertThat(JsonPath.<String>read(sendRawGet("/api/public/team").body(), "$[0].photoUrl"))
				.isEqualTo(secondPhotoUrl);
		// Comportamento real: deletePhotoQuietly captura a exceção pós-commit e o arquivo antigo fica como órfão inerte
		assertThat(Files.exists(tempUploadsDir.resolve(firstFilename))).isTrue();
		assertThat(Files.exists(tempUploadsDir.resolve(secondFilename))).isTrue();

		// Falha também na remoção explícita após commit: banco é limpo para null sem falhar a requisição
		doThrow(new IllegalStateException("Falha ao remover foto no armazenamento local."))
				.when(photoStorageService)
				.deleteTeamPhoto(secondFilename);

		HttpResponse<String> deleteResponse = client.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header("X-XSRF-TOKEN", requireCookieValue(cookieManager, "XSRF-TOKEN"))
						.DELETE()
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(deleteResponse.statusCode()).isEqualTo(200);
		assertThat(JsonPath.<Object>read(deleteResponse.body(), "$.photoUrl")).isNull();
		assertThat(teamMemberRepository.findById(memberId).orElseThrow().getPhotoFilename()).isNull();
		assertThat(JsonPath.<Object>read(sendRawGet("/api/public/team").body(), "$[0].photoUrl")).isNull();
		assertThat(Files.exists(tempUploadsDir.resolve(secondFilename))).isTrue();
	}

	private String fetchCsrfToken(HttpClient client, CookieManager cookieManager) throws Exception {
		HttpResponse<String> csrfResponse = client.send(
				HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(csrfResponse.statusCode()).isEqualTo(204);
		return requireCookieValue(cookieManager, "XSRF-TOKEN");
	}

	private void login(HttpClient client, CookieManager cookieManager) throws Exception {
		String xsrf = fetchCsrfToken(client, cookieManager);
		HttpResponse<String> loginResponse = client.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header("X-XSRF-TOKEN", xsrf)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "%s", "password": "%s"}
								""".formatted(ADMIN_EMAIL, ADMIN_PASSWORD)))
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(loginResponse.statusCode()).isEqualTo(200);
	}

	private HttpResponse<String> sendJson(
			HttpClient client,
			CookieManager cookieManager,
			String method,
			String path,
			String body) throws Exception {
		return client.send(
				HttpRequest.newBuilder(uri(path))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header("X-XSRF-TOKEN", requireCookieValue(cookieManager, "XSRF-TOKEN"))
						.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
						.build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> sendPhotoUpload(
			HttpClient client,
			CookieManager cookieManager,
			Long memberId,
			String filename,
			String contentType,
			byte[] bytes) throws Exception {
		MultipartPayload payload = buildMultipartPayload("file", filename, contentType, bytes);
		return client.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header("X-XSRF-TOKEN", requireCookieValue(cookieManager, "XSRF-TOKEN"))
						.header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + payload.boundary())
						.POST(HttpRequest.BodyPublishers.ofByteArray(payload.body()))
						.build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> sendRawGet(String path) throws Exception {
		return rawHttpClient.send(
				HttpRequest.newBuilder(uri(path)).GET().build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private String requireCookieValue(CookieManager cookieManager, String cookieName) {
		return cookieManager.getCookieStore().getCookies().stream()
				.filter(cookie -> cookieName.equals(cookie.getName()) && !cookie.getValue().isBlank())
				.map(HttpCookie::getValue)
				.reduce((first, second) -> second)
				.orElseThrow(() -> new AssertionError("Cookie obrigatório não encontrado: " + cookieName));
	}

	private String extractFilename(String photoUrl) {
		return photoUrl.substring(MEDIA_PREFIX.length());
	}

	private List<Path> listStoredFiles() throws IOException {
		if (!Files.exists(tempUploadsDir)) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(tempUploadsDir)) {
			return files.toList();
		}
	}

	private byte[] createImageBytes(String formatName, int width, int height, boolean alpha, Color color)
			throws IOException {
		BufferedImage image = new BufferedImage(
				width,
				height,
				alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				image.setRGB(x, y, color.getRGB());
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, formatName, out);
		return out.toByteArray();
	}

	private MultipartPayload buildMultipartPayload(
			String fieldName,
			String filename,
			String contentType,
			byte[] fileBytes) throws IOException {
		String boundary = "----NupeeE2eBoundary" + UUID.randomUUID().toString().replace("-", "");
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

	private void cleanUpTeamAndUploads() throws IOException {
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

	private void restoreInstitutionalBaseline() {
		jdbcTemplate.update(
				"""
				UPDATE institutional_info
				SET hero_eyebrow = ?,
				    hero_description = ?,
				    quote_text = ?,
				    quote_author = ?,
				    about_summary = ?,
				    partner_name = ?,
				    partner_description = ?,
				    partner_url = ?,
				    teaching_description = ?,
				    research_description = ?,
				    extension_description = ?,
				    mission = ?,
				    vision = ?,
				    institutional_values = ?,
				    objectives = ?,
				    footer_summary = ?,
				    contact_email = ?,
				    instagram_handle = ?,
				    instagram_url = ?,
				    group_photo_filename = ?,
				    created_at = ?,
				    updated_at = ?
				WHERE id = 1
				""",
				institutionalBaseline.get("hero_eyebrow"),
				institutionalBaseline.get("hero_description"),
				institutionalBaseline.get("quote_text"),
				institutionalBaseline.get("quote_author"),
				institutionalBaseline.get("about_summary"),
				institutionalBaseline.get("partner_name"),
				institutionalBaseline.get("partner_description"),
				institutionalBaseline.get("partner_url"),
				institutionalBaseline.get("teaching_description"),
				institutionalBaseline.get("research_description"),
				institutionalBaseline.get("extension_description"),
				institutionalBaseline.get("mission"),
				institutionalBaseline.get("vision"),
				institutionalBaseline.get("institutional_values"),
				institutionalBaseline.get("objectives"),
				institutionalBaseline.get("footer_summary"),
				institutionalBaseline.get("contact_email"),
				institutionalBaseline.get("instagram_handle"),
				institutionalBaseline.get("instagram_url"),
				institutionalBaseline.get("group_photo_filename"),
				institutionalBaseline.get("created_at"),
				institutionalBaseline.get("updated_at"));
	}

	private record MultipartPayload(String boundary, byte[] body) {
	}
}
