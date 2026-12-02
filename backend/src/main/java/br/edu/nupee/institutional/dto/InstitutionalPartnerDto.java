package br.edu.nupee.institutional.dto;

import br.edu.nupee.common.validation.HttpUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InstitutionalPartnerDto(
		@NotBlank(message = "Nome da instituição parceira é obrigatório")
		@Size(max = 200, message = "Nome da instituição parceira deve ter no máximo 200 caracteres")
		String name,

		@NotBlank(message = "Descrição da parceria é obrigatória")
		String description,

		@NotBlank(message = "URL da instituição parceira é obrigatória")
		@Size(max = 500, message = "URL da instituição parceira deve ter no máximo 500 caracteres")
		@HttpUrl
		String url) {
}
