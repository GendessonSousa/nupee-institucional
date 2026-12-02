package br.edu.nupee.team;

import br.edu.nupee.team.dto.CreateTeamMemberRequest;
import br.edu.nupee.team.dto.ReorderTeamMembersRequest;
import br.edu.nupee.team.dto.TeamMemberResponse;
import br.edu.nupee.team.dto.UpdateTeamMemberRequest;
import br.edu.nupee.team.dto.UpdateTeamMemberStatusRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Endpoints administrativos para gestão de integrantes da equipe (Issue #11).
 *
 * <p><strong>Aviso de segurança:</strong> este controller ainda não possui autenticação nem
 * autorização configuradas e não deve ser exposto em produção antes da implementação da
 * segurança prevista na Issue #15.
 */
@RestController
@RequestMapping("/api/admin/team")
public class AdminTeamController {

	private final TeamService teamService;

	public AdminTeamController(TeamService teamService) {
		this.teamService = teamService;
	}

	@GetMapping
	public List<TeamMemberResponse> getAdminTeam() {
		return teamService.getAdminTeam();
	}

	@GetMapping("/{id}")
	public TeamMemberResponse getById(@PathVariable Long id) {
		return teamService.getById(id);
	}

	@PostMapping
	public ResponseEntity<TeamMemberResponse> create(@Valid @RequestBody CreateTeamMemberRequest request) {
		TeamMemberResponse created = teamService.create(request);
		return ResponseEntity.created(URI.create("/api/admin/team/" + created.id())).body(created);
	}

	@PutMapping("/{id}")
	public TeamMemberResponse update(
			@PathVariable Long id,
			@Valid @RequestBody UpdateTeamMemberRequest request) {
		return teamService.update(id, request);
	}

	@PatchMapping("/{id}/status")
	public TeamMemberResponse updateStatus(
			@PathVariable Long id,
			@Valid @RequestBody UpdateTeamMemberStatusRequest request) {
		return teamService.updateStatus(id, request);
	}

	@PatchMapping("/reorder")
	public List<TeamMemberResponse> reorder(@Valid @RequestBody ReorderTeamMembersRequest request) {
		return teamService.reorder(request);
	}

	@PostMapping(path = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public TeamMemberResponse uploadPhoto(
			@PathVariable Long id,
			@RequestParam("file") MultipartFile file) {
		return teamService.uploadPhoto(id, file);
	}

	@DeleteMapping("/{id}/photo")
	public TeamMemberResponse deletePhoto(@PathVariable Long id) {
		return teamService.deletePhoto(id);
	}
}
