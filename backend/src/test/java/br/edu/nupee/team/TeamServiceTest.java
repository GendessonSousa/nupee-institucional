package br.edu.nupee.team;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.edu.nupee.common.exception.BusinessValidationException;
import br.edu.nupee.common.exception.ResourceNotFoundException;
import br.edu.nupee.media.PhotoStorageService;
import br.edu.nupee.team.dto.CreateTeamMemberRequest;
import br.edu.nupee.team.dto.ReorderTeamMembersRequest;
import br.edu.nupee.team.dto.TeamMemberResponse;
import br.edu.nupee.team.dto.UpdateTeamMemberRequest;
import br.edu.nupee.team.dto.UpdateTeamMemberStatusRequest;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class TeamServiceTest {

	@Mock
	private TeamMemberRepository repository;

	@Mock
	private PhotoStorageService photoStorageService;

	@InjectMocks
	private TeamService service;

	@Test
	void getPublicTeamShouldMapMembersWithPhotoUrlAndLinks() {
		TeamMember coord = buildMember(1L, "Prof. Coord", TeamMemberCategory.FACULTY, true, true, 1);
		coord.setLattesUrl("http://lattes.cnpq.br/123");
		coord.setPhotoFilename("coord.jpg");

		TeamMember student = buildMember(2L, "Ana Discente", TeamMemberCategory.STUDENT, false, true, 2);

		when(repository.findAllByActiveTrueOrderByCoordinatorDescDisplayOrderAscNameAsc())
				.thenReturn(List.of(coord, student));

		List<TeamMemberResponse> result = service.getPublicTeam();

		assertThat(result).hasSize(2);
		assertThat(result.get(0).id()).isEqualTo("1");
		assertThat(result.get(0).isCoordinator()).isTrue();
		assertThat(result.get(0).photoUrl()).isEqualTo("/api/public/media/team/coord.jpg");
		assertThat(result.get(0).links()).isNotNull();
		assertThat(result.get(0).links().lattesUrl()).isEqualTo("http://lattes.cnpq.br/123");
		assertThat(result.get(1).id()).isEqualTo("2");
		assertThat(result.get(1).links()).isNull();
		assertThat(result.get(1).photoUrl()).isNull();
	}

	@Test
	void getAdminTeamAndGetByIdShouldReturnExpectedMembersOrNotFound() {
		TeamMember inactive = buildMember(10L, "Egresso", TeamMemberCategory.STUDENT, false, false, 3);
		when(repository.findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc()).thenReturn(List.of(inactive));
		when(repository.findById(10L)).thenReturn(Optional.of(inactive));
		when(repository.findById(99L)).thenReturn(Optional.empty());

		assertThat(service.getAdminTeam()).hasSize(1);
		assertThat(service.getById(10L).active()).isFalse();

		assertThatThrownBy(() -> service.getById(99L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage("Integrante não encontrado");
	}

	@Test
	void createShouldApplyDefaultsTrimAndNormalizeOptionalFields() {
		when(repository.saveAndFlush(any(TeamMember.class))).thenAnswer(invocation -> {
			TeamMember saved = invocation.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", 7L);
			return saved;
		});

		CreateTeamMemberRequest request = new CreateTeamMemberRequest(
				"  Maria Silva  ",
				TeamMemberCategory.STUDENT,
				null,
				"   ",
				"  ",
				"   ",
				null,
				null);

		TeamMemberResponse response = service.create(request);

		assertThat(response.id()).isEqualTo("7");
		assertThat(response.name()).isEqualTo("Maria Silva");
		assertThat(response.isCoordinator()).isFalse();
		assertThat(response.active()).isTrue();
		assertThat(response.displayOrder()).isEqualTo(0);
		assertThat(response.role()).isNull();
		assertThat(response.bio()).isNull();
		assertThat(response.links()).isNull();
		assertThat(response.photoUrl()).isNull();
	}

	@Test
	void createShouldRejectStudentCoordinator() {
		CreateTeamMemberRequest request = new CreateTeamMemberRequest(
				"Discente Inválido",
				TeamMemberCategory.STUDENT,
				true,
				null,
				null,
				null,
				true,
				1);

		assertThatThrownBy(() -> service.create(request))
				.isInstanceOf(BusinessValidationException.class)
				.hasMessage("Apenas integrantes da categoria FACULTY podem atuar como coordenadores");

		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void updateShouldPreservePhotoFilenameAndRejectStudentCoordinator() {
		TeamMember existing = buildMember(5L, "Docente Antigo", TeamMemberCategory.FACULTY, false, true, 2);
		existing.setPhotoFilename("preservada.jpg");

		when(repository.findById(5L)).thenReturn(Optional.of(existing));
		when(repository.saveAndFlush(existing)).thenReturn(existing);

		UpdateTeamMemberRequest validUpdate = new UpdateTeamMemberRequest(
				"  Docente Novo  ",
				TeamMemberCategory.FACULTY,
				true,
				"  Coordenador  ",
				"  Biografia  ",
				"  https://lattes.cnpq.br/999  ",
				true,
				1);

		TeamMemberResponse response = service.update(5L, validUpdate);

		verify(repository).saveAndFlush(existing);
		assertThat(existing.getPhotoFilename()).isEqualTo("preservada.jpg");
		assertThat(response.photoUrl()).isEqualTo("/api/public/media/team/preservada.jpg");
		assertThat(response.name()).isEqualTo("Docente Novo");
		assertThat(response.isCoordinator()).isTrue();
		assertThat(response.links().lattesUrl()).isEqualTo("https://lattes.cnpq.br/999");

		UpdateTeamMemberRequest invalidCoordinator = new UpdateTeamMemberRequest(
				"Nome",
				TeamMemberCategory.STUDENT,
				true,
				null,
				null,
				null,
				true,
				1);

		assertThatThrownBy(() -> service.update(5L, invalidCoordinator))
				.isInstanceOf(BusinessValidationException.class)
				.hasMessage("Apenas integrantes da categoria FACULTY podem atuar como coordenadores");
	}

	@Test
	void updateStatusShouldUpdateActiveFlag() {
		TeamMember existing = buildMember(3L, "Ana", TeamMemberCategory.STUDENT, false, true, 1);
		when(repository.findById(3L)).thenReturn(Optional.of(existing));
		when(repository.saveAndFlush(existing)).thenReturn(existing);

		TeamMemberResponse response = service.updateStatus(3L, new UpdateTeamMemberStatusRequest(false));

		assertThat(response.active()).isFalse();
		verify(repository).saveAndFlush(existing);
	}

	@Test
	void reorderShouldUpdateSubsetAndRejectDuplicateOrMissingIds() {
		TeamMember m1 = buildMember(1L, "A", TeamMemberCategory.STUDENT, false, true, 1);
		TeamMember m2 = buildMember(2L, "B", TeamMemberCategory.STUDENT, false, true, 2);

		when(repository.findAllById(anyIterable())).thenReturn(List.of(m1, m2));
		when(repository.findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc()).thenReturn(List.of(m2, m1));

		List<TeamMemberResponse> reordered = service.reorder(new ReorderTeamMembersRequest(List.of(
				new ReorderTeamMembersRequest.TeamMemberOrderItem(2L, 0),
				new ReorderTeamMembersRequest.TeamMemberOrderItem(1L, 5))));

		verify(repository).saveAllAndFlush(List.of(m1, m2));
		assertThat(m2.getDisplayOrder()).isEqualTo(0);
		assertThat(m1.getDisplayOrder()).isEqualTo(5);
		assertThat(reordered).extracting(TeamMemberResponse::id).containsExactly("2", "1");

		assertThatThrownBy(() -> service.reorder(new ReorderTeamMembersRequest(List.of(
				new ReorderTeamMembersRequest.TeamMemberOrderItem(1L, 1),
				new ReorderTeamMembersRequest.TeamMemberOrderItem(1L, 2)))))
				.isInstanceOf(BusinessValidationException.class)
				.hasMessage("IDs duplicados na lista de reordenação");

		when(repository.findAllById(anyIterable())).thenReturn(List.of(m1));
		assertThatThrownBy(() -> service.reorder(new ReorderTeamMembersRequest(List.of(
				new ReorderTeamMembersRequest.TeamMemberOrderItem(1L, 1),
				new ReorderTeamMembersRequest.TeamMemberOrderItem(999L, 2)))))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessage("Integrante não encontrado para reordenação");
	}

	@Test
	void uploadPhotoShouldRejectMissingMemberAndDeleteOldPhotoOnlyAfterCommit() {
		when(repository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
		MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[] { 1, 2, 3 });

		assertThatThrownBy(() -> service.uploadPhoto(99L, file))
				.isInstanceOf(ResourceNotFoundException.class);
		verify(photoStorageService, never()).storeTeamPhoto(any());

		TeamMember member = buildMember(4L, "Docente", TeamMemberCategory.FACULTY, false, true, 1);
		member.setPhotoFilename("old.jpg");
		when(repository.findByIdForUpdate(4L)).thenReturn(Optional.of(member));
		when(photoStorageService.storeTeamPhoto(any())).thenReturn("new.jpg");
		when(repository.saveAndFlush(member)).thenReturn(member);

		TransactionSynchronizationManager.initSynchronization();
		try {
			TeamMemberResponse response = service.uploadPhoto(4L, file);
			assertThat(response.photoUrl()).isEqualTo("/api/public/media/team/new.jpg");
			verify(photoStorageService, never()).deleteTeamPhoto(any());

			for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
				sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
			}
			verify(photoStorageService).deleteTeamPhoto("old.jpg");
			verify(photoStorageService, never()).deleteTeamPhoto("new.jpg");
		} finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void uploadPhotoShouldCompensateNewFileWhenTransactionRollsBack() {
		TeamMember member = buildMember(8L, "Docente", TeamMemberCategory.FACULTY, false, true, 1);
		member.setPhotoFilename("old.jpg");
		when(repository.findByIdForUpdate(8L)).thenReturn(Optional.of(member));
		when(photoStorageService.storeTeamPhoto(any())).thenReturn("new.jpg");
		when(repository.saveAndFlush(member)).thenReturn(member);

		MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[] { 1, 2, 3 });

		TransactionSynchronizationManager.initSynchronization();
		try {
			service.uploadPhoto(8L, file);
			for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
				sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
			}
			verify(photoStorageService).deleteTeamPhoto("new.jpg");
			verify(photoStorageService, never()).deleteTeamPhoto("old.jpg");
		} finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void uploadPhotoShouldSkipCleanupAndLogWarningWhenTransactionStatusIsUnknown(CapturedOutput output) {
		TeamMember member = buildMember(9L, "Docente", TeamMemberCategory.FACULTY, false, true, 1);
		member.setPhotoFilename("old.jpg");
		when(repository.findByIdForUpdate(9L)).thenReturn(Optional.of(member));
		when(photoStorageService.storeTeamPhoto(any())).thenReturn("new.jpg");
		when(repository.saveAndFlush(member)).thenReturn(member);

		MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[] { 1, 2, 3 });

		TransactionSynchronizationManager.initSynchronization();
		try {
			service.uploadPhoto(9L, file);
			for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
				sync.afterCompletion(TransactionSynchronization.STATUS_UNKNOWN);
			}
			verify(photoStorageService, never()).deleteTeamPhoto("new.jpg");
			verify(photoStorageService, never()).deleteTeamPhoto("old.jpg");
			verify(photoStorageService, never()).deleteTeamPhoto(any());
			assertThat(output.getAll())
					.contains("Status transacional desconhecido")
					.contains("old.jpg")
					.contains("new.jpg");
		} finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void deletePhotoShouldClearDatabaseReferenceBeforeDeletingFileAfterCommit() {
		TeamMember member = buildMember(12L, "Discente", TeamMemberCategory.STUDENT, false, true, 1);
		member.setPhotoFilename("existing.jpg");
		when(repository.findByIdForUpdate(12L)).thenReturn(Optional.of(member));
		when(repository.saveAndFlush(member)).thenReturn(member);

		TransactionSynchronizationManager.initSynchronization();
		try {
			TeamMemberResponse response = service.deletePhoto(12L);
			assertThat(response.photoUrl()).isNull();
			assertThat(member.getPhotoFilename()).isNull();
			verify(photoStorageService, never()).deleteTeamPhoto(any());

			for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
				sync.afterCommit();
			}
			InOrder inOrder = Mockito.inOrder(repository, photoStorageService);
			inOrder.verify(repository).saveAndFlush(member);
			inOrder.verify(photoStorageService).deleteTeamPhoto("existing.jpg");
		} finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	private TeamMember buildMember(
			Long id,
			String name,
			TeamMemberCategory category,
			boolean coordinator,
			boolean active,
			int displayOrder) {
		TeamMember member = new TeamMember(name, category, coordinator, active, displayOrder);
		ReflectionTestUtils.setField(member, "id", id);
		return member;
	}
}
