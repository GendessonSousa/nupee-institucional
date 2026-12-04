package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserRepository;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import com.jayway.jsonpath.JsonPath;
import java.awt.Color;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class PhotoConcurrencyIntegrationTest {

	private static final String ADMIN_ONE_EMAIL = "concorrencia1@nupee.edu.br";
	private static final String ADMIN_TWO_EMAIL = "concorrencia2@nupee.edu.br";
	private static final String ADMIN_PASSWORD = "senhaconcorrencia12";

	@TempDir
	static Path tempUploadsDir;

	@DynamicPropertySource
	static void configureStorage(DynamicPropertyRegistry registry) {
		registry.add("nupee.storage.photos.team-dir", () -> tempUploadsDir.toString());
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
	private JdbcTemplate jdbcTemplate;

	@MockitoSpyBean
	private LocalPhotoStorageService photoStorageService;

	private final HttpClient httpClient = HttpClient.newHttpClient();
	private ExecutorService executor;
	private AuthenticatedSession adminOneSession;
	private AuthenticatedSession adminTwoSession;

	@BeforeEach
	void setUp() throws Exception {
		cleanUp();
		executor = Executors.newFixedThreadPool(4);
		adminUserRepository.saveAllAndFlush(List.of(
				new AdminUser("Admin 1", ADMIN_ONE_EMAIL, passwordEncoder.encode(ADMIN_PASSWORD), true),
				new AdminUser("Admin 2", ADMIN_TWO_EMAIL, passwordEncoder.encode(ADMIN_PASSWORD), true)));
		adminOneSession = login(ADMIN_ONE_EMAIL, ADMIN_PASSWORD);
		adminTwoSession = login(ADMIN_TWO_EMAIL, ADMIN_PASSWORD);
	}

	@AfterEach
	void tearDown() throws IOException {
		reset(photoStorageService);
		if (executor != null) {
			executor.shutdownNow();
		}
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
	void shouldSerializeConcurrentReplacementsForSameMemberWithoutBlockingOtherMembers() throws Exception {
		TeamMember memberA = teamMemberRepository.saveAndFlush(
				new TeamMember("Integrante A", TeamMemberCategory.FACULTY, true, true, 1));
		TeamMember memberB = teamMemberRepository.saveAndFlush(
				new TeamMember("Integrante B", TeamMemberCategory.STUDENT, false, true, 2));

		byte[] initialBytes = TestImageFixtures.createSolidPng(120, 120, Color.LIGHT_GRAY, false);
		HttpResponse<String> initialUpload = uploadPhoto(
				adminOneSession, memberA.getId(), "inicial.png", "image/png", initialBytes);
		assertThat(initialUpload.statusCode()).isEqualTo(200);
		String initialPhotoUrl = JsonPath.read(initialUpload.body(), "$.photoUrl");
		String initialFilename = extractFilename(initialPhotoUrl);

		CountDownLatch t1InsideStorage = new CountDownLatch(1);
		CountDownLatch releaseT1 = new CountDownLatch(1);
		AtomicBoolean pauseFirstCall = new AtomicBoolean(true);

		doAnswer(invocation -> {
			if (pauseFirstCall.compareAndSet(true, false)) {
				t1InsideStorage.countDown();
				if (!releaseT1.await(10, TimeUnit.SECONDS)) {
					throw new IllegalStateException("Timeout aguardando liberação controlada da thread 1.");
				}
			}
			return invocation.callRealMethod();
		}).when(photoStorageService).storeTeamPhoto(any());

		byte[] firstReplacement = TestImageFixtures.createSolidPng(150, 150, Color.BLUE, false);
		byte[] secondReplacement = TestImageFixtures.createSolidVp8lWebp(160, 160, 20, 120, 200, 255);
		byte[] otherMemberPhoto = TestImageFixtures.createJpeg(140, 140, Color.RED, Color.YELLOW);

		Future<HttpResponse<String>> t1Future = executor.submit(() ->
				uploadPhoto(adminOneSession, memberA.getId(), "foto1.png", "image/png", firstReplacement));

		assertThat(t1InsideStorage.await(10, TimeUnit.SECONDS)).isTrue();

		Future<HttpResponse<String>> t2Future = executor.submit(() ->
				uploadPhoto(adminTwoSession, memberA.getId(), "foto2.webp", "image/webp", secondReplacement));

		waitUntilLockContentionObserved();
		assertThat(t2Future.isDone()).isFalse();

		// Integrante diferente não deve bloquear enquanto memberA mantém o lock pessimista
		Future<HttpResponse<String>> t3Future = executor.submit(() ->
				uploadPhoto(adminOneSession, memberB.getId(), "fotoB.jpg", "image/jpeg", otherMemberPhoto));
		HttpResponse<String> t3Response = t3Future.get(10, TimeUnit.SECONDS);
		assertThat(t3Response.statusCode()).isEqualTo(200);
		assertThat(t2Future.isDone()).isFalse();

		releaseT1.countDown();

		HttpResponse<String> t1Response = t1Future.get(10, TimeUnit.SECONDS);
		HttpResponse<String> t2Response = t2Future.get(10, TimeUnit.SECONDS);
		assertThat(t1Response.statusCode()).isEqualTo(200);
		assertThat(t2Response.statusCode()).isEqualTo(200);

		String t1Filename = extractFilename(JsonPath.read(t1Response.body(), "$.photoUrl"));
		String t2Filename = extractFilename(JsonPath.read(t2Response.body(), "$.photoUrl"));
		String t3Filename = extractFilename(JsonPath.read(t3Response.body(), "$.photoUrl"));

		assertThat(t1Filename).isNotEqualTo(initialFilename);
		assertThat(t2Filename).isNotEqualTo(t1Filename);

		String persistedA = teamMemberRepository.findById(memberA.getId()).orElseThrow().getPhotoFilename();
		String persistedB = teamMemberRepository.findById(memberB.getId()).orElseThrow().getPhotoFilename();
		assertThat(persistedA).isEqualTo(t2Filename);
		assertThat(persistedB).isEqualTo(t3Filename);

		List<Path> diskFiles = listStorageFiles();
		assertThat(diskFiles).containsExactlyInAnyOrder(
				tempUploadsDir.resolve(persistedA),
				tempUploadsDir.resolve(persistedB));

		assertPublicPhotoDelivered(persistedA);
		assertPublicPhotoDelivered(persistedB);
		assertPublicPhotoNotFound(initialFilename);
		assertPublicPhotoNotFound(t1Filename);
		assertPublicTeamReflectsPhotos(memberA.getId(), persistedA, memberB.getId(), persistedB);
	}

	@Test
	void shouldSerializeConcurrentUploadAndDeleteForSameMember() throws Exception {
		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Integrante Upload x Delete", TeamMemberCategory.FACULTY, false, true, 1));

		byte[] initialBytes = TestImageFixtures.createSolidPng(120, 120, Color.GREEN, false);
		HttpResponse<String> initialUpload = uploadPhoto(
				adminOneSession, member.getId(), "inicial.png", "image/png", initialBytes);
		assertThat(initialUpload.statusCode()).isEqualTo(200);
		String initialFilename = extractFilename(JsonPath.read(initialUpload.body(), "$.photoUrl"));

		CountDownLatch t1InsideStorage = new CountDownLatch(1);
		CountDownLatch releaseT1 = new CountDownLatch(1);
		AtomicBoolean pauseFirstCall = new AtomicBoolean(true);

		doAnswer(invocation -> {
			if (pauseFirstCall.compareAndSet(true, false)) {
				t1InsideStorage.countDown();
				if (!releaseT1.await(10, TimeUnit.SECONDS)) {
					throw new IllegalStateException("Timeout aguardando liberação controlada do upload.");
				}
			}
			return invocation.callRealMethod();
		}).when(photoStorageService).storeTeamPhoto(any());

		byte[] newBytes = TestImageFixtures.createJpeg(160, 160, Color.MAGENTA, Color.CYAN);
		Future<HttpResponse<String>> uploadFuture = executor.submit(() ->
				uploadPhoto(adminOneSession, member.getId(), "nova.jpg", "image/jpeg", newBytes));

		assertThat(t1InsideStorage.await(10, TimeUnit.SECONDS)).isTrue();

		Future<HttpResponse<String>> deleteFuture = executor.submit(() ->
				deletePhoto(adminTwoSession, member.getId()));

		waitUntilLockContentionObserved();
		assertThat(deleteFuture.isDone()).isFalse();

		releaseT1.countDown();

		HttpResponse<String> uploadResponse = uploadFuture.get(10, TimeUnit.SECONDS);
		HttpResponse<String> deleteResponse = deleteFuture.get(10, TimeUnit.SECONDS);
		assertThat(uploadResponse.statusCode()).isEqualTo(200);
		assertThat(deleteResponse.statusCode()).isEqualTo(200);

		String uploadedFilename = extractFilename(JsonPath.read(uploadResponse.body(), "$.photoUrl"));
		assertThat((Object) JsonPath.read(deleteResponse.body(), "$.photoUrl")).isNull();

		assertThat(teamMemberRepository.findById(member.getId()).orElseThrow().getPhotoFilename()).isNull();
		assertThat(listStorageFiles()).isEmpty();
		assertPublicPhotoNotFound(initialFilename);
		assertPublicPhotoNotFound(uploadedFilename);

		HttpResponse<String> publicTeamResponse = sendGet("/api/public/team");
		assertThat(publicTeamResponse.statusCode()).isEqualTo(200);
		assertThat((Object) JsonPath.read(publicTeamResponse.body(), "$[0].photoUrl")).isNull();
	}

	@Test
	void shouldKeepDatabaseAndFilesystemConsistentAcrossBarrierSynchronizedContentionRounds() throws Exception {
		TeamMember member = teamMemberRepository.saveAndFlush(
				new TeamMember("Integrante Barreira", TeamMemberCategory.STUDENT, false, true, 1));

		byte[] initialBytes = TestImageFixtures.createSolidPng(100, 100, Color.ORANGE, false);
		assertThat(uploadPhoto(adminOneSession, member.getId(), "base.png", "image/png", initialBytes).statusCode())
				.isEqualTo(200);

		for (int round = 0; round < 3; round++) {
			byte[] bytesA = TestImageFixtures.createJpeg(120 + round, 120 + round, Color.BLUE, Color.WHITE);
			byte[] bytesB = TestImageFixtures.createSolidVp8lWebp(130 + round, 130 + round, 10, 40 + round, 90, 255);

			CyclicBarrier barrier = new CyclicBarrier(2);
			Future<HttpResponse<String>> futureA = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return uploadPhoto(adminOneSession, member.getId(), "r1.jpg", "image/jpeg", bytesA);
			});
			Future<HttpResponse<String>> futureB = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return uploadPhoto(adminTwoSession, member.getId(), "r2.webp", "image/webp", bytesB);
			});

			HttpResponse<String> respA = futureA.get(15, TimeUnit.SECONDS);
			HttpResponse<String> respB = futureB.get(15, TimeUnit.SECONDS);
			assertThat(respA.statusCode()).isEqualTo(200);
			assertThat(respB.statusCode()).isEqualTo(200);

			assertDatabaseAndDiskConsistent(member.getId());
		}

		for (int round = 0; round < 3; round++) {
			byte[] bytesUpload = TestImageFixtures.createSolidPng(110 + round, 110 + round, Color.PINK, false);

			CyclicBarrier barrier = new CyclicBarrier(2);
			Future<HttpResponse<String>> uploadFuture = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return uploadPhoto(adminOneSession, member.getId(), "up.png", "image/png", bytesUpload);
			});
			Future<HttpResponse<String>> deleteFuture = executor.submit(() -> {
				barrier.await(10, TimeUnit.SECONDS);
				return deletePhoto(adminTwoSession, member.getId());
			});

			HttpResponse<String> uploadResp = uploadFuture.get(15, TimeUnit.SECONDS);
			HttpResponse<String> deleteResp = deleteFuture.get(15, TimeUnit.SECONDS);
			assertThat(uploadResp.statusCode()).isEqualTo(200);
			assertThat(deleteResp.statusCode()).isEqualTo(200);

			assertDatabaseAndDiskConsistent(member.getId());
		}
	}

	private void assertDatabaseAndDiskConsistent(Long memberId) throws Exception {
		String persistedFilename = teamMemberRepository.findById(memberId).orElseThrow().getPhotoFilename();
		List<Path> diskFiles = listStorageFiles();
		assertThat(diskFiles)
				.noneMatch(path -> path.getFileName().toString().endsWith(".tmp"));

		HttpResponse<String> publicTeamResponse = sendGet("/api/public/team");
		assertThat(publicTeamResponse.statusCode()).isEqualTo(200);

		if (persistedFilename == null) {
			assertThat(diskFiles).isEmpty();
			assertThat((Object) JsonPath.read(publicTeamResponse.body(), "$[0].photoUrl")).isNull();
		} else {
			assertThat(diskFiles).containsExactly(tempUploadsDir.resolve(persistedFilename));
			assertThat((String) JsonPath.read(publicTeamResponse.body(), "$[0].photoUrl"))
					.isEqualTo("/api/public/media/team/" + persistedFilename);
			assertPublicPhotoDelivered(persistedFilename);
		}
	}

	private void waitUntilLockContentionObserved() {
		long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (System.nanoTime() < deadlineNanos) {
			Integer waitingLocks = jdbcTemplate.queryForObject(
					"""
					SELECT COUNT(*)
					FROM pg_stat_activity
					WHERE datname = current_database()
					  AND pid <> pg_backend_pid()
					  AND state = 'active'
					  AND wait_event_type = 'Lock'
					  AND query ILIKE '%team_members%'
					""",
					Integer.class);
			if (waitingLocks != null && waitingLocks >= 1) {
				return;
			}
			LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(15));
		}
		throw new AssertionError("Contenção de lock no PostgreSQL sobre team_members não foi observada dentro do tempo limite.");
	}

	private List<Path> listStorageFiles() throws IOException {
		try (var stream = Files.list(tempUploadsDir)) {
			return stream.toList();
		}
	}

	private void assertPublicPhotoDelivered(String filename) throws Exception {
		HttpResponse<byte[]> response = httpClient.send(
				HttpRequest.newBuilder(uri("/api/public/media/team/" + filename)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue(HttpHeaders.CONTENT_TYPE))
				.contains(MediaType.IMAGE_JPEG_VALUE);
		byte[] body = response.body();
		assertThat(body.length).isGreaterThan(3);
		assertThat(body[0] & 0xFF).isEqualTo(0xFF);
		assertThat(body[1] & 0xFF).isEqualTo(0xD8);
		assertThat(body[2] & 0xFF).isEqualTo(0xFF);
	}

	private void assertPublicPhotoNotFound(String filename) throws Exception {
		HttpResponse<String> response = sendGet("/api/public/media/team/" + filename);
		assertThat(response.statusCode()).isEqualTo(404);
	}

	private void assertPublicTeamReflectsPhotos(
			Long memberAId,
			String filenameA,
			Long memberBId,
			String filenameB) throws Exception {
		HttpResponse<String> response = sendGet("/api/public/team");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat((String) JsonPath.read(response.body(), "$[0].id")).isEqualTo(String.valueOf(memberAId));
		assertThat((String) JsonPath.read(response.body(), "$[0].photoUrl"))
				.isEqualTo("/api/public/media/team/" + filenameA);
		assertThat((String) JsonPath.read(response.body(), "$[1].id")).isEqualTo(String.valueOf(memberBId));
		assertThat((String) JsonPath.read(response.body(), "$[1].photoUrl"))
				.isEqualTo("/api/public/media/team/" + filenameB);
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

	private HttpResponse<String> uploadPhoto(
			AuthenticatedSession session,
			Long memberId,
			String filename,
			String contentType,
			byte[] bytes) throws Exception {
		String boundary = "----NupeeTestBoundary" + UUID.randomUUID().toString().replace("-", "");
		byte[] multipartBody = buildMultipartBody(boundary, "file", filename, contentType, bytes);

		return httpClient.send(
				HttpRequest.newBuilder(uri("/api/admin/team/" + memberId + "/photo"))
						.header(HttpHeaders.COOKIE, "JSESSIONID=" + session.jsessionId() + "; XSRF-TOKEN=" + session.xsrfToken())
						.header("X-XSRF-TOKEN", session.xsrfToken())
						.header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + boundary)
						.POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody))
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
}
