package br.edu.nupee.institutional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.edu.nupee.institutional.dto.InstitutionalContactDto;
import br.edu.nupee.institutional.dto.InstitutionalInfoResponse;
import br.edu.nupee.institutional.dto.InstitutionalPartnerDto;
import br.edu.nupee.institutional.dto.UpdateInstitutionalInfoRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class InstitutionalServiceTest {

	@Mock
	private InstitutionalInfoRepository repository;

	@InjectMocks
	private InstitutionalService service;

	@Test
	void getInstitutionalInfoShouldMapEntityAndPillars() {
		InstitutionalInfo entity = buildSeedEntity();
		when(repository.findById(InstitutionalInfo.SINGLETON_ID)).thenReturn(Optional.of(entity));

		InstitutionalInfoResponse response = service.getInstitutionalInfo();

		assertThat(response.heroEyebrow()).isEqualTo("NUPEE • Pesquisa em Endodontia");
		assertThat(response.partner().name()).isEqualTo("Faculdade Paulo Picanço (FACPP)");
		assertThat(response.pillars()).hasSize(3);
		assertThat(response.pillars().get(0).index()).isEqualTo("01");
		assertThat(response.pillars().get(0).title()).isEqualTo("Ensino");
		assertThat(response.pillars().get(0).description()).isEqualTo("Texto Ensino");
		assertThat(response.pillars().get(1).title()).isEqualTo("Pesquisa");
		assertThat(response.pillars().get(2).title()).isEqualTo("Extensão");
		assertThat(response.contact().email()).isEqualTo("nupeefacpp@gmail.com");
	}

	@Test
	void getInstitutionalInfoShouldThrowNotFoundWhenSingletonDoesNotExist() {
		when(repository.findById(InstitutionalInfo.SINGLETON_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getInstitutionalInfo())
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void updateInstitutionalInfoShouldTrimFieldsNormalizeBlankOptionalAndPreserveGroupPhotoFilename() {
		InstitutionalInfo existing = buildSeedEntity();
		existing.setGroupPhotoFilename("foto-coletiva-preservada.jpeg");

		when(repository.findById(InstitutionalInfo.SINGLETON_ID)).thenReturn(Optional.of(existing));
		when(repository.saveAndFlush(existing)).thenReturn(existing);

		UpdateInstitutionalInfoRequest request = new UpdateInstitutionalInfoRequest(
				"  NUPEE Atualizado  ",
				"  Nova descrição hero  ",
				"   ",
				"  ",
				"  Novo sobre  ",
				new InstitutionalPartnerDto(
						"  FACPP Atualizada  ",
						"  Descrição parceira  ",
						"  https://faculdadepaulopicanco.edu.br/  "),
				"  Ensino atualizado  ",
				"  Pesquisa atualizada  ",
				"  Extensão atualizada  ",
				"  Missão atualizada  ",
				"  Visão atualizada  ",
				"  Valores atualizados  ",
				"  Objetivos atualizados  ",
				"  Rodapé atualizado  ",
				new InstitutionalContactDto(
						"  contato@nupee.edu.br  ",
						"  @nupee_oficial  ",
						"  https://www.instagram.com/nupee_oficial  "));

		InstitutionalInfoResponse response = service.updateInstitutionalInfo(request);

		verify(repository).saveAndFlush(existing);
		assertThat(existing.getId()).isEqualTo(InstitutionalInfo.SINGLETON_ID);
		assertThat(existing.getGroupPhotoFilename()).isEqualTo("foto-coletiva-preservada.jpeg");
		assertThat(existing.getQuoteText()).isNull();
		assertThat(existing.getQuoteAuthor()).isNull();
		assertThat(response.heroEyebrow()).isEqualTo("NUPEE Atualizado");
		assertThat(response.quoteText()).isNull();
		assertThat(response.quoteAuthor()).isNull();
		assertThat(response.partner().name()).isEqualTo("FACPP Atualizada");
		assertThat(response.pillars().get(1).description()).isEqualTo("Pesquisa atualizada");
		assertThat(response.contact().email()).isEqualTo("contato@nupee.edu.br");
	}

	@Test
	void updateInstitutionalInfoShouldThrowNotFoundAndNeverSaveWhenSingletonIsMissing() {
		when(repository.findById(InstitutionalInfo.SINGLETON_ID)).thenReturn(Optional.empty());

		UpdateInstitutionalInfoRequest request = new UpdateInstitutionalInfoRequest(
				"Eyebrow",
				"Hero",
				null,
				null,
				"About",
				new InstitutionalPartnerDto("FACPP", "Desc", "https://faculdadepaulopicanco.edu.br/"),
				"Ensino",
				"Pesquisa",
				"Extensão",
				"Missão",
				"Visão",
				"Valores",
				"Objetivos",
				"Footer",
				new InstitutionalContactDto("nupeefacpp@gmail.com", "@nupee_facpp", "https://www.instagram.com/nupee_facpp"));

		assertThatThrownBy(() -> service.updateInstitutionalInfo(request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.NOT_FOUND));

		verify(repository, never()).saveAndFlush(any());
	}

	private InstitutionalInfo buildSeedEntity() {
		InstitutionalInfo entity = new InstitutionalInfo();
		entity.setHeroEyebrow("NUPEE • Pesquisa em Endodontia");
		entity.setHeroDescription("Descrição Hero");
		entity.setQuoteText("Citação");
		entity.setQuoteAuthor("Thomas Edison");
		entity.setAboutSummary("Sobre");
		entity.setPartnerName("Faculdade Paulo Picanço (FACPP)");
		entity.setPartnerDescription("Parceria");
		entity.setPartnerUrl("https://faculdadepaulopicanco.edu.br/");
		entity.setTeachingDescription("Texto Ensino");
		entity.setResearchDescription("Texto Pesquisa");
		entity.setExtensionDescription("Texto Extensão");
		entity.setMission("Missão");
		entity.setVision("Visão");
		entity.setValues("Valores");
		entity.setObjectives("Objetivos");
		entity.setFooterSummary("Rodapé");
		entity.setContactEmail("nupeefacpp@gmail.com");
		entity.setInstagramHandle("@nupee_facpp");
		entity.setInstagramUrl("https://www.instagram.com/nupee_facpp");
		return entity;
	}
}
