import { useCallback, useEffect, useRef, useState } from 'react';
import { TeamManagement } from '../components/admin/TeamManagement';
import { TeamMemberModal } from '../components/admin/TeamMemberModal';
import { Button } from '../components/ui/Button';
import { teamAdminService } from '../services/teamAdminService';
import { ApiError } from '../types/api';
import type {
  CreateTeamMemberPayload,
  TeamMember,
  TeamMemberOrderItem,
  UpdateTeamMemberPayload,
} from '../types/team';
import '../styles/admin.css';

function compareTeamMembers(a: TeamMember, b: TeamMember): number {
  const coordinatorDiff =
    Number(b.category === 'FACULTY' && Boolean(b.isCoordinator)) -
    Number(a.category === 'FACULTY' && Boolean(a.isCoordinator));
  if (coordinatorDiff !== 0) {
    return coordinatorDiff;
  }
  if (a.displayOrder !== b.displayOrder) {
    return a.displayOrder - b.displayOrder;
  }
  return a.name.localeCompare(b.name, 'pt-BR');
}

function upsertAndSortMembers(list: TeamMember[], item: TeamMember): TeamMember[] {
  const index = list.findIndex((existing) => existing.id === item.id);
  const next = index >= 0 ? list.map((existing) => (existing.id === item.id ? item : existing)) : [...list, item];
  return [...next].sort(compareTeamMembers);
}

export function AdminTeamPage() {
  const [members, setMembers] = useState<TeamMember[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [reordering, setReordering] = useState(false);
  const [statusUpdatingId, setStatusUpdatingId] = useState<string | null>(null);
  const [modalMember, setModalMember] = useState<TeamMember | null | undefined>(undefined);
  const loadControllerRef = useRef<AbortController | null>(null);

  const loadMembers = useCallback(async () => {
    loadControllerRef.current?.abort();
    const controller = new AbortController();
    loadControllerRef.current = controller;

    setLoading(true);
    setLoadError(null);
    try {
      const response = await teamAdminService.listMembers(controller.signal);
      if (!controller.signal.aborted && loadControllerRef.current === controller) {
        setMembers([...response].sort(compareTeamMembers));
      }
    } catch (error) {
      if (controller.signal.aborted || (error instanceof Error && error.name === 'AbortError')) {
        return;
      }
      if (loadControllerRef.current !== controller) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      setLoadError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível carregar os integrantes da equipe.',
      );
    } finally {
      if (!controller.signal.aborted && loadControllerRef.current === controller) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    void loadMembers();
    return () => {
      loadControllerRef.current?.abort();
    };
  }, [loadMembers]);

  async function handleCreateMember(payload: CreateTeamMemberPayload): Promise<TeamMember> {
    setActionError(null);
    const created = await teamAdminService.createMember(payload);
    setMembers((prev) => upsertAndSortMembers(prev, created));
    setActionSuccess(`Integrante "${created.name}" cadastrado com sucesso.`);
    return created;
  }

  async function handleUpdateMember(id: string, payload: UpdateTeamMemberPayload): Promise<TeamMember> {
    setActionError(null);
    const updated = await teamAdminService.updateMember(id, payload);
    setMembers((prev) => upsertAndSortMembers(prev, updated));
    setActionSuccess(`Dados de "${updated.name}" atualizados com sucesso.`);
    return updated;
  }

  async function handleUploadPhoto(id: string, file: File): Promise<TeamMember> {
    setActionError(null);
    const updated = await teamAdminService.uploadMemberPhoto(id, file);
    setMembers((prev) => upsertAndSortMembers(prev, updated));
    setActionSuccess(`Fotografia de "${updated.name}" atualizada com sucesso.`);
    return updated;
  }

  async function handleDeletePhoto(id: string): Promise<TeamMember> {
    setActionError(null);
    const updated = await teamAdminService.deleteMemberPhoto(id);
    setMembers((prev) => upsertAndSortMembers(prev, updated));
    setActionSuccess(`Fotografia de "${updated.name}" removida com sucesso.`);
    return updated;
  }

  async function handleToggleStatus(member: TeamMember, nextActive: boolean): Promise<void> {
    setActionError(null);
    setActionSuccess(null);
    setStatusUpdatingId(member.id);
    try {
      const updated = await teamAdminService.updateMemberStatus(member.id, nextActive);
      setMembers((prev) => upsertAndSortMembers(prev, updated));
      setActionSuccess(
        updated.active
          ? `Integrante "${updated.name}" ativado com sucesso.`
          : `Integrante "${updated.name}" desativado com sucesso.`,
      );
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível alterar o status do integrante.',
      );
    } finally {
      setStatusUpdatingId(null);
    }
  }

  async function handleReorderGroup(items: TeamMemberOrderItem[]): Promise<void> {
    setActionError(null);
    setActionSuccess(null);
    setReordering(true);
    try {
      const reorderedMembers = await teamAdminService.reorderMembers(items);
      setMembers([...reorderedMembers].sort(compareTeamMembers));
      setActionSuccess('Ordem de exibição da equipe atualizada com sucesso.');
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      setActionError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível atualizar a ordem dos integrantes.',
      );
    } finally {
      setReordering(false);
    }
  }

  const nextDisplayOrder =
    members.reduce((maxOrder, member) => Math.max(maxOrder, member.displayOrder), -1) + 1;

  return (
    <section aria-labelledby="admin-team-heading">
      <header className="nupee-admin-page-head nupee-admin-page-head--split">
        <div>
          <h1 id="admin-team-heading" className="nupee-admin-page-head__title">
            Equipe do NUPEE
          </h1>
          <p className="nupee-admin-page-head__subtitle">
            Gerencie docentes, discentes pesquisadores, destaque de coordenação, fotos individuais e ordem de exibição.
          </p>
        </div>

        {!loading && !loadError ? (
          <div>
            <Button
              type="button"
              variant="primary"
              size="md"
              onClick={() => {
                setActionError(null);
                setActionSuccess(null);
                setModalMember(null);
              }}
            >
              Novo integrante
            </Button>
          </div>
        ) : null}
      </header>

      {actionSuccess ? (
        <div className="nupee-alert nupee-alert--success nupee-team-admin-feedback" role="status" aria-live="polite">
          {actionSuccess}
        </div>
      ) : null}

      {actionError ? (
        <div className="nupee-alert nupee-alert--error nupee-team-admin-feedback" role="alert">
          {actionError}
        </div>
      ) : null}

      {loading ? (
        <div className="nupee-alert nupee-alert--info" role="status" aria-live="polite">
          Carregando integrantes da equipe...
        </div>
      ) : null}

      {!loading && loadError ? (
        <div className="nupee-inst-block" role="alert">
          <p className="nupee-alert nupee-alert--error">{loadError}</p>
          <div>
            <Button type="button" variant="primary" size="sm" onClick={() => void loadMembers()}>
              Tentar novamente
            </Button>
          </div>
        </div>
      ) : null}

      {!loading && !loadError ? (
        <TeamManagement
          members={members}
          reordering={reordering}
          statusUpdatingId={statusUpdatingId}
          onAddClick={() => {
            setActionError(null);
            setActionSuccess(null);
            setModalMember(null);
          }}
          onEditClick={(member) => {
            setActionError(null);
            setActionSuccess(null);
            setModalMember(member);
          }}
          onToggleStatus={handleToggleStatus}
          onReorderGroup={handleReorderGroup}
        />
      ) : null}

      {modalMember !== undefined ? (
        <TeamMemberModal
          key={modalMember === null ? 'create' : modalMember.id}
          member={modalMember}
          defaultDisplayOrder={nextDisplayOrder}
          onClose={() => setModalMember(undefined)}
          onCreateMember={handleCreateMember}
          onUpdateMember={handleUpdateMember}
          onUploadPhoto={handleUploadPhoto}
          onDeletePhoto={handleDeletePhoto}
        />
      ) : null}
    </section>
  );
}
