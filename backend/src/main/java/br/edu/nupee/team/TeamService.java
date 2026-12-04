package br.edu.nupee.team;

import br.edu.nupee.common.exception.BusinessValidationException;
import br.edu.nupee.common.exception.ResourceNotFoundException;
import br.edu.nupee.media.PhotoStorageService;
import br.edu.nupee.team.dto.CreateTeamMemberRequest;
import br.edu.nupee.team.dto.ReorderTeamMembersRequest;
import br.edu.nupee.team.dto.TeamMemberLinksDto;
import br.edu.nupee.team.dto.TeamMemberResponse;
import br.edu.nupee.team.dto.UpdateTeamMemberRequest;
import br.edu.nupee.team.dto.UpdateTeamMemberStatusRequest;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class TeamService {

	private static final Logger log = LoggerFactory.getLogger(TeamService.class);
	private static final String PUBLIC_TEAM_MEDIA_PREFIX = "/api/public/media/team/";

	private final TeamMemberRepository repository;
	private final PhotoStorageService photoStorageService;

	public TeamService(TeamMemberRepository repository, PhotoStorageService photoStorageService) {
		this.repository = repository;
		this.photoStorageService = photoStorageService;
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
				throw new BusinessValidationException("IDs duplicados na lista de reordenação");
			}
		}

		List<TeamMember> members = repository.findAllById(orderByMemberId.keySet());
		if (members.size() != orderByMemberId.size()) {
			throw new ResourceNotFoundException("Integrante não encontrado para reordenação");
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

	@Transactional
	public TeamMemberResponse uploadPhoto(Long id, MultipartFile file) {
		TeamMember member = findMemberForUpdate(id);
		if (file == null || file.isEmpty()) {
			throw new BusinessValidationException("Arquivo de imagem vazio ou não enviado.");
		}

		byte[] bytes = readBytes(file);
		String oldFilename = member.getPhotoFilename();
		String newFilename = photoStorageService.storeTeamPhoto(bytes);

		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status == STATUS_COMMITTED) {
						if (oldFilename != null && !oldFilename.isBlank() && !oldFilename.equals(newFilename)) {
							deletePhotoQuietly(oldFilename);
						}
					} else if (status == STATUS_ROLLED_BACK) {
						deletePhotoQuietly(newFilename);
					} else {
						log.warn(
								"Status transacional desconhecido ({}) ao concluir upload de foto do integrante {}; "
										+ "limpeza de {} e {} deliberadamente evitada para evitar referência inválida no banco.",
								status,
								id,
								oldFilename,
								newFilename);
					}
				}
			});
			member.setPhotoFilename(newFilename);
			TeamMember saved = repository.saveAndFlush(member);
			return toResponse(saved);
		}

		try {
			member.setPhotoFilename(newFilename);
			TeamMember saved = repository.saveAndFlush(member);
			if (oldFilename != null && !oldFilename.isBlank() && !oldFilename.equals(newFilename)) {
				deletePhotoQuietly(oldFilename);
			}
			return toResponse(saved);
		} catch (RuntimeException ex) {
			deletePhotoQuietly(newFilename);
			throw ex;
		}
	}

	@Transactional
	public TeamMemberResponse deletePhoto(Long id) {
		TeamMember member = findMemberForUpdate(id);
		String oldFilename = member.getPhotoFilename();
		if (oldFilename == null || oldFilename.isBlank()) {
			member.setPhotoFilename(null);
			return toResponse(member);
		}

		member.setPhotoFilename(null);
		TeamMember saved = repository.saveAndFlush(member);

		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					deletePhotoQuietly(oldFilename);
				}
			});
		} else {
			deletePhotoQuietly(oldFilename);
		}
		return toResponse(saved);
	}

	private byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		} catch (IOException ex) {
			throw new IllegalStateException("Falha ao ler conteúdo do arquivo enviado.", ex);
		}
	}

	private void deletePhotoQuietly(String filename) {
		try {
			photoStorageService.deleteTeamPhoto(filename);
		} catch (RuntimeException ex) {
			log.warn("Falha ao remover arquivo de foto {}", filename, ex);
		}
	}

	private TeamMember findMember(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Integrante não encontrado"));
	}

	private TeamMember findMemberForUpdate(Long id) {
		return repository.findByIdForUpdate(id)
				.orElseThrow(() -> new ResourceNotFoundException("Integrante não encontrado"));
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
			throw new BusinessValidationException(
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
		String photoUrl = member.getPhotoFilename() == null || member.getPhotoFilename().isBlank()
				? null
				: PUBLIC_TEAM_MEDIA_PREFIX + member.getPhotoFilename();

		return new TeamMemberResponse(
				String.valueOf(member.getId()),
				member.getName(),
				member.getCategory(),
				member.isCoordinator(),
				member.getRole(),
				member.getBio(),
				photoUrl,
				links,
				member.isActive(),
				member.getDisplayOrder());
	}
}
