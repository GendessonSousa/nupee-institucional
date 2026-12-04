package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserRepository;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import com.jayway.jsonpath.JsonPath;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {
			"nupee.storage.photos.provider=r2",
			"nupee.storage.photos.max-file-size-bytes=51200",
			"nupee.storage.photos.r2.endpoint=https://example-account.r2.cloudflarestorage.com",
			"nupee.storage.photos.r2.bucket=nupee-r2-test",
			"nupee.storage.photos.r2.access-key-id=test-r2-access",
			"nupee.storage.photos.r2.secret-access-key=test-r2-secret",
			"nupee.storage.photos.r2.key-prefix=team/",
			"nupee.storage.photos.r2.region=auto"
		})
@Import(TestcontainersConfiguration.class)
class R2PhotoUploadIntegrationTest {

	private static final String ADMIN_ONE_EMAIL = "r2-admin1@nupee.edu.br";
	private static final String ADMIN_TWO_EMAIL = "r2-admin2@nupee.edu.br";
	private static final String ADMIN_PASSWORD = "senhar2integracao123";
	private static final String MEDIA_PREFIX = "/api/public/media/team/";

	@LocalServerPort
	private int port;

	@Autowired
	private PhotoStorageService activeStorageService;

	@Autowired
	private TeamMemberRepository teamMemberRepository;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@MockitoBean
	private S3Client s3Client;

	private final Map<String, byte[]> fakeR2Bucket = new ConcurrentHashMap<>();
	private final HttpClient httpClient = HttpClient.newHttpClient();
	private ExecutorService executor;
	private AuthenticatedSession adminOneSession;
	private AuthenticatedSession adminTwoSession;

	@BeforeEach
	void setUp() throws Exception {
		cleanUpState();
		assertThat(activeStorageService).isInstanceOf(R2PhotoStorageService.class);
		stubInMemoryBucket();
		executor = Executors.newFixedThreadPool(4);
		adminUserRepository.saveAllAndFlush(List.of(
				new AdminUser("Admin R2 1", ADMIN_ONE_EMAIL, passwordEncoder.encode(ADMIN_PASSWORD), true),
				new AdminUser("Admin R2 2", ADMIN_TWO_EMAIL, passwordEncoder.encode(ADMIN_PASSWORD), true)));
		adminOneSession = login(ADMIN_ONE_EMAIL, ADMIN_PASSWORD);
		adminTwoSession = login(ADMIN_TWO_EMAIL, ADMIN_PASSWORD);
	}

	@AfterEach
	void tearDown() {
		if (executor != null) {
			executor.shutdownNow();
		}
		jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_fail_r2_photo_commit ON team_members;");
		jdbcTemplate.execute("DROP FUNCTION IF EXISTS fail_r2_photo_commit();");
		cleanUpState();
	}

	@Test
	void shouldUploadReplaceServeAndDeletePhotosThroughR2WithoutChangingHttpOrDatabaseContract() throws Exception {
		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Dra. Camila R2", TeamMemberCategory.FACULTY, true, true, 0));

		byte[] pngBytes = TestImageFixtures.createSolidPng(180, 180, new Color(0, 120, 220, 200), true);
		HttpResponse<String> firstUpload = uploadPhoto(adminOneSession, member.getId(), "foto.png", "image/png", pngBytes);
		assertThat(firstUpload.statusCode()).isEqualTo(200);
		String firstPhotoUrl = JsonPath.read(firstUpload.body(), "$.photoUrl");
		String firstFilename = extractFilename(firstPhotoUrl);

		assertThat(fakeR2Bucket).containsOnlyKeys("team/" + firstFilename);
		assertThat(teamMemberRepository.findById(member.getId()).orElseThrow().getPhotoFilename())
				.isEqualTo(firstFilename);

		HttpResponse<byte[]> servedFirst = sendGetBytes(firstPhotoUrl);
		assertThat(servedFirst.statusCode()).isEqualTo(200);
		assertThat(servedFirst.headers().firstValue(HttpHeaders.CONTENT_TYPE)).contains(MediaType.IMAGE_JPEG_VALUE);
		assertThat(servedFirst.body()).isEqualTo(fakeR2Bucket.get("team/" + firstFilename));

		// Falha no envio ao R2 durante substituição preserva foto anterior no R2 e no banco
		doThrow(SdkClientException.create("R2 network timeout"))
				.when(s3Client)
				.putObject(any(PutObjectRequest.class), any(RequestBody.class));

		byte[] replacementJpeg = TestImageFixtures.createJpeg(160, 160, Color.RED, Color.BLACK);
		HttpResponse<String> failedReplace = uploadPhoto(
				adminOneSession, member.getId(), "nova.jpg", "image/jpeg", replacementJpeg);
		assertThat(failedReplace.statusCode()).isEqualTo(500);
		assertThat(fakeR2Bucket).containsOnlyKeys("team/" + firstFilename);
		assertThat(teamMemberRepository.findById(member.getId()).orElseThrow().getPhotoFilename())
				.isEqualTo(firstFilename);

		// Restaura bucket funcional e substitui com sucesso -> remove antigo somente após commit
		stubInMemoryBucket();
		HttpResponse<String> replaced = uploadPhoto(
				adminOneSession, member.getId(), "nova.jpg", "image/jpeg", replacementJpeg);
		assertThat(replaced.statusCode()).isEqualTo(200);
		String secondPhotoUrl = JsonPath.read(replaced.body(), "$.photoUrl");
		String secondFilename = extractFilename(secondPhotoUrl);

		assertThat(secondFilename).isNotEqualTo(firstFilename);
		assertThat(fakeR2Bucket).containsOnlyKeys("team/" + secondFilename);
		assertThat(sendGet("/api/public/media/team/" + firstFilename).statusCode()).isEqualTo(404);
		assertThat(sendGet(secondPhotoUrl).statusCode()).isEqualTo(200);

		// Falha na exclusão após commit limpa o banco sem corromper o registro
		doThrow(SdkClientException.create("Delete timeout after commit"))
				.when(s3Client)
				.deleteObject(any(DeleteObjectRequest.class));
		HttpResponse<String> deleteWithR2Failure = deletePhoto(adminOneSession, member.getId());
		assertThat(deleteWithR2Failure.statusCode()).isEqualTo(200);
		assertThat((Object) JsonPath.read(deleteWithR2Failure.body(), "$.photoUrl")).isNull();
		assertThat(teamMemberRepository.findById(member.getId()).orElseThrow().getPhotoFilename()).isNull();
	}

	@Test
	void shouldCompensateNewObjectAndPreservePreviousObjectWhenPostgresCommitFails() throws Exception {
		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Docente Rollback R2", TeamMemberCategory.FACULTY, false, true, 1));

		byte[] initialPng = TestImageFixtures.createSolidPng(120, 120, Color.BLUE, false);
		HttpResponse<String> initialUpload = uploadPhoto(
				adminOneSession, member.getId(), "inicial.png", "image/png", initialPng);
		assertThat(initialUpload.statusCode()).isEqualTo(200);
		String originalFilename = extractFilename(JsonPath.read(initialUpload.body(), "$.photoUrl"));

		jdbcTemplate.execute("""
				CREATE OR REPLACE FUNCTION fail_r2_photo_commit() RETURNS trigger AS $$
				BEGIN
				    RAISE EXCEPTION 'Simulated R2 commit failure';
				END;
				$$ LANGUAGE plpgsql;
				""");
		jdbcTemplate.execute("""
				CREATE CONSTRAINT TRIGGER trg_fail_r2_photo_commit
				AFTER UPDATE OF photo_filename ON team_members
				DEFERRABLE INITIALLY DEFERRED
				FOR EACH ROW
				EXECUTE FUNCTION fail_r2_photo_commit();
				""");

		try {
			byte[] replacementBytes = TestImageFixtures.createJpeg(140, 140, Color.GREEN, Color.WHITE);
			HttpResponse<String> rolledBackUpload = uploadPhoto(
					adminOneSession, member.getId(), "rollback.jpg", "image/jpeg", replacementBytes);
			assertThat(rolledBackUpload.statusCode()).isEqualTo(500);

			HttpResponse<String> rolledBackDelete = deletePhoto(adminOneSession, member.getId());
			assertThat(rolledBackDelete.statusCode()).isEqualTo(500);
		} finally {
			jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_fail_r2_photo_commit ON team_members;");
			jdbcTemplate.execute("DROP FUNCTION IF EXISTS fail_r2_photo_commit();");
		}

		assertThat(teamMemberRepository.findById(member.getId()).orElseThrow().getPhotoFilename())
				.isEqualTo(originalFilename);
		assertThat(fakeR2Bucket).containsOnlyKeys("team/" + originalFilename);
		assertThat(sendGet(MEDIA_PREFIX + originalFilename).statusCode()).isEqualTo(200);
	}

	@Test
	void shouldKeepPostgresAndR2BucketConsistentUnderConcurrentReplacementsAndDeletes() throws Exception {
		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Concorrente R2", TeamMemberCategory.STUDENT, false, true, 1));

		byte[] initialPng = TestImageFixtures.createSolidPng(100, 100, Color.ORANGE, false);
		assertThat(uploadPhoto(adminOneSession, member.getId(), "base.png", "image/png", initialPng).statusCode())
				.isEqualTo(200);

		for (int round = 0; round < 3; round++) {
			byte[] jpegA = TestImageFixtures.createJpeg(120 + round, 120 + round, Color.BLUE, Color.WHITE);
			byte[] pngB = TestImageFixtures.createSolidPng(130 + round, 130 + round, Color.MAGENTA, false);

			CyclicBarrier barrier = new CyclicBarrier(2);
			Future<HttpResponse<String>> futureA = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return uploadPhoto(adminOneSession, member.getId(), "a.jpg", "image/jpeg", jpegA);
			});
			Future<HttpResponse<String>> futureB = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return uploadPhoto(adminTwoSession, member.getId(), "b.png", "image/png", pngB);
			});

			assertThat(futureA.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
			assertThat(futureB.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(200);

			assertPostgresAndBucketConsistent(member.getId());
		}

		for (int round = 0; round < 3; round++) {
			byte[] uploadBytes = TestImageFixtures.createSolidPng(110 + round, 110 + round, Color.CYAN, false);

			CyclicBarrier barrier = new CyclicBarrier(2);
			Future<HttpResponse<String>> uploadFuture = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return uploadPhoto(adminOneSession, member.getId(), "up.png", "image/png", uploadBytes);
			});
			Future<HttpResponse<String>> deleteFuture = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return deletePhoto(adminTwoSession, member.getId());
			});

			assertThat(uploadFuture.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
			assertThat(deleteFuture.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(200);

			assertPostgresAndBucketConsistent(member.getId());
		}
	}

	private void assertPostgresAndBucketConsistent(Long memberId) throws Exception {
		String persistedFilename = teamMemberRepository.findById(memberId).orElseThrow().getPhotoFilename();
		HttpResponse<String> publicTeam = sendGet("/api/public/team");
		assertThat(publicTeam.statusCode()).isEqualTo(200);

		if (persistedFilename == null) {
			assertThat(fakeR2Bucket).isEmpty();
			assertThat((Object) JsonPath.read(publicTeam.body(), "$[0].photoUrl")).isNull();
		} else {
			assertThat(fakeR2Bucket).containsOnlyKeys("team/" + persistedFilename);
			assertThat((String) JsonPath.read(publicTeam.body(), "$[0].photoUrl"))
					.isEqualTo(MEDIA_PREFIX + persistedFilename);
			assertThat(sendGetBytes(MEDIA_PREFIX + persistedFilename).statusCode()).isEqualTo(200);
		}
	}

	private void stubInMemoryBucket() {
		reset(s3Client);
		doAnswer(invocation -> {
			PutObjectRequest request = invocation.getArgument(0);
			RequestBody body = invocation.getArgument(1);
			byte[] bytes = body.contentStreamProvider().newStream().readAllBytes();
			fakeR2Bucket.put(request.key(), bytes);
			return PutObjectResponse.builder().build();
		}).when(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));

		doAnswer(invocation -> {
			GetObjectRequest request = invocation.getArgument(0);
			byte[] bytes = fakeR2Bucket.get(request.key());
			if (bytes == null) {
				throw NoSuchKeyException.builder().message("Object not found").build();
			}
			return new ResponseInputStream<>(
					GetObjectResponse.builder()
							.contentType(MediaType.IMAGE_JPEG_VALUE)
							.contentLength((long) bytes.length)
							.build(),
					AbortableInputStream.create(new ByteArrayInputStream(bytes)));
		}).when(s3Client).getObject(any(GetObjectRequest.class));

		doAnswer(invocation -> {
			DeleteObjectRequest request = invocation.getArgument(0);
			fakeR2Bucket.remove(request.key());
			return DeleteObjectResponse.builder().build();
		}).when(s3Client).deleteObject(any(DeleteObjectRequest.class));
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
		return new AuthenticatedSession(
				cookieValue(lastHeaderStartingWith(loginResponse, "JSESSIONID="), "JSESSIONID"),
				cookieValue(lastHeaderStartingWith(loginResponse, "XSRF-TOKEN="), "XSRF-TOKEN"));
	}

	private HttpResponse<String> uploadPhoto(
			AuthenticatedSession session,
			Long memberId,
			String filename,
			String contentType,
			byte[] bytes) throws Exception {
		String boundary = "----NupeeR2Boundary" + UUID.randomUUID().toString().replace("-", "");
		byte[] body = buildMultipartBody(boundary, "file", filename, contentType, bytes);
		return httpClient.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + session.jsessionId() + "; XSRF-TOKEN=" + session.xsrfToken())
						.header("X-XSRF-TOKEN", session.xsrfToken())
						.header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + boundary)
						.POST(HttpRequest.BodyPublishers.ofByteArray(body))
						.build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> deletePhoto(AuthenticatedSession session, Long memberId) throws Exception {
		return httpClient.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + session.jsessionId() + "; XSRF-TOKEN=" + session.xsrfToken())
						.header("X-XSRF-TOKEN", session.xsrfToken())
						.DELETE()
						.build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> sendGet(String path) throws Exception {
		return httpClient.send(
				HttpRequest.newBuilder(uri(path)).GET().build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<byte[]> sendGetBytes(String path) throws Exception {
		return httpClient.send(
				HttpRequest.newBuilder(uri(path)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
	}

	private byte[] buildMultipartBody(
			String boundary,
			String fieldName,
			String filename,
			String contentType,
			byte[] fileBytes) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		String header = "--" + boundary + "\r\n"
				+ "Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + filename + "\"\r\n"
				+ "Content-Type: " + contentType + "\r\n\r\n";
		out.write(header.getBytes(StandardCharsets.UTF_8));
		out.write(fileBytes);
		out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return out.toByteArray();
	}

	private String extractFilename(String photoUrl) {
		return photoUrl.substring(MEDIA_PREFIX.length());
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

	private void cleanUpState() {
		teamMemberRepository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
		fakeR2Bucket.clear();
		reset(s3Client);
	}

	private record AuthenticatedSession(String jsessionId, String xsrfToken) {
	}
}
