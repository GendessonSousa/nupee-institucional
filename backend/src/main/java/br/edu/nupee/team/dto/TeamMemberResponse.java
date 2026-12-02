package br.edu.nupee.team.dto;

import br.edu.nupee.team.TeamMemberCategory;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Contrato de resposta pública e administrativa de integrantes da equipe,
 * compatível com o tipo frontend TeamMember sem expor photoFilename interno.
 */
public record TeamMemberResponse(
		String id,
		String name,
		TeamMemberCategory category,
		@JsonProperty("isCoordinator") boolean isCoordinator,
		String role,
		String bio,
		String photoUrl,
		TeamMemberLinksDto links,
		boolean active,
		int displayOrder) {
}
