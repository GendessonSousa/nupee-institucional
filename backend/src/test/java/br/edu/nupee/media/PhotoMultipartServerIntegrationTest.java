package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserRepository;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.MultipartConfigElement;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class PhotoMultipartServerIntegrationTest {

	private static final long CONFIGURED_MAX_FILE_SIZE_BYTES = 51_200L;
	private static final String ADMIN_EMAIL = "multipart-admin@nupee.edu.br";
	private static final String ADMIN_PASSWORD = "senhamultipart123";

	@TempDir
	static Path tempUploadsDir;

	@DynamicPropertySource
	static void configureStorage(DynamicPropertyRegistry registry) {
		registry.add("nupee.storage.photos.team-dir", () -> tempUploadsDir.toString());
		registry.add("nupee.storage.photos.max-file-size-bytes", () -> String.valueOf(CONFIGURED_MAX_FILE_SIZE_BYTES));
	}

	@LocalServerPort
	private int port;

	@Autowired
	private TeamMemberRepository teamMemberRepository;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MultipartConfigElement multipartConfigElement;

	private final HttpClient httpClient = HttpClient.newHttpClient();
	private AuthenticatedSession adminSession;

	@BeforeEach
	void setUp() throws Exception {
		cleanUp();
		adminUserRepository.saveAndFlush(new AdminUser(
				"Admin Multipart",
				ADMIN_EMAIL,
				passwordEncoder.encode(ADMIN_PASSWORD),
				true));
		adminSession = login(ADMIN_EMAIL, ADMIN_PASSWORD);
	}

	@AfterEach
	void tearDown() throws IOException {
		cleanUp();
	}

	private void cleanUp() throws IOException {
		teamMemberRepository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
		try (var files = Files.list(tempUploadsDir)) {
			for (Path path : files.toList()) {
				Files.deleteIfExists(path);
			}
		}
	}

	@Test
	void shouldAcceptExactMaxFileSizeWithMultipartOverheadAndRejectOneByteOverInRealTomcat() throws Exception {
		assertThat(multipartConfigElement.getMaxFileSize()).isEqualTo(CONFIGURED_MAX_FILE_SIZE_BYTES);
		assertThat(multipartConfigElement.getMaxRequestSize())
				.isEqualTo(CONFIGURED_MAX_FILE_SIZE_BYTES + MultipartStorageConfiguration.MULTIPART_OVERHEAD_BYTES);

		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Profa. Limite Tomcat", TeamMemberCategory.FACULTY, true, true, 1));

		// Foto inicial válida antes do teste de fronteira
		byte[] initialPng = TestImageFixtures.createSolidPng(100, 100, Color.GRAY, false);
		HttpResponse<String> initialUpload = uploadPhoto(member.getId(), "inicial.png", "image/png", initialPng);
		assertThat(initialUpload.statusCode()).isEqualTo(200);
		String initialPhotoUrl = JsonPath.read(initialUpload.body(), "$.photoUrl");
		String initialFilename = extractFilename(initialPhotoUrl);

		// Arquivo exatamente no limite (51.200 bytes) + overhead multipart deve ser aceito (200 OK)
		byte[] baseJpeg = TestImageFixtures.createJpeg(120, 120, Color.BLUE, Color.WHITE);
		byte[] exactLimitJpeg = padJpegToExactSize(baseJpeg, (int) CONFIGURED_MAX_FILE_SIZE_BYTES);
		assertThat(exactLimitJpeg).hasSize((int) CONFIGURED_MAX_FILE_SIZE_BYTES);

		MultipartPayload exactMultipart = buildMultipartPayload("file", "exato.jpg", "image/jpeg", exactLimitJpeg);
		assertThat(exactMultipart.body().length).isGreaterThan((int) CONFIGURED_MAX_FILE_SIZE_BYTES);
		assertThat(exactMultipart.body().length).isLessThanOrEqualTo((int) multipartConfigElement.getMaxRequestSize());

		HttpResponse<String> exactResponse = sendMultipart(member.getId(), exactMultipart);
		assertThat(exactResponse.statusCode()).isEqualTo(200);

		String exactPhotoUrl = JsonPath.read(exactResponse.body(), "$.photoUrl");
		String exactFilename = extractFilename(exactPhotoUrl);
		assertThat(exactFilename).isNotEqualTo(initialFilename);
		assertPhotoConsistentAcrossDatabaseDiskAndPublicApi(member.getId(), exactFilename, exactPhotoUrl);
		assertThat(sendGet("/api/public/media/team/" + initialFilename).statusCode()).isEqualTo(404);

		// 1 byte acima do limite (51.201 bytes) deve ser rejeitado pelo Tomcat/Spring com 413 sem 500
		byte[] overByOneJpeg = padJpegToExactSize(baseJpeg, (int) CONFIGURED_MAX_FILE_SIZE_BYTES + 1);
		assertThat(overByOneJpeg).hasSize((int) CONFIGURED_MAX_FILE_SIZE_BYTES + 1);

		MultipartPayload overMultipart = buildMultipartPayload("file", "excedeu.jpg", "image/jpeg", overByOneJpeg);
		HttpResponse<String> overResponse = sendMultipart(member.getId(), overMultipart);
		assertThat(overResponse.statusCode()).isEqualTo(413);
		assertThat((String) JsonPath.read(overResponse.body(), "$.timestamp")).isNotBlank();
		assertThat((Integer) JsonPath.read(overResponse.body(), "$.status")).isEqualTo(413);
		assertThat((String) JsonPath.read(overResponse.body(), "$.message")).isNotBlank();
		assertThat((List<?>) JsonPath.read(overResponse.body(), "$.fieldErrors")).isEmpty();

		// Foto válida anterior (exactFilename) deve permanecer íntegra sem arquivos temporários ou órfãos
		assertPhotoConsistentAcrossDatabaseDiskAndPublicApi(member.getId(), exactFilename, exactPhotoUrl);
	}

	private void assertPhotoConsistentAcrossDatabaseDiskAndPublicApi(
			Long memberId,
			String expectedFilename,
			String expectedPhotoUrl) throws Exception {
		assertThat(teamMemberRepository.findById(memberId).orElseThrow().getPhotoFilename())
				.isEqualTo(expectedFilename);

		try (var stream = Files.list(tempUploadsDir)) {
			List<Path> diskFiles = stream.toList();
			assertThat(diskFiles)
					.noneMatch(path -> path.getFileName().toString().endsWith(".tmp"))
					.containsExactly(tempUploadsDir.resolve(expectedFilename));
		}

		HttpResponse<String> publicTeam = sendGet("/api/public/team");
		assertThat(publicTeam.statusCode()).isEqualTo(200);
		assertThat((String) JsonPath.read(publicTeam.body(), "$[0].photoUrl")).isEqualTo(expectedPhotoUrl);

		HttpResponse<byte[]> delivered = httpClient.send(
				HttpRequest.newBuilder(uri(expectedPhotoUrl)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
		assertThat(delivered.statusCode()).isEqualTo(200);
		assertThat(delivered.headers().firstValue(HttpHeaders.CONTENT_TYPE))
				.contains(MediaType.IMAGE_JPEG_VALUE);
		byte[] body = delivered.body();
		assertThat(body.length).isGreaterThan(3);
		assertThat(body[0] & 0xFF).isEqualTo(0xFF);
		assertThat(body[1] & 0xFF).isEqualTo(0xD8);
		assertThat(body[2] & 0xFF).isEqualTo(0xFF);
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(body));
		assertThat(decoded).isNotNull();
		assertThat(decoded.getWidth()).isEqualTo(120);
		assertThat(decoded.getHeight()).isEqualTo(120);
	}

	private byte[] padJpegToExactSize(byte[] jpeg, int targetLength) {
		assertThat(jpeg.length).isGreaterThanOrEqualTo(2);
		assertThat(jpeg[0] & 0xFF).isEqualTo(0xFF);
		assertThat(jpeg[1] & 0xFF).isEqualTo(0xD8);
		int addedBytes = targetLength - jpeg.length;
		assertThat(addedBytes).isGreaterThanOrEqualTo(4);
		int segmentLength = addedBytes - 2;
		assertThat(segmentLength).isLessThanOrEqualTo(65_535);

		ByteArrayOutputStream out = new ByteArrayOutputStream(targetLength);
		out.write(jpeg, 0, 2);
		out.write(0xFF);
		out.write(0xFE);
		out.write((segmentLength >> 8) & 0xFF);
		out.write(segmentLength & 0xFF);
		byte[] padding = new byte[segmentLength - 2];
		out.write(padding, 0, padding.length);
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	private HttpResponse<String> uploadPhoto(Long memberId, String filename, String contentType, byte[] bytes)
			throws Exception {
		return sendMultipart(memberId, buildMultipartPayload("file", filename, contentType, bytes));
	}

	private HttpResponse<String> sendMultipart(Long memberId, MultipartPayload payload) throws Exception {
		return httpClient.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header(
								HttpHeaders.COOKIE,
								"JSESSIONID=" + adminSession.jsessionId() + "; XSRF-TOKEN=" + adminSession.xsrfToken())
						.header("X-XSRF-TOKEN", adminSession.xsrfToken())
						.header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + payload.boundary())
						.POST(HttpRequest.BodyPublishers.ofByteArray(payload.body()))
						.build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private MultipartPayload buildMultipartPayload(
			String fieldName,
			String filename,
			String contentType,
			byte[] fileBytes) throws IOException {
		String boundary = "----NupeeMultipartBoundary" + UUID.randomUUID().toString().replace("-", "");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		String header = "--" + boundary + "\r\n"
				+ "Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + filename + "\"\r\n"
				+ "Content-Type: " + contentType + "\r\n\r\n";
		out.write(header.getBytes(StandardCharsets.UTF_8));
		out.write(fileBytes);
		out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return new MultipartPayload(boundary, out.toByteArray());
	}

	private AuthenticatedSession login(String email, String password) throws Exception {
		HttpResponse<String> csrfResponse = sendGet("/api/auth/csrf");
		assertThat(csrfResponse.statusCode()).isEqualTo(204);
		String initialXsrf = cookieValue(lastHeaderStartingWith(csrfResponse, "XSRF-TOKEN="), "XSRF-TOKEN");

		HttpResponse<String> loginResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/login"))
						.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
						.header(HttpHeaders.COOKIE, "XSRF-TOKEN=" + initialXsrf)
						.header("X-XSRF-TOKEN", initialXsrf)
						.POST(HttpRequest.BodyPublishers.ofString("""
								{"email": "%s", "password": "%s"}
								""".formatted(email, password)))
						.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(loginResponse.statusCode()).isEqualTo(200);

		String jsessionId = cookieValue(lastHeaderStartingWith(loginResponse, "JSESSIONID="), "JSESSIONID");
		String rotatedXsrf = cookieValue(lastHeaderStartingWith(loginResponse, "XSRF-TOKEN="), "XSRF-TOKEN");
		return new AuthenticatedSession(jsessionId, rotatedXsrf);
	}

	private HttpResponse<String> sendGet(String path) throws Exception {
		return httpClient.send(
				HttpRequest.newBuilder(uri(path)).GET().build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private String extractFilename(String photoUrl) {
		return photoUrl.substring("/api/public/media/team/".length());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private String lastHeaderStartingWith(HttpResponse<?> response, String prefix) {
		List<String> cookies = response.headers().allValues(HttpHeaders.SET_COOKIE);
		return cookies.stream()
				.filter(header -> header.startsWith(prefix))
				.reduce((first, second) -> second)
				.orElseThrow(() -> new AssertionError(
						"Cabeçalho Set-Cookie com prefixo " + prefix + " não encontrado: " + cookies));
	}

	private String cookieValue(String setCookieHeader, String name) {
		String prefix = name + "=";
		int start = setCookieHeader.indexOf(prefix);
		int valueStart = start + prefix.length();
		int end = setCookieHeader.indexOf(';', valueStart);
		return end >= 0 ? setCookieHeader.substring(valueStart, end) : setCookieHeader.substring(valueStart);
	}

	private record AuthenticatedSession(String jsessionId, String xsrfToken) {
	}

	private record MultipartPayload(String boundary, byte[] body) {
	}
}
