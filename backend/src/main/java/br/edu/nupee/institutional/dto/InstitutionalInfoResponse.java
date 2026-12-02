package br.edu.nupee.institutional.dto;

import java.time.Instant;
import java.util.List;

/**
 * Contrato de resposta pública e administrativa das informações institucionais,
 * compatível com o tipo frontend InstitutionalInfo sem expor detalhes internos de armazenamento.
 */
public record InstitutionalInfoResponse(
		String heroEyebrow,
		String heroDescription,
		String quoteText,
		String quoteAuthor,
		String aboutSummary,
		InstitutionalPartnerDto partner,
		List<PillarItemDto> pillars,
		String mission,
		String vision,
		String values,
		String objectives,
		String footerSummary,
		InstitutionalContactDto contact,
		Instant updatedAt) {
}
