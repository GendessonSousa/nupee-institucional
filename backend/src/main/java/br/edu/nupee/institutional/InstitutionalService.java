package br.edu.nupee.institutional;

import br.edu.nupee.institutional.dto.InstitutionalContactDto;
import br.edu.nupee.institutional.dto.InstitutionalInfoResponse;
import br.edu.nupee.institutional.dto.InstitutionalPartnerDto;
import br.edu.nupee.institutional.dto.PillarItemDto;
import br.edu.nupee.institutional.dto.UpdateInstitutionalInfoRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InstitutionalService {

	private final InstitutionalInfoRepository repository;

	public InstitutionalService(InstitutionalInfoRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public InstitutionalInfoResponse getInstitutionalInfo() {
		return toResponse(findSingleton());
	}

	@Transactional
	public InstitutionalInfoResponse updateInstitutionalInfo(UpdateInstitutionalInfoRequest request) {
		InstitutionalInfo info = findSingleton();

		info.setHeroEyebrow(request.heroEyebrow().trim());
		info.setHeroDescription(request.heroDescription().trim());
		info.setQuoteText(normalizeOptional(request.quoteText()));
		info.setQuoteAuthor(normalizeOptional(request.quoteAuthor()));
		info.setAboutSummary(request.aboutSummary().trim());

		info.setPartnerName(request.partner().name().trim());
		info.setPartnerDescription(request.partner().description().trim());
		info.setPartnerUrl(request.partner().url().trim());

		info.setTeachingDescription(request.teachingDescription().trim());
		info.setResearchDescription(request.researchDescription().trim());
		info.setExtensionDescription(request.extensionDescription().trim());

		info.setMission(request.mission().trim());
		info.setVision(request.vision().trim());
		info.setValues(request.values().trim());
		info.setObjectives(request.objectives().trim());
		info.setFooterSummary(request.footerSummary().trim());

		info.setContactEmail(request.contact().email().trim());
		info.setInstagramHandle(request.contact().instagramHandle().trim());
		info.setInstagramUrl(request.contact().instagramUrl().trim());

		InstitutionalInfo saved = repository.saveAndFlush(info);
		return toResponse(saved);
	}

	private InstitutionalInfo findSingleton() {
		return repository.findById(InstitutionalInfo.SINGLETON_ID)
				.orElseThrow(() -> new ResponseStatusException(
						HttpStatus.NOT_FOUND,
						"Informações institucionais não encontradas"));
	}

	private String normalizeOptional(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private InstitutionalInfoResponse toResponse(InstitutionalInfo info) {
		InstitutionalPartnerDto partner = new InstitutionalPartnerDto(
				info.getPartnerName(),
				info.getPartnerDescription(),
				info.getPartnerUrl());

		List<PillarItemDto> pillars = List.of(
				new PillarItemDto("01", "Ensino", info.getTeachingDescription()),
				new PillarItemDto("02", "Pesquisa", info.getResearchDescription()),
				new PillarItemDto("03", "Extensão", info.getExtensionDescription()));

		InstitutionalContactDto contact = new InstitutionalContactDto(
				info.getContactEmail(),
				info.getInstagramHandle(),
				info.getInstagramUrl());

		return new InstitutionalInfoResponse(
				info.getHeroEyebrow(),
				info.getHeroDescription(),
				info.getQuoteText(),
				info.getQuoteAuthor(),
				info.getAboutSummary(),
				partner,
				pillars,
				info.getMission(),
				info.getVision(),
				info.getValues(),
				info.getObjectives(),
				info.getFooterSummary(),
				contact,
				info.getUpdatedAt());
	}
}
