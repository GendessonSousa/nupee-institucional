package br.edu.nupee.institutional.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateInstitutionalInfoRequest(
		@NotBlank(message = "Sobretítulo de abertura é obrigatório")
		@Size(max = 120, message = "Sobretítulo de abertura deve ter no máximo 120 caracteres")
		String heroEyebrow,

		@NotBlank(message = "Descrição principal é obrigatória")
		String heroDescription,

		String quoteText,

		@Size(max = 160, message = "Autor da citação deve ter no máximo 160 caracteres")
		String quoteAuthor,

		@NotBlank(message = "Resumo sobre o NUPEE é obrigatório")
		String aboutSummary,

		@NotNull(message = "Dados da instituição parceira são obrigatórios")
		@Valid
		InstitutionalPartnerDto partner,

		@NotBlank(message = "Descrição do eixo Ensino é obrigatória")
		String teachingDescription,

		@NotBlank(message = "Descrição do eixo Pesquisa é obrigatória")
		String researchDescription,

		@NotBlank(message = "Descrição do eixo Extensão é obrigatória")
		String extensionDescription,

		@NotBlank(message = "Missão institucional é obrigatória")
		String mission,

		@NotBlank(message = "Visão institucional é obrigatória")
		String vision,

		@NotBlank(message = "Valores institucionais são obrigatórios")
		String values,

		@NotBlank(message = "Objetivos institucionais são obrigatórios")
		String objectives,

		@NotBlank(message = "Resumo do rodapé é obrigatório")
		String footerSummary,

		@NotNull(message = "Canais de contato são obrigatórios")
		@Valid
		InstitutionalContactDto contact) {
}
