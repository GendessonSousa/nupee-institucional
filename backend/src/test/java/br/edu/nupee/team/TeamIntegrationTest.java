package br.edu.nupee.team;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserPrincipal;
import br.edu.nupee.auth.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TeamIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TeamMemberRepository repository;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private AdminUserPrincipal activeAdmin;

	@BeforeEach
	void setUpAdmin() {
		repository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
		AdminUser admin = adminUserRepository.saveAndFlush(
				new AdminUser("Admin Teste", "admin-team@nupee.edu.br", "$2a$10$hashplaceholder", true));
		activeAdmin = AdminUserPrincipal.from(admin);
	}

	@AfterEach
	void cleanTeamMembers() {
		repository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
	}

	private RequestPostProcessor authenticatedAdmin() {
		return user(activeAdmin);
	}

	@Test
	void createAndGetByIdShouldApplyDefaultsTrimNormalizeAndHidePhotoFilename() throws Exception {
		String body = """
				{
				  "name": "  Ana Ester Teles Castro  ",
				  "category": "STUDENT",
				  "role": "   ",
				  "bio": "  ",
				  "lattesUrl": "   "
				}
				""";

		String createdResponse = mockMvc.perform(post("/api/admin/team")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated())
				.andExpect(header().exists("Location"))
				.andExpect(jsonPath("$.name").value("Ana Ester Teles Castro"))
				.andExpect(jsonPath("$.category").value("STUDENT"))
				.andExpect(jsonPath("$.isCoordinator").value(false))
				.andExpect(jsonPath("$.active").value(true))
				.andExpect(jsonPath("$.displayOrder").value(0))
				.andExpect(jsonPath("$.role").value(nullValue()))
				.andExpect(jsonPath("$.bio").value(nullValue()))
				.andExpect(jsonPath("$.photoUrl").value(nullValue()))
				.andExpect(jsonPath("$.links").value(nullValue()))
				.andExpect(jsonPath("$.photoFilename").doesNotExist())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String createdId = JsonPath.read(createdResponse, "$.id");

		mockMvc.perform(get("/api/admin/team/{id}", createdId)
						.with(authenticatedAdmin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(createdId))
				.andExpect(jsonPath("$.name").value("Ana Ester Teles Castro"))
				.andExpect(jsonPath("$.photoUrl").value(nullValue()))
				.andExpect(jsonPath("$.photoFilename").doesNotExist());

		mockMvc.perform(get("/api/admin/team/999999")
						.with(authenticatedAdmin()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message").value("Integrante não encontrado"))
				.andExpect(jsonPath("$.fieldErrors").isArray())
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void publicAndAdminListingsShouldFilterInactiveAndRespectUnifiedOrdering() throws Exception {
		TeamMember studentTieB = new TeamMember("Bruno Lima", TeamMemberCategory.STUDENT, false, true, 2);
		TeamMember studentTieA = new TeamMember("Ana Clara", TeamMemberCategory.STUDENT, false, true, 2);
		TeamMember faculty = new TeamMember("Docente Colaborador", TeamMemberCategory.FACULTY, false, true, 1);
		TeamMember coordinator = new TeamMember("Prof. Dr. Coordenador", TeamMemberCategory.FACULTY, true, true, 5);
		coordinator.setLattesUrl("http://lattes.cnpq.br/7180781016075353");
		TeamMember inactive = new TeamMember("Discente Inativo", TeamMemberCategory.STUDENT, false, false, 0);

		repository.saveAllAndFlush(List.of(studentTieB, inactive, faculty, coordinator, studentTieA));

		mockMvc.perform(get("/api/public/team"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4))
				.andExpect(jsonPath("$[0].name").value("Prof. Dr. Coordenador"))
				.andExpect(jsonPath("$[0].isCoordinator").value(true))
				.andExpect(jsonPath("$[0].links.lattesUrl").value("http://lattes.cnpq.br/7180781016075353"))
				.andExpect(jsonPath("$[1].name").value("Docente Colaborador"))
				.andExpect(jsonPath("$[2].name").value("Ana Clara"))
				.andExpect(jsonPath("$[3].name").value("Bruno Lima"));

		mockMvc.perform(get("/api/admin/team")
						.with(authenticatedAdmin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(5))
				.andExpect(jsonPath("$[0].name").value("Prof. Dr. Coordenador"))
				.andExpect(jsonPath("$[1].name").value("Discente Inativo"))
				.andExpect(jsonPath("$[1].active").value(false))
				.andExpect(jsonPath("$[2].name").value("Docente Colaborador"))
				.andExpect(jsonPath("$[3].name").value("Ana Clara"))
				.andExpect(jsonPath("$[4].name").value("Bruno Lima"));
	}

	@Test
	void updateShouldModifyMemberPreservePhotoFilenameAndCreatedAtAndExposePhotoUrl() throws Exception {
		TeamMember saved = repository.saveAndFlush(
				new TeamMember("Docente Inicial", TeamMemberCategory.FACULTY, false, true, 2));

		Instant fixedCreatedAt = Instant.parse("2025-01-10T12:00:00Z");
		jdbcTemplate.update(
				"UPDATE team_members SET photo_filename = ?, created_at = ?, updated_at = ? WHERE id = ?",
				"foto-preservada.jpg",
				Timestamp.from(fixedCreatedAt),
				Timestamp.from(fixedCreatedAt),
				saved.getId());

		String updateBody = """
				{
				  "name": "  Prof. Dr. Atualizado  ",
				  "category": "FACULTY",
				  "isCoordinator": true,
				  "role": "  Coordenador e Docente Responsável  ",
				  "bio": "  Linha de pesquisa em Endodontia.  ",
				  "lattesUrl": "  http://lattes.cnpq.br/123456  ",
				  "active": true,
				  "displayOrder": 1
				}
				""";

		mockMvc.perform(put("/api/admin/team/{id}", saved.getId())
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Prof. Dr. Atualizado"))
				.andExpect(jsonPath("$.isCoordinator").value(true))
				.andExpect(jsonPath("$.role").value("Coordenador e Docente Responsável"))
				.andExpect(jsonPath("$.bio").value("Linha de pesquisa em Endodontia."))
				.andExpect(jsonPath("$.links.lattesUrl").value("http://lattes.cnpq.br/123456"))
				.andExpect(jsonPath("$.photoUrl").value("/api/public/media/team/foto-preservada.jpg"))
				.andExpect(jsonPath("$.photoFilename").doesNotExist())
				.andExpect(jsonPath("$.displayOrder").value(1));

		TeamMember persisted = repository.findById(saved.getId()).orElseThrow();
		assertThat(persisted.getPhotoFilename()).isEqualTo("foto-preservada.jpg");
		assertThat(persisted.getCreatedAt()).isEqualTo(fixedCreatedAt);
		assertThat(persisted.getUpdatedAt()).isAfter(fixedCreatedAt);

		mockMvc.perform(put("/api/admin/team/999999")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(updateBody))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message").value("Integrante não encontrado"))
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));
	}

	@Test
	void patchStatusShouldControlPublicVisibilityWhileKeepingAdminVisibility() throws Exception {
		TeamMember member = repository.saveAndFlush(
				new TeamMember("Maria Clara", TeamMemberCategory.STUDENT, false, true, 1));

		mockMvc.perform(patch("/api/admin/team/{id}/status", member.getId())
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"active\": false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));

		mockMvc.perform(get("/api/public/team"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(get("/api/admin/team")
						.with(authenticatedAdmin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].active").value(false));

		mockMvc.perform(patch("/api/admin/team/{id}/status", member.getId())
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"active\": true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(true));

		mockMvc.perform(get("/api/public/team"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void patchReorderShouldUpdateSubsetAtomicallyAndRollbackOnDuplicateOrMissingId() throws Exception {
		TeamMember memberA = repository.saveAndFlush(new TeamMember("Alpha", TeamMemberCategory.STUDENT, false, true, 1));
		TeamMember memberB = repository.saveAndFlush(new TeamMember("Beta", TeamMemberCategory.STUDENT, false, true, 2));
		TeamMember memberC = repository.saveAndFlush(new TeamMember("Gamma", TeamMemberCategory.STUDENT, false, true, 3));

		String partialReorderBody = """
				{
				  "items": [
				    { "id": %d, "displayOrder": 0 },
				    { "id": %d, "displayOrder": 5 }
				  ]
				}
				""".formatted(memberC.getId(), memberA.getId());

		mockMvc.perform(patch("/api/admin/team/reorder")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(partialReorderBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].name").value("Gamma"))
				.andExpect(jsonPath("$[0].displayOrder").value(0))
				.andExpect(jsonPath("$[1].name").value("Beta"))
				.andExpect(jsonPath("$[1].displayOrder").value(2))
				.andExpect(jsonPath("$[2].name").value("Alpha"))
				.andExpect(jsonPath("$[2].displayOrder").value(5));

		String duplicateIdsBody = """
				{
				  "items": [
				    { "id": %d, "displayOrder": 10 },
				    { "id": %d, "displayOrder": 20 }
				  ]
				}
				""".formatted(memberA.getId(), memberA.getId());

		mockMvc.perform(patch("/api/admin/team/reorder")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(duplicateIdsBody))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("IDs duplicados na lista de reordenação"))
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));

		mockMvc.perform(patch("/api/admin/team/reorder")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"items\": [null]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("items[0]"));

		String missingIdBody = """
				{
				  "items": [
				    { "id": %d, "displayOrder": 99 },
				    { "id": 999999, "displayOrder": 1 }
				  ]
				}
				""".formatted(memberC.getId());

		mockMvc.perform(patch("/api/admin/team/reorder")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(missingIdBody))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message").value("Integrante não encontrado para reordenação"))
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));

		assertThat(repository.findById(memberC.getId()).orElseThrow().getDisplayOrder()).isEqualTo(0);
		assertThat(repository.findById(memberB.getId()).orElseThrow().getDisplayOrder()).isEqualTo(2);
		assertThat(repository.findById(memberA.getId()).orElseThrow().getDisplayOrder()).isEqualTo(5);
	}

	@Test
	void createAndUpdateShouldRejectInvalidPayloadsAndStudentCoordinator() throws Exception {
		String studentCoordinatorBody = """
				{
				  "name": "Discente Coordenador",
				  "category": "STUDENT",
				  "isCoordinator": true
				}
				""";

		mockMvc.perform(post("/api/admin/team")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(studentCoordinatorBody))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message")
						.value("Apenas integrantes da categoria FACULTY podem atuar como coordenadores"))
				.andExpect(jsonPath("$.fieldErrors.length()").value(0));

		String over160 = "a".repeat(161);
		String over500Url = "https://lattes.cnpq.br/" + "1".repeat(485);

		for (String invalidPayload : new String[] {
				"""
				{ "name": "   ", "category": "STUDENT" }
				""",
				"""
				{ "name": "%s", "category": "STUDENT" }
				""".formatted(over160),
				"""
				{ "name": "Sem Categoria" }
				""",
				"""
				{ "name": "Categoria Inválida", "category": "VISITOR" }
				""",
				"""
				{ "name": "Cargo Longo", "category": "FACULTY", "role": "%s" }
				""".formatted(over160),
				"""
				{ "name": "Ordem Negativa", "category": "STUDENT", "displayOrder": -1 }
				""",
				"""
				{ "name": "URL FTP", "category": "FACULTY", "lattesUrl": "ftp://lattes.cnpq.br/1" }
				""",
				"""
				{ "name": "URL Sem Protocolo", "category": "FACULTY", "lattesUrl": "lattes.cnpq.br/1" }
				""",
				"""
				{ "name": "URL Longa", "category": "FACULTY", "lattesUrl": "%s" }
				""".formatted(over500Url)
		}) {
			mockMvc.perform(post("/api/admin/team")
							.with(authenticatedAdmin())
							.with(csrf())
							.contentType(MediaType.APPLICATION_JSON)
							.content(invalidPayload))
					.andExpect(status().isBadRequest());
		}

		assertThat(repository.count()).isZero();

		TeamMember saved = repository.saveAndFlush(
				new TeamMember("Integrante Válido", TeamMemberCategory.STUDENT, false, true, 1));

		String missingRequiredPutFields = """
				{
				  "name": "Sem Campos Obrigatórios",
				  "category": "STUDENT"
				}
				""";

		mockMvc.perform(put("/api/admin/team/{id}", saved.getId())
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(missingRequiredPutFields))
				.andExpect(status().isBadRequest());
	}
}
