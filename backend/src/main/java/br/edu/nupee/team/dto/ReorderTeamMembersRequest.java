package br.edu.nupee.team.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record ReorderTeamMembersRequest(
		@NotEmpty(message = "Lista de ordenação não pode ser vazia")
		List<@NotNull(message = "Item de ordenação não pode ser nulo") @Valid TeamMemberOrderItem> items) {

	public record TeamMemberOrderItem(
			@NotNull(message = "ID do integrante é obrigatório")
			Long id,

			@NotNull(message = "Ordem de exibição é obrigatória")
			@Min(value = 0, message = "Ordem de exibição não pode ser negativa")
			Integer displayOrder) {
	}
}
