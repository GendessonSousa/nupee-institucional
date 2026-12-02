package br.edu.nupee.team.dto;

import br.edu.nupee.common.validation.HttpUrl;
import br.edu.nupee.team.TeamMemberCategory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateTeamMemberRequest(
		@NotBlank(message = "Nome do integrante é obrigatório")
		@Size(max = 160, message = "Nome do integrante deve ter no máximo 160 caracteres")
		String name,

		@NotNull(message = "Categoria do integrante é obrigatória")
		TeamMemberCategory category,

		@NotNull(message = "Indicação de coordenação é obrigatória")
		Boolean isCoordinator,

		@Size(max = 160, message = "Cargo ou função deve ter no máximo 160 caracteres")
		String role,

		String bio,

		@Size(max = 500, message = "URL do Currículo Lattes deve ter no máximo 500 caracteres")
		@HttpUrl
		String lattesUrl,

		@NotNull(message = "Status de ativação é obrigatório")
		Boolean active,

		@NotNull(message = "Ordem de exibição é obrigatória")
		@Min(value = 0, message = "Ordem de exibição não pode ser negativa")
		Integer displayOrder) {
}
