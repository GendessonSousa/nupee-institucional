import { useRef, useState } from 'react';
import type { TeamMember, TeamMemberOrderItem } from '../../types/team';
import { Button } from '../ui/Button';
import { useDialogAccessibility } from './useDialogAccessibility';

interface TeamManagementProps {
  members: TeamMember[];
  reordering: boolean;
  statusUpdatingId: string | null;
  onAddClick: () => void;
  onEditClick: (member: TeamMember) => void;
  onToggleStatus: (member: TeamMember, nextActive: boolean) => Promise<void>;
  onReorderGroup: (items: TeamMemberOrderItem[]) => Promise<void>;
}

function isFacultyCoordinator(member: TeamMember): boolean {
  return member.category === 'FACULTY' && Boolean(member.isCoordinator);
}

function categoryLabel(category: TeamMember['category']): string {
  return category === 'FACULTY' ? 'Docente' : 'Discente';
}

export function TeamManagement({
  members,
  reordering,
  statusUpdatingId,
  onAddClick,
  onEditClick,
  onToggleStatus,
  onReorderGroup,
}: TeamManagementProps) {
  const [confirmDeactivateMember, setConfirmDeactivateMember] = useState<TeamMember | null>(null);
  const deactivateDialogRef = useRef<HTMLDivElement | null>(null);

  useDialogAccessibility({
    isOpen: Boolean(confirmDeactivateMember),
    dialogRef: deactivateDialogRef,
    onEscape: () => {
      if (confirmDeactivateMember && statusUpdatingId !== confirmDeactivateMember.id) {
        setConfirmDeactivateMember(null);
      }
    },
  });

  const coordinators = members.filter(isFacultyCoordinator);
  const regularMembers = members.filter((member) => !isFacultyCoordinator(member));

  async function handleMove(groupMembers: TeamMember[], index: number, direction: 'up' | 'down') {
    const targetIndex = direction === 'up' ? index - 1 : index + 1;
    if (targetIndex < 0 || targetIndex >= groupMembers.length) {
      return;
    }

    const reordered = [...groupMembers];
    const [moved] = reordered.splice(index, 1);
    reordered.splice(targetIndex, 0, moved!);

    const items: TeamMemberOrderItem[] = reordered.map((item, position) => ({
      id: Number(item.id),
      displayOrder: position,
    }));
    await onReorderGroup(items);
  }

  async function handleConfirmDeactivate() {
    if (!confirmDeactivateMember) {
      return;
    }
    const target = confirmDeactivateMember;
    await onToggleStatus(target, false);
    setConfirmDeactivateMember(null);
  }

  function renderMemberGroup(title: string, description: string, groupMembers: TeamMember[]) {
    if (groupMembers.length === 0) {
      return null;
    }

    return (
      <section className="nupee-inst-block" aria-label={title}>
        <header className="nupee-inst-block__header">
          <h2 className="nupee-inst-block__title">{title}</h2>
          <p className="nupee-inst-block__description">{description}</p>
        </header>

        <ul className="nupee-team-admin-list">
          {groupMembers.map((member, index) => {
            const isStatusPending = statusUpdatingId === member.id;
            const controlsLocked = reordering || isStatusPending;

            return (
              <li
                key={member.id}
                className={
                  member.active
                    ? 'nupee-team-admin-item'
                    : 'nupee-team-admin-item nupee-team-admin-item--inactive'
                }
              >
                <div className="nupee-team-admin-item__main">
                  <div className="nupee-team-admin-item__thumb">
                    {member.photoUrl ? (
                      <img
                        className="nupee-team-admin-item__img"
                        src={member.photoUrl}
                        alt={`Foto de ${member.name}`}
                      />
                    ) : (
                      <span className="nupee-team-admin-item__no-photo" aria-hidden="true">
                        Sem foto
                      </span>
                    )}
                  </div>

                  <div className="nupee-team-admin-item__info">
                    <div className="nupee-team-admin-item__badges">
                      <span className="nupee-badge nupee-badge--neutral">
                        {categoryLabel(member.category)}
                      </span>
                      {isFacultyCoordinator(member) ? (
                        <span className="nupee-badge nupee-badge--primary">Coordenação</span>
                      ) : null}
                      <span
                        className={
                          member.active
                            ? 'nupee-badge nupee-badge--success'
                            : 'nupee-badge nupee-badge--muted'
                        }
                      >
                        {member.active ? 'Ativo' : 'Inativo'}
                      </span>
                      <span className="nupee-team-admin-item__order">
                        Ordem: {member.displayOrder}
                      </span>
                    </div>

                    <h3 className="nupee-team-admin-item__name">{member.name}</h3>
                    {member.role ? (
                      <p className="nupee-team-admin-item__role">{member.role}</p>
                    ) : null}
                    {member.links?.lattesUrl ? (
                      <p className="nupee-team-admin-item__meta">Currículo Lattes cadastrado</p>
                    ) : null}
                  </div>
                </div>

                <div className="nupee-team-admin-item__actions">
                  <div className="nupee-team-admin-item__order-buttons">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      aria-label={`Subir ${member.name} na ordem`}
                      disabled={controlsLocked || index === 0}
                      onClick={() => void handleMove(groupMembers, index, 'up')}
                    >
                      Subir
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      aria-label={`Descer ${member.name} na ordem`}
                      disabled={controlsLocked || index === groupMembers.length - 1}
                      onClick={() => void handleMove(groupMembers, index, 'down')}
                    >
                      Descer
                    </Button>
                  </div>

                  <Button
                    type="button"
                    variant="secondary"
                    size="sm"
                    disabled={controlsLocked}
                    onClick={() => onEditClick(member)}
                  >
                    Editar
                  </Button>

                  {member.active ? (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={controlsLocked}
                      onClick={() => setConfirmDeactivateMember(member)}
                    >
                      {isStatusPending ? 'Desativando...' : 'Desativar integrante'}
                    </Button>
                  ) : (
                    <Button
                      type="button"
                      variant="primary"
                      size="sm"
                      disabled={controlsLocked}
                      onClick={() => void onToggleStatus(member, true)}
                    >
                      {isStatusPending ? 'Ativando...' : 'Ativar integrante'}
                    </Button>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      </section>
    );
  }

  if (members.length === 0) {
    return (
      <div className="nupee-inst-block nupee-team-admin-empty">
        <p className="nupee-admin-page-head__subtitle">
          Nenhum integrante cadastrado até o momento.
        </p>
        <div>
          <Button type="button" variant="primary" size="md" onClick={onAddClick}>
            Cadastrar integrante
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="nupee-inst-form">
      {renderMemberGroup(
        'Coordenação',
        'Docentes destacados na coordenação do núcleo (exibidos primeiro no site público).',
        coordinators,
      )}
      {renderMemberGroup(
        'Docentes e discentes pesquisadores',
        'Demais integrantes cadastrados, ordenados independentemente do grupo de coordenação.',
        regularMembers,
      )}

      {confirmDeactivateMember ? (
        <div className="nupee-confirm-backdrop" role="presentation">
          <div
            ref={deactivateDialogRef}
            tabIndex={-1}
            className="nupee-confirm-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="deactivate-member-title"
            aria-describedby="deactivate-member-desc"
          >
            <h3 id="deactivate-member-title" className="nupee-confirm-dialog__title">
              Desativar integrante?
            </h3>
            <p id="deactivate-member-desc" className="nupee-confirm-dialog__text">
              <strong>{confirmDeactivateMember.name}</strong> deixará de ser exibido no site público
              do NUPEE, mas continuará salvo no painel e poderá ser reativado quando necessário.
            </p>
            <div className="nupee-confirm-dialog__actions">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => setConfirmDeactivateMember(null)}
                disabled={statusUpdatingId === confirmDeactivateMember.id}
              >
                Cancelar
              </Button>
              <Button
                type="button"
                variant="primary"
                size="sm"
                onClick={() => void handleConfirmDeactivate()}
                disabled={statusUpdatingId === confirmDeactivateMember.id}
              >
                {statusUpdatingId === confirmDeactivateMember.id
                  ? 'Desativando...'
                  : 'Confirmar desativação'}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}
