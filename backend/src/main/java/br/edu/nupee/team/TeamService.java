package br.edu.nupee.team;

import br.edu.nupee.team.dto.CreateTeamMemberRequest;
import br.edu.nupee.team.dto.ReorderTeamMembersRequest;
import br.edu.nupee.team.dto.TeamMemberLinksDto;
import br.edu.nupee.team.dto.TeamMemberResponse;
import br.edu.nupee.team.dto.UpdateTeamMemberRequest;
import br.edu.nupee.team.dto.UpdateTeamMemberStatusRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeamService {

	private final TeamMemberRepository repository;

	public TeamService(TeamMemberRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true)
	public List<TeamMemberResponse> getPublicTeam() {
		return repository.findAllByActiveTrueOrderByCoordinatorDescDisplayOrderAscNameAsc()
				.stream()
				.map(this::toResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<TeamMemberResponse> getAdminTeam() {
		return repository.findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc()
				.stream()
				.map(this::toResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public TeamMemberResponse getById(Long id) {
		return toResponse(findMember(id));
	}

	@Transactional
	public TeamMemberResponse create(CreateTeamMemberRequest request) {
		boolean coordinator = Boolean.TRUE.equals(request.isCoordinator());
		boolean active = request.active() == null || request.active();
		int displayOrder = request.displayOrder() == null ? 0 : request.displayOrder();

		TeamMember member = new TeamMember();
		applyMemberFields(
				member,
				request.name(),
				request.category(),
				coordinator,
				request.role(),
				request.bio(),
				request.lattesUrl(),
				active,
				displayOrder);

		TeamMember saved = repository.saveAndFlush(member);
		return toResponse(saved);
	}

	@Transactional
	public TeamMemberResponse update(Long id, UpdateTeamMemberRequest request) {
		TeamMember member = findMember(id);

		applyMemberFields(
				member,
				request.name(),
				request.category(),
				request.isCoordinator(),
				request.role(),
				request.bio(),
				request.lattesUrl(),
				request.active(),
				request.displayOrder());

		TeamMember saved = repository.saveAndFlush(member);
		return toResponse(saved);
	}

	@Transactional
	public TeamMemberResponse updateStatus(Long id, UpdateTeamMemberStatusRequest request) {
		TeamMember member = findMember(id);
		member.setActive(request.active());

		TeamMember saved = repository.saveAndFlush(member);
		return toResponse(saved);
	}

	@Transactional
	public List<TeamMemberResponse> reorder(ReorderTeamMembersRequest request) {
		Map<Long, Integer> orderByMemberId = new LinkedHashMap<>();
		for (ReorderTeamMembersRequest.TeamMemberOrderItem item : request.items()) {
			if (orderByMemberId.put(item.id(), item.displayOrder()) != null) {
				throw new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						"IDs duplicados na lista de reordenação");
			}
		}

		List<TeamMember> members = repository.findAllById(orderByMemberId.keySet());
		if (members.size() != orderByMemberId.size()) {
			throw new ResponseStatusException(
					HttpStatus.NOT_FOUND,
					"Integrante não encontrado para reordenação");
		}

		for (TeamMember member : members) {
			member.setDisplayOrder(orderByMemberId.get(member.getId()));
		}

		repository.saveAllAndFlush(members);
		return repository.findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc()
				.stream()
				.map(this::toResponse)
				.toList();
	}

	private TeamMember findMember(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(
						HttpStatus.NOT_FOUND,
						"Integrante não encontrado"));
	}

	private void applyMemberFields(
			TeamMember member,
			String name,
			TeamMemberCategory category,
			boolean coordinator,
			String role,
			String bio,
			String lattesUrl,
			boolean active,
			int displayOrder) {
		if (coordinator && category != TeamMemberCategory.FACULTY) {
			throw new ResponseStatusException(
					HttpStatus.BAD_REQUEST,
					"Apenas integrantes da categoria FACULTY podem atuar como coordenadores");
		}

		member.setName(name.trim());
		member.setCategory(category);
		member.setCoordinator(coordinator);
		member.setRole(normalizeOptional(role));
		member.setBio(normalizeOptional(bio));
		member.setLattesUrl(normalizeOptional(lattesUrl));
		member.setActive(active);
		member.setDisplayOrder(displayOrder);
	}

	private String normalizeOptional(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private TeamMemberResponse toResponse(TeamMember member) {
		TeamMemberLinksDto links = member.getLattesUrl() == null
				? null
				: new TeamMemberLinksDto(member.getLattesUrl());

		return new TeamMemberResponse(
				String.valueOf(member.getId()),
				member.getName(),
				member.getCategory(),
				member.isCoordinator(),
				member.getRole(),
				member.getBio(),
				null,
				links,
				member.isActive(),
				member.getDisplayOrder());
	}
}
