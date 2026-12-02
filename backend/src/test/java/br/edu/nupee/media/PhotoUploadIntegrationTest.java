package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserPrincipal;
import br.edu.nupee.auth.AdminUserRepository;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.MultipartConfigElement;
import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PhotoUploadIntegrationTest {

	@TempDir
	static Path tempUploadsDir;

	@DynamicPropertySource
	static void configureStorage(DynamicPropertyRegistry registry) {
		registry.add("nupee.storage.photos.team-dir", () -> tempUploadsDir.toString());
		registry.add("nupee.storage.photos.max-file-size-bytes", () -> "51200");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TeamMemberRepository repository;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private MultipartConfigElement multipartConfigElement;

	private AdminUserPrincipal activeAdmin;

	@BeforeEach
	void setUp() throws IOException {
		cleanUp();
		AdminUser admin = adminUserRepository.saveAndFlush(
				new AdminUser("Admin Foto", "admin-photo@nupee.edu.br", "$2a$10$hashplaceholder", true));
		activeAdmin = AdminUserPrincipal.from(admin);
	}

	@AfterEach
	void cleanUp() throws IOException {
		repository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
		try (var files = Files.list(tempUploadsDir)) {
			for (Path path : files.toList()) {
				Files.deleteIfExists(path);
			}
		}
	}

	private RequestPostProcessor authenticatedAdmin() {
		return user(activeAdmin);
	}

	@Test
	void shouldUploadReplaceServePubliclyAndDeletePhotosForJpegPngAndWebp() throws Exception {
		TeamMember member = repository.saveAndFlush(
				new TeamMember("Dra. Marina Souza", TeamMemberCategory.FACULTY, true, true, 1));

		byte[] pngBytes = TestImageFixtures.createSolidPng(300, 300, new Color(0, 128, 255, 180), true);
		MockMultipartFile pngUpload = new MockMultipartFile("file", "../../evil.png", "image/png", pngBytes);

		String firstResponse = mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(pngUpload)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.photoUrl").isString())
				.andExpect(jsonPath("$.photoFilename").doesNotExist())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String firstPhotoUrl = JsonPath.read(firstResponse, "$.photoUrl");
		assertThat(firstPhotoUrl).startsWith("/api/public/media/team/").endsWith(".jpg");
		String firstFilename = firstPhotoUrl.substring("/api/public/media/team/".length());
		assertThat(firstFilename).doesNotContain("evil");
		assertThat(Files.exists(tempUploadsDir.resolve(firstFilename))).isTrue();

		mockMvc.perform(get("/api/public/team"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].photoUrl").value(firstPhotoUrl));

		byte[] deliveredBytes = mockMvc.perform(get(firstPhotoUrl))
				.andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_JPEG))
				.andExpect(header().string("Cache-Control", containsString("immutable")))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andReturn()
				.getResponse()
				.getContentAsByteArray();

		assertThat(deliveredBytes[0] & 0xFF).isEqualTo(0xFF);
		assertThat(deliveredBytes[1] & 0xFF).isEqualTo(0xD8);
		assertThat(deliveredBytes[2] & 0xFF).isEqualTo(0xFF);

		// Substituição por WEBP -> novo UUID .jpg e remoção física da foto anterior
		byte[] webpBytes = TestImageFixtures.createSolidVp8lWebp(160, 160, 40, 80, 120, 255);
		MockMultipartFile webpUpload = new MockMultipartFile("file", "avatar.webp", "image/webp", webpBytes);

		String secondResponse = mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(webpUpload)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String secondPhotoUrl = JsonPath.read(secondResponse, "$.photoUrl");
		String secondFilename = secondPhotoUrl.substring("/api/public/media/team/".length());
		assertThat(secondFilename).isNotEqualTo(firstFilename);
		assertThat(Files.exists(tempUploadsDir.resolve(firstFilename))).isFalse();
		assertThat(Files.exists(tempUploadsDir.resolve(secondFilename))).isTrue();

		// Substituição por JPEG
		byte[] jpegBytes = TestImageFixtures.createJpeg(200, 200, Color.BLACK, Color.WHITE);
		MockMultipartFile jpegUpload = new MockMultipartFile("file", "retrato.jpeg", "image/jpeg", jpegBytes);

		String thirdResponse = mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(jpegUpload)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String thirdPhotoUrl = JsonPath.read(thirdResponse, "$.photoUrl");
		String thirdFilename = thirdPhotoUrl.substring("/api/public/media/team/".length());
		assertThat(Files.exists(tempUploadsDir.resolve(secondFilename))).isFalse();
		assertThat(Files.exists(tempUploadsDir.resolve(thirdFilename))).isTrue();

		// Exclusão da foto e idempotência
		mockMvc.perform(delete("/api/admin/team/{id}/photo", member.getId())
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.photoUrl").value(nullValue()));

		assertThat(repository.findById(member.getId()).orElseThrow().getPhotoFilename()).isNull();
		assertThat(Files.exists(tempUploadsDir.resolve(thirdFilename))).isFalse();

		mockMvc.perform(delete("/api/admin/team/{id}/photo", member.getId())
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.photoUrl").value(nullValue()));
	}

	@Test
	void shouldRejectInvalidFilesOversizedPayloadsMissingMembersAndPathTraversal() throws Exception {
		TeamMember member = repository.saveAndFlush(
				new TeamMember("Carlos Discente", TeamMemberCategory.STUDENT, false, true, 2));

		byte[] validPng = TestImageFixtures.createSolidPng(100, 100, Color.BLUE, false);
		MockMultipartFile validFile = new MockMultipartFile("file", "ok.png", "image/png", validPng);
		String validResponse = mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(validFile)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		String originalFilename = ((String) JsonPath.read(validResponse, "$.photoUrl"))
				.substring("/api/public/media/team/".length());

		// Arquivo adulterado disfarçado de JPEG
		MockMultipartFile disguised = new MockMultipartFile(
				"file",
				"fake.jpg",
				"image/jpeg",
				"<svg onload=alert(1)/>".getBytes(StandardCharsets.UTF_8));
		mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(disguised)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.fieldErrors").isArray());

		// Acima do limite configurado (51200 bytes) -> 413
		MockMultipartFile oversized = new MockMultipartFile("file", "big.jpg", "image/jpeg", new byte[60_000]);
		mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(oversized)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(413))
				.andExpect(jsonPath("$.fieldErrors").isArray());

		// Parte obrigatória ausente -> 400
		mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("file"));

		// Foto original permanece intacta
		assertThat(repository.findById(member.getId()).orElseThrow().getPhotoFilename()).isEqualTo(originalFilename);
		try (var files = Files.list(tempUploadsDir)) {
			assertThat(files.toList()).containsExactly(tempUploadsDir.resolve(originalFilename));
		}

		// Integrante inexistente no upload e na exclusão -> 404 sem gravar arquivo
		mockMvc.perform(multipart("/api/admin/team/999999/photo")
						.file(validFile)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404));
		mockMvc.perform(delete("/api/admin/team/999999/photo")
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404));

		try (var files = Files.list(tempUploadsDir)) {
			assertThat(files.toList()).hasSize(1);
		}

		// Entrega pública: UUID inexistente (404) e nome inválido / path traversal (400)
		mockMvc.perform(get("/api/public/media/team/550e8400-e29b-41d4-a716-446655440000.jpg"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(content().string(not(containsString(tempUploadsDir.toString()))));

		mockMvc.perform(get("/api/public/media/team/..%2Fapplication.yml"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(content().string(not(containsString(tempUploadsDir.toString()))));

		mockMvc.perform(get("/api/public/media/team/arquivo-invalido.png"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400));
	}

	@Test
	void shouldRemoveNewFileAndKeepOldPhotoWhenDatabaseCommitFails() throws Exception {
		TeamMember member = repository.saveAndFlush(
				new TeamMember("Docente Rollback", TeamMemberCategory.FACULTY, false, true, 1));

		byte[] initialPng = TestImageFixtures.createSolidPng(100, 100, Color.GRAY, false);
		MockMultipartFile initialUpload = new MockMultipartFile("file", "inicial.png", "image/png", initialPng);
		String initialResponse = mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
						.file(initialUpload)
						.with(authenticatedAdmin())
						.with(csrf()))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		String originalFilename = ((String) JsonPath.read(initialResponse, "$.photoUrl"))
				.substring("/api/public/media/team/".length());

		jdbcTemplate.execute("""
				CREATE OR REPLACE FUNCTION fail_team_photo_commit() RETURNS trigger AS $$
				BEGIN
				    RAISE EXCEPTION 'Simulated commit failure';
				END;
				$$ LANGUAGE plpgsql;
				""");
		jdbcTemplate.execute("""
				CREATE CONSTRAINT TRIGGER trg_fail_team_photo_commit
				AFTER UPDATE OF photo_filename ON team_members
				DEFERRABLE INITIALLY DEFERRED
				FOR EACH ROW
				EXECUTE FUNCTION fail_team_photo_commit();
				""");

		try {
			byte[] replacementJpeg = TestImageFixtures.createJpeg(120, 120, Color.RED, Color.YELLOW);
			MockMultipartFile replacementUpload = new MockMultipartFile(
					"file",
					"nova.jpg",
					"image/jpeg",
					replacementJpeg);

			mockMvc.perform(multipart("/api/admin/team/{id}/photo", member.getId())
							.file(replacementUpload)
							.with(authenticatedAdmin())
							.with(csrf()))
					.andExpect(status().isInternalServerError())
					.andExpect(jsonPath("$.timestamp").isNotEmpty())
					.andExpect(jsonPath("$.status").value(500))
					.andExpect(jsonPath("$.message")
							.value("Ocorreu um erro interno inesperado. Tente novamente mais tarde."))
					.andExpect(jsonPath("$.fieldErrors").isArray())
					.andExpect(content().string(not(containsString("Simulated commit failure"))))
					.andExpect(content().string(not(containsString("fail_team_photo_commit"))));

			mockMvc.perform(delete("/api/admin/team/{id}/photo", member.getId())
						.with(authenticatedAdmin())
						.with(csrf()))
					.andExpect(status().isInternalServerError())
					.andExpect(jsonPath("$.status").value(500));
		} finally {
			jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_fail_team_photo_commit ON team_members;");
			jdbcTemplate.execute("DROP FUNCTION IF EXISTS fail_team_photo_commit();");
		}

		// Banco manteve a foto original e o arquivo compensado foi removido do disco
		assertThat(repository.findById(member.getId()).orElseThrow().getPhotoFilename()).isEqualTo(originalFilename);
		List<Path> remainingFiles;
		try (var files = Files.list(tempUploadsDir)) {
			remainingFiles = files.toList();
		}
		assertThat(remainingFiles).containsExactly(tempUploadsDir.resolve(originalFilename));
	}

	@Test
	void shouldKeepMultipartConfigCoherentWithPhotoMaxFileSizeBytes() {
		assertThat(multipartConfigElement.getMaxFileSize()).isEqualTo(51_200L);
		assertThat(multipartConfigElement.getMaxRequestSize())
				.isEqualTo(51_200L + MultipartStorageConfiguration.MULTIPART_OVERHEAD_BYTES);
	}
}
