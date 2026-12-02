package br.edu.nupee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserRepository;
import br.edu.nupee.institutional.InstitutionalInfo;
import br.edu.nupee.institutional.InstitutionalInfoRepository;
import br.edu.nupee.team.TeamMember;
import br.edu.nupee.team.TeamMemberCategory;
import br.edu.nupee.team.TeamMemberRepository;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DatabaseMigrationAndPersistenceIntegrationTest {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private InstitutionalInfoRepository institutionalInfoRepository;

	@Autowired
	private TeamMemberRepository teamMemberRepository;

	@Autowired
	private AdminUserRepository adminUserRepository;

	@Autowired
	private EntityManager entityManager;

	@BeforeEach
	@AfterEach
	void cleanMutableTables() {
		teamMemberRepository.deleteAllInBatch();
		adminUserRepository.deleteAllInBatch();
	}

	@Test
	void flywayShouldApplyV1AndV2AndCreateExpectedTables() {
		List<String> appliedVersions = jdbcTemplate.queryForList(
				"SELECT version FROM flyway_schema_history WHERE success = TRUE ORDER BY installed_rank",
				String.class);
		assertThat(appliedVersions).contains("1", "2");

		List<String> tables = jdbcTemplate.queryForList(
				"""
				SELECT table_name
				FROM information_schema.tables
				WHERE table_schema = 'public'
				  AND table_name IN ('admin_users', 'institutional_info', 'team_members')
				ORDER BY table_name
				""",
				String.class);
		assertThat(tables).containsExactly("admin_users", "institutional_info", "team_members");
	}

	@Test
	void institutionalInfoSingletonShouldBeSeededAndEnforceIdEqualsOne() {
		InstitutionalInfo info = institutionalInfoRepository
				.findById(InstitutionalInfo.SINGLETON_ID)
				.orElseThrow();

		assertThat(info.getId()).isEqualTo(1L);
		assertThat(info.getHeroEyebrow()).isEqualTo("NUPEE • Pesquisa em Endodontia");
		assertThat(info.getHeroDescription()).contains("Núcleo de Pesquisa e Estudos em Endodontia (NUPEE)");
		assertThat(info.getQuoteText()).contains("resultado negativo não é um fracasso");
		assertThat(info.getQuoteAuthor()).isEqualTo("Thomas Edison");
		assertThat(info.getAboutSummary()).contains("Liga de Iniciação Científica em Endodontia");
		assertThat(info.getPartnerName()).isEqualTo("Faculdade Paulo Picanço (FACPP)");
		assertThat(info.getPartnerUrl()).isEqualTo("https://faculdadepaulopicanco.edu.br/");
		assertThat(info.getTeachingDescription()).contains("especialização em Endodontia");
		assertThat(info.getResearchDescription()).contains("novas técnicas, materiais e protocolos clínicos");
		assertThat(info.getExtensionDescription()).contains("extensão universitária em Endodontia");
		assertThat(info.getMission()).contains("Promover excelência em pesquisa, ensino e extensão");
		assertThat(info.getVision()).contains("Ser referência nacional em pesquisa");
		assertThat(info.getValues()).contains("Ética e integridade científica");
		assertThat(info.getObjectives()).contains("Desenvolver pesquisas científicas");
		assertThat(info.getFooterSummary()).contains("Núcleo de Pesquisa e Estudos em Endodontia");
		assertThat(info.getContactEmail()).isEqualTo("nupeefacpp@gmail.com");
		assertThat(info.getInstagramHandle()).isEqualTo("@nupee_facpp");
		assertThat(info.getInstagramUrl()).isEqualTo("https://www.instagram.com/nupee_facpp");
		assertThat(info.getGroupPhotoFilename()).isNull();
		assertThat(info.getCreatedAt()).isNotNull();
		assertThat(info.getUpdatedAt()).isNotNull();

		assertThatThrownBy(() -> jdbcTemplate.update(
				"""
				INSERT INTO institutional_info (
				    id, hero_eyebrow, hero_description, about_summary,
				    partner_name, partner_description, partner_url,
				    teaching_description, research_description, extension_description,
				    mission, vision, institutional_values, objectives,
				    footer_summary, contact_email, instagram_handle, instagram_url
				) VALUES (2, 'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k', 'l', 'm', 'n', 'o', 'p', 'q')
				"""))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void teamMembersShouldSupportOrderingFilteringAndCheckConstraints() {
		TeamMember coordinator = new TeamMember("Coord. B", TeamMemberCategory.FACULTY, true, true, 5);
		TeamMember faculty = new TeamMember("Docente A", TeamMemberCategory.FACULTY, false, true, 1);
		TeamMember studentTieB = new TeamMember("Bruno Lima", TeamMemberCategory.STUDENT, false, true, 2);
		TeamMember studentTieA = new TeamMember("Ana Clara", TeamMemberCategory.STUDENT, false, true, 2);
		TeamMember inactiveStudent = new TeamMember("Egresso Z", TeamMemberCategory.STUDENT, false, false, 0);

		teamMemberRepository.saveAllAndFlush(
				List.of(studentTieB, inactiveStudent, faculty, coordinator, studentTieA));

		List<TeamMember> activeOrdered = teamMemberRepository
				.findAllByActiveTrueOrderByCoordinatorDescDisplayOrderAscNameAsc();
		assertThat(activeOrdered)
				.extracting(TeamMember::getName)
				.containsExactly("Coord. B", "Docente A", "Ana Clara", "Bruno Lima");

		List<TeamMember> allOrdered = teamMemberRepository
				.findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc();
		assertThat(allOrdered)
				.extracting(TeamMember::getName)
				.containsExactly("Coord. B", "Egresso Z", "Docente A", "Ana Clara", "Bruno Lima");

		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO team_members (name, category, is_coordinator) VALUES ('Discente Coord', 'STUDENT', TRUE)"))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO team_members (name, category) VALUES ('Externo', 'VISITOR')"))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO team_members (name, category, display_order) VALUES ('Ordem Negativa', 'STUDENT', -1)"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void adminUsersShouldEnforceCaseInsensitiveUniqueEmailAndRequiredName() {
		AdminUser saved = adminUserRepository.saveAndFlush(
				new AdminUser("Coordenação Admin", "Admin@Nupee.Edu.Br", "$2a$10$hashedvalue", true));

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getEmail()).isEqualTo("admin@nupee.edu.br");
		assertThat(adminUserRepository.existsByEmailIgnoreCase("ADMIN@nupee.edu.br")).isTrue();
		assertThat(adminUserRepository.findByEmailIgnoreCase("ADMIN@NUPEE.EDU.BR")).isPresent();

		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO admin_users (name, email, password_hash) VALUES ('Outro Admin', 'ADMIN@nupee.edu.br', '$2a$10$other')"))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO admin_users (name, email, password_hash) VALUES (NULL, 'semnome@nupee.edu.br', '$2a$10$other')"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void auditingTimestampsShouldSetOnCreateAndOnlyUpdateUpdatedAtOnModify() {
		TeamMember created = teamMemberRepository.saveAndFlush(
				new TeamMember("Docente Auditoria", TeamMemberCategory.FACULTY, false, true, 1));

		assertThat(created.getCreatedAt()).isNotNull();
		assertThat(created.getUpdatedAt()).isNotNull();

		Instant pastTimestamp = Instant.parse("2025-01-10T12:00:00Z");
		jdbcTemplate.update(
				"UPDATE team_members SET created_at = ?, updated_at = ? WHERE id = ?",
				Timestamp.from(pastTimestamp),
				Timestamp.from(pastTimestamp),
				created.getId());
		entityManager.clear();

		TeamMember reloaded = teamMemberRepository.findById(created.getId()).orElseThrow();
		assertThat(reloaded.getCreatedAt()).isEqualTo(pastTimestamp);
		assertThat(reloaded.getUpdatedAt()).isEqualTo(pastTimestamp);

		reloaded.setRole("Pesquisador Colaborador");
		teamMemberRepository.saveAndFlush(reloaded);
		entityManager.clear();

		TeamMember persistedAfterUpdate = teamMemberRepository.findById(created.getId()).orElseThrow();
		assertThat(persistedAfterUpdate.getRole()).isEqualTo("Pesquisador Colaborador");
		assertThat(persistedAfterUpdate.getCreatedAt()).isEqualTo(pastTimestamp);
		assertThat(persistedAfterUpdate.getUpdatedAt()).isAfter(pastTimestamp);
	}
}
