package br.edu.nupee.team.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateTeamMemberStatusRequest(
		@NotNull(message = "Status de ativação é obrigatório")
		Boolean active) {
}
