package br.edu.nupee.institutional.dto;

import br.edu.nupee.common.validation.HttpUrl;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InstitutionalContactDto(
		@NotBlank(message = "E-mail institucional é obrigatório")
		@Email(message = "E-mail institucional inválido")
		@Size(max = 255, message = "E-mail institucional deve ter no máximo 255 caracteres")
		String email,

		@NotBlank(message = "Usuário do Instagram é obrigatório")
		@Size(max = 100, message = "Usuário do Instagram deve ter no máximo 100 caracteres")
		String instagramHandle,

		@NotBlank(message = "URL do Instagram é obrigatória")
		@Size(max = 500, message = "URL do Instagram deve ter no máximo 500 caracteres")
		@HttpUrl
		String instagramUrl) {
}
