package br.edu.nupee.institutional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.edu.nupee.TestcontainersConfiguration;
import br.edu.nupee.auth.AdminUser;
import br.edu.nupee.auth.AdminUserPrincipal;
import br.edu.nupee.auth.AdminUserRepository;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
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
class InstitutionalIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private InstitutionalInfoRepository repository;

	@Autowired
	private AdminUserRepository adminUserRepository;

	private Map<String, Object> baselineSnapshot;
	private AdminUserPrincipal activeAdmin;

	@BeforeEach
	void captureBaseline() {
		baselineSnapshot = jdbcTemplate.queryForMap("SELECT * FROM institutional_info WHERE id = 1");
		adminUserRepository.deleteAllInBatch();
		AdminUser admin = adminUserRepository.saveAndFlush(
				new AdminUser("Admin Teste", "admin-inst@nupee.edu.br", "$2a$10$hashplaceholder", true));
		activeAdmin = AdminUserPrincipal.from(admin);
	}

	@AfterEach
	void restoreBaseline() {
		adminUserRepository.deleteAllInBatch();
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
				baselineSnapshot.get("hero_eyebrow"),
				baselineSnapshot.get("hero_description"),
				baselineSnapshot.get("quote_text"),
				baselineSnapshot.get("quote_author"),
				baselineSnapshot.get("about_summary"),
				baselineSnapshot.get("partner_name"),
				baselineSnapshot.get("partner_description"),
				baselineSnapshot.get("partner_url"),
				baselineSnapshot.get("teaching_description"),
				baselineSnapshot.get("research_description"),
				baselineSnapshot.get("extension_description"),
				baselineSnapshot.get("mission"),
				baselineSnapshot.get("vision"),
				baselineSnapshot.get("institutional_values"),
				baselineSnapshot.get("objectives"),
				baselineSnapshot.get("footer_summary"),
				baselineSnapshot.get("contact_email"),
				baselineSnapshot.get("instagram_handle"),
				baselineSnapshot.get("instagram_url"),
				baselineSnapshot.get("group_photo_filename"),
				baselineSnapshot.get("created_at"),
				baselineSnapshot.get("updated_at"));
	}

	@Test
	void publicGetShouldReturnSeededInfoWithoutExposingGroupPhotoFilename() throws Exception {
		mockMvc.perform(get("/api/public/institutional"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Pesquisa em Endodontia"))
				.andExpect(jsonPath("$.partner.name").value("Faculdade Paulo Picanço (FACPP)"))
				.andExpect(jsonPath("$.pillars.length()").value(3))
				.andExpect(jsonPath("$.pillars[0].index").value("01"))
				.andExpect(jsonPath("$.pillars[0].title").value("Ensino"))
				.andExpect(jsonPath("$.pillars[1].title").value("Pesquisa"))
				.andExpect(jsonPath("$.pillars[2].title").value("Extensão"))
				.andExpect(jsonPath("$.contact.email").value("nupeefacpp@gmail.com"))
				.andExpect(jsonPath("$.contact.instagramHandle").value("@nupee_facpp"))
				.andExpect(jsonPath("$.groupPhotoFilename").doesNotExist());
	}

	@Test
	void adminGetShouldReturnInstitutionalInfoWithoutExposingGroupPhotoFilename() throws Exception {
		mockMvc.perform(get("/api/admin/institutional").with(authenticatedAdmin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Pesquisa em Endodontia"))
				.andExpect(jsonPath("$.contact.instagramUrl").value("https://www.instagram.com/nupee_facpp"))
				.andExpect(jsonPath("$.groupPhotoFilename").doesNotExist());
	}

	@Test
	void adminPutShouldPersistSingletonReflectInPublicGetAndPreserveCreatedAtAndGroupPhoto() throws Exception {
		Instant fixedCreatedAt = Instant.parse("2025-01-10T12:00:00Z");
		jdbcTemplate.update(
				"UPDATE institutional_info SET group_photo_filename = ?, created_at = ?, updated_at = ? WHERE id = 1",
				"foto-grupo-atual.jpeg",
				Timestamp.from(fixedCreatedAt),
				Timestamp.from(fixedCreatedAt));

		String payload = buildPayload(
				"NUPEE • Endodontia Validada",
				"Descrição institucional atualizada para o NUPEE.",
				"A ciência avança com rigor metodológico.",
				"Coordenação NUPEE",
				"Resumo atualizado sobre a atuação do núcleo.",
				"Faculdade Paulo Picanço",
				"Parceria institucional atualizada.",
				"https://faculdadepaulopicanco.edu.br/",
				"Descrição atualizada de ensino.",
				"Descrição atualizada de pesquisa.",
				"Descrição atualizada de extensão.",
				"Missão institucional atualizada.",
				"Visão institucional atualizada.",
				"Valores institucionais atualizados.",
				"Objetivos institucionais atualizados.",
				"Rodapé institucional atualizado.",
				"contato@nupee.edu.br",
				"@nupee_facpp",
				"https://www.instagram.com/nupee_facpp");

		String putBody = mockMvc.perform(put("/api/admin/institutional")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(payload))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Endodontia Validada"))
				.andExpect(jsonPath("$.partner.name").value("Faculdade Paulo Picanço"))
				.andExpect(jsonPath("$.pillars[0].description").value("Descrição atualizada de ensino."))
				.andExpect(jsonPath("$.contact.email").value("contato@nupee.edu.br"))
				.andExpect(jsonPath("$.updatedAt").isNotEmpty())
				.andExpect(jsonPath("$.groupPhotoFilename").doesNotExist())
				.andReturn()
				.getResponse()
				.getContentAsString();

		String getBody = mockMvc.perform(get("/api/public/institutional"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Endodontia Validada"))
				.andExpect(jsonPath("$.mission").value("Missão institucional atualizada."))
				.andExpect(jsonPath("$.contact.email").value("contato@nupee.edu.br"))
				.andReturn()
				.getResponse()
				.getContentAsString();

		Instant putUpdatedAt = Instant.parse(JsonPath.read(putBody, "$.updatedAt"));
		Instant getUpdatedAt = Instant.parse(JsonPath.read(getBody, "$.updatedAt"));

		assertThat(repository.count()).isEqualTo(1L);
		InstitutionalInfo persisted = repository.findById(InstitutionalInfo.SINGLETON_ID).orElseThrow();
		assertThat(persisted.getGroupPhotoFilename()).isEqualTo("foto-grupo-atual.jpeg");
		assertThat(persisted.getCreatedAt()).isEqualTo(fixedCreatedAt);
		assertThat(putUpdatedAt).isAfter(fixedCreatedAt);
		assertThat(putUpdatedAt).isCloseTo(getUpdatedAt, within(1, ChronoUnit.MILLIS));
		assertThat(persisted.getUpdatedAt()).isCloseTo(putUpdatedAt, within(1, ChronoUnit.MILLIS));
	}

	@Test
	void adminPutShouldNormalizeNullAndBlankOptionalFieldsAndTrimRequiredFields() throws Exception {
		String payloadWithNullOptionalAndSpaces = buildPayload(
				"  NUPEE • Espaços Aparados  ",
				"  Descrição principal aparada.  ",
				null,
				null,
				"  Sobre aparado.  ",
				"  FACPP Aparada  ",
				"  Descrição parceira aparada.  ",
				"  https://faculdadepaulopicanco.edu.br/  ",
				"  Ensino aparado.  ",
				"  Pesquisa aparada.  ",
				"  Extensão aparada.  ",
				"  Missão aparada.  ",
				"  Visão aparada.  ",
				"  Valores aparados.  ",
				"  Objetivos aparados.  ",
				"  Rodapé aparado.  ",
				"nupeefacpp@gmail.com",
				"  @nupee_facpp  ",
				"  https://www.instagram.com/nupee_facpp  ");

		mockMvc.perform(put("/api/admin/institutional")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(payloadWithNullOptionalAndSpaces))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Espaços Aparados"))
				.andExpect(jsonPath("$.quoteText").value(nullValue()))
				.andExpect(jsonPath("$.quoteAuthor").value(nullValue()))
				.andExpect(jsonPath("$.partner.name").value("FACPP Aparada"))
				.andExpect(jsonPath("$.partner.url").value("https://faculdadepaulopicanco.edu.br/"))
				.andExpect(jsonPath("$.contact.instagramHandle").value("@nupee_facpp"))
				.andExpect(jsonPath("$.contact.instagramUrl").value("https://www.instagram.com/nupee_facpp"));

		InstitutionalInfo persistedAfterNulls = repository.findById(InstitutionalInfo.SINGLETON_ID).orElseThrow();
		assertThat(persistedAfterNulls.getHeroEyebrow()).isEqualTo("NUPEE • Espaços Aparados");
		assertThat(persistedAfterNulls.getHeroDescription()).isEqualTo("Descrição principal aparada.");
		assertThat(persistedAfterNulls.getAboutSummary()).isEqualTo("Sobre aparado.");
		assertThat(persistedAfterNulls.getPartnerName()).isEqualTo("FACPP Aparada");
		assertThat(persistedAfterNulls.getPartnerUrl()).isEqualTo("https://faculdadepaulopicanco.edu.br/");
		assertThat(persistedAfterNulls.getInstagramHandle()).isEqualTo("@nupee_facpp");
		assertThat(persistedAfterNulls.getQuoteText()).isNull();
		assertThat(persistedAfterNulls.getQuoteAuthor()).isNull();

		String payloadWithBlankOptional = buildPayload(
				"  NUPEE • Opcionais em Branco  ",
				"  Descrição válida.  ",
				"   ",
				"  ",
				"  Sobre válido.  ",
				"  FACPP  ",
				"  Parceria válida.  ",
				"https://faculdadepaulopicanco.edu.br/",
				"  Ensino válido.  ",
				"  Pesquisa válida.  ",
				"  Extensão válida.  ",
				"  Missão válida.  ",
				"  Visão válida.  ",
				"  Valores válidos.  ",
				"  Objetivos válidos.  ",
				"  Rodapé válido.  ",
				"nupeefacpp@gmail.com",
				"@nupee_facpp",
				"https://www.instagram.com/nupee_facpp");

		mockMvc.perform(put("/api/admin/institutional")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(payloadWithBlankOptional))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Opcionais em Branco"))
				.andExpect(jsonPath("$.quoteText").value(nullValue()))
				.andExpect(jsonPath("$.quoteAuthor").value(nullValue()));

		mockMvc.perform(get("/api/public/institutional"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heroEyebrow").value("NUPEE • Opcionais em Branco"))
				.andExpect(jsonPath("$.quoteText").value(nullValue()))
				.andExpect(jsonPath("$.quoteAuthor").value(nullValue()));

		InstitutionalInfo persistedAfterBlanks = repository.findById(InstitutionalInfo.SINGLETON_ID).orElseThrow();
		assertThat(persistedAfterBlanks.getHeroEyebrow()).isEqualTo("NUPEE • Opcionais em Branco");
		assertThat(persistedAfterBlanks.getQuoteText()).isNull();
		assertThat(persistedAfterBlanks.getQuoteAuthor()).isNull();
	}

	@Test
	void adminPutShouldRejectMissingRequiredFieldsAndInvalidEmail() throws Exception {
		String invalidPayload = buildPayload(
				"   ",
				"Descrição",
				null,
				null,
				"Resumo",
				"FACPP",
				"Parceria",
				"https://faculdadepaulopicanco.edu.br/",
				"Ensino",
				"Pesquisa",
				"Extensão",
				"Missão",
				"Visão",
				"Valores",
				"Objetivos",
				"Rodapé",
				"email-invalido",
				"@nupee_facpp",
				"https://www.instagram.com/nupee_facpp");

		mockMvc.perform(put("/api/admin/institutional")
						.with(authenticatedAdmin())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(invalidPayload))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Erro de validação nos dados enviados."))
				.andExpect(jsonPath("$.fieldErrors.length()").value(2))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("contact.email"))
				.andExpect(jsonPath("$.fieldErrors[1].field").value("heroEyebrow"));

		InstitutionalInfo persisted = repository.findById(InstitutionalInfo.SINGLETON_ID).orElseThrow();
		assertThat(persisted.getHeroEyebrow()).isEqualTo("NUPEE • Pesquisa em Endodontia");
		assertThat(persisted.getContactEmail()).isEqualTo("nupeefacpp@gmail.com");
	}

	@Test
	void adminPutShouldRejectNonHttpSchemesAndUrlsWithoutProtocol() throws Exception {
		for (String invalidUrl : new String[] {
				"ftp://faculdadepaulopicanco.edu.br/",
				"javascript:alert(1)",
				"faculdadepaulopicanco.edu.br",
				"https://"
		}) {
			String invalidPayload = buildPayload(
					"NUPEE • Pesquisa em Endodontia",
					"Descrição",
					null,
					null,
					"Resumo",
					"FACPP",
					"Parceria",
					invalidUrl,
					"Ensino",
					"Pesquisa",
					"Extensão",
					"Missão",
					"Visão",
					"Valores",
					"Objetivos",
					"Rodapé",
					"nupeefacpp@gmail.com",
					"@nupee_facpp",
					"https://www.instagram.com/nupee_facpp");

			mockMvc.perform(put("/api/admin/institutional")
							.with(authenticatedAdmin())
							.with(csrf())
							.contentType(MediaType.APPLICATION_JSON)
							.content(invalidPayload))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.timestamp").isNotEmpty())
					.andExpect(jsonPath("$.status").value(400))
					.andExpect(jsonPath("$.fieldErrors[0].field").value("partner.url"));
		}

		InstitutionalInfo persisted = repository.findById(InstitutionalInfo.SINGLETON_ID).orElseThrow();
		assertThat(persisted.getPartnerUrl()).isEqualTo("https://faculdadepaulopicanco.edu.br/");
	}

	@Test
	void adminPutShouldRejectFieldsExceedingDatabaseColumnLengths() throws Exception {
		String over120 = "a".repeat(121);
		String over160 = "b".repeat(161);
		String over200 = "c".repeat(201);
		String over100 = "d".repeat(101);
		String over500 = "https://example.com/" + "e".repeat(485);

		String invalidEyebrow = buildDefaultValidPayloadWith("heroEyebrow", over120);
		String invalidQuoteAuthor = buildDefaultValidPayloadWith("quoteAuthor", over160);
		String invalidPartnerName = buildDefaultValidPayloadWith("partnerName", over200);
		String invalidPartnerUrl = buildDefaultValidPayloadWith("partnerUrl", over500);
		String invalidInstagramHandle = buildDefaultValidPayloadWith("instagramHandle", over100);

		for (String payload : new String[] {
				invalidEyebrow,
				invalidQuoteAuthor,
				invalidPartnerName,
				invalidPartnerUrl,
				invalidInstagramHandle
		}) {
			mockMvc.perform(put("/api/admin/institutional")
							.with(authenticatedAdmin())
							.with(csrf())
							.contentType(MediaType.APPLICATION_JSON)
							.content(payload))
					.andExpect(status().isBadRequest());
		}
	}

	private String buildDefaultValidPayloadWith(String field, String value) {
		return buildPayload(
				"heroEyebrow".equals(field) ? value : "NUPEE • Pesquisa em Endodontia",
				"Descrição",
				"Citação",
				"quoteAuthor".equals(field) ? value : "Autor",
				"Resumo",
				"partnerName".equals(field) ? value : "FACPP",
				"Parceria",
				"partnerUrl".equals(field) ? value : "https://faculdadepaulopicanco.edu.br/",
				"Ensino",
				"Pesquisa",
				"Extensão",
				"Missão",
				"Visão",
				"Valores",
				"Objetivos",
				"Rodapé",
				"nupeefacpp@gmail.com",
				"instagramHandle".equals(field) ? value : "@nupee_facpp",
				"https://www.instagram.com/nupee_facpp");
	}

	private String buildPayload(
			String heroEyebrow,
			String heroDescription,
			String quoteText,
			String quoteAuthor,
			String aboutSummary,
			String partnerName,
			String partnerDescription,
			String partnerUrl,
			String teachingDescription,
			String researchDescription,
			String extensionDescription,
			String mission,
			String vision,
			String values,
			String objectives,
			String footerSummary,
			String contactEmail,
			String instagramHandle,
			String instagramUrl) {
		return """
				{
				  "heroEyebrow": %s,
				  "heroDescription": %s,
				  "quoteText": %s,
				  "quoteAuthor": %s,
				  "aboutSummary": %s,
				  "partner": {
				    "name": %s,
				    "description": %s,
				    "url": %s
				  },
				  "teachingDescription": %s,
				  "researchDescription": %s,
				  "extensionDescription": %s,
				  "mission": %s,
				  "vision": %s,
				  "values": %s,
				  "objectives": %s,
				  "footerSummary": %s,
				  "contact": {
				    "email": %s,
				    "instagramHandle": %s,
				    "instagramUrl": %s
				  }
				}
				""".formatted(
				jsonString(heroEyebrow),
				jsonString(heroDescription),
				jsonString(quoteText),
				jsonString(quoteAuthor),
				jsonString(aboutSummary),
				jsonString(partnerName),
				jsonString(partnerDescription),
				jsonString(partnerUrl),
				jsonString(teachingDescription),
				jsonString(researchDescription),
				jsonString(extensionDescription),
				jsonString(mission),
				jsonString(vision),
				jsonString(values),
				jsonString(objectives),
				jsonString(footerSummary),
				jsonString(contactEmail),
				jsonString(instagramHandle),
				jsonString(instagramUrl));
	}

	private RequestPostProcessor authenticatedAdmin() {
		return user(activeAdmin);
	}

	private String jsonString(String value) {
		if (value == null) {
			return "null";
		}
		return "\"" + value
				.replace("\\", "\\\\")
				.replace("\"", "\\\"")
				.replace("\n", "\\n")
				.replace("\r", "\\r") + "\"";
	}
}
