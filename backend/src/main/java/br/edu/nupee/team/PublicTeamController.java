package br.edu.nupee.team;

import br.edu.nupee.team.dto.TeamMemberResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/team")
public class PublicTeamController {

	private final TeamService teamService;

	public PublicTeamController(TeamService teamService) {
		this.teamService = teamService;
	}

	@GetMapping
	public List<TeamMemberResponse> getPublicTeam() {
		return teamService.getPublicTeam();
	}
}
