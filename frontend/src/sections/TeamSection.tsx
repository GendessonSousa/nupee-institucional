import { useState } from 'react';
import { Button } from '../components/ui/Button';
import { Container } from '../components/ui/Container';
import { EndodonticMotif } from '../components/ui/EndodonticMotif';
import { SectionHeading } from '../components/ui/SectionHeading';
import type {
  TeamGroupCopy,
  TeamGroupPhoto,
  TeamMember,
  TeamSectionContent,
} from '../types/team';
import './TeamSection.css';

interface TeamSectionProps {
  members: TeamMember[];
  groupPhoto?: TeamGroupPhoto;
  content?: TeamSectionContent;
  loading?: boolean;
  error?: string | null;
  onRetry?: () => void;
}

const DEFAULT_TEAM_CONTENT: TeamSectionContent = {
  kicker: '04 • Equipe de Pesquisa',
  subtitle: 'Registro coletivo da equipe e relação de integrantes por atuação.',
  faculty: {
    kicker: 'Docentes',
    title: 'Corpo docente participante',
  },
  students: {
    kicker: 'Discentes',
    title: 'Discentes pesquisadores',
  },
};

function formatDisplayIndex(position: number): string {
  return String(position).padStart(2, '0');
}

function LattesLink({
  url,
  memberName,
  className,
}: {
  url: string;
  memberName: string;
  className: string;
}) {
  return (
    <a className={className} href={url} target="_blank" rel="noopener noreferrer">
      Currículo Lattes{' '}
      <span className="sr-only">{`de ${memberName} (abre em nova aba)`}</span>
    </a>
  );
}

function renderDirectoryPanel(
  groupKey: 'faculty' | 'students',
  copy: TeamGroupCopy,
  groupMembers: TeamMember[],
  failedPhotoUrls: Set<string>,
  onPhotoError: (photoUrl: string) => void,
) {
  if (groupMembers.length === 0) {
    return null;
  }

  const listClassName =
    groupMembers.length > 1
      ? 'nupee-team__member-list nupee-team__member-list--two-col'
      : 'nupee-team__member-list';

  return (
    <div className="nupee-team__panel" data-team-group={groupKey}>
      <div className="nupee-team__panel-head">
        <span className="nupee-team__panel-kicker">{copy.kicker}</span>
        <h3 className="nupee-team__panel-title">{copy.title}</h3>
        {copy.note ? <p className="nupee-team__panel-note">{copy.note}</p> : null}
      </div>

      <ol className={listClassName}>
        {groupMembers.map((member, index) => {
          const photoUrl = member.photoUrl ?? null;
          const showPhoto = Boolean(photoUrl) && !failedPhotoUrls.has(photoUrl!);

          return (
            <li key={member.id} className="nupee-team__member-item">
              {showPhoto ? (
                <img
                  className="nupee-team__member-photo"
                  src={photoUrl!}
                  alt={`Foto de ${member.name}`}
                  onError={() => onPhotoError(photoUrl!)}
                />
              ) : (
                <span className="nupee-team__member-index" aria-hidden="true">
                  {formatDisplayIndex(index + 1)}
                </span>
              )}
              <div className="nupee-team__member-body">
                <span className="nupee-team__member-name">{member.name}</span>
                {member.role ? <span className="nupee-team__member-meta">{member.role}</span> : null}
                {member.bio ? <p className="nupee-team__member-bio">{member.bio}</p> : null}
                {member.links?.lattesUrl ? (
                  <LattesLink
                    className="nupee-team__member-link"
                    url={member.links.lattesUrl}
                    memberName={member.name}
                  />
                ) : null}
              </div>
            </li>
          );
        })}
      </ol>
    </div>
  );
}

export function TeamSection({
  members,
  groupPhoto,
  content = DEFAULT_TEAM_CONTENT,
  loading = false,
  error = null,
  onRetry,
}: TeamSectionProps) {
  const [failedPhotoUrls, setFailedPhotoUrls] = useState<Set<string>>(() => new Set());

  function markPhotoFailed(photoUrl: string) {
    setFailedPhotoUrls((prev) => {
      if (prev.has(photoUrl)) {
        return prev;
      }
      const next = new Set(prev);
      next.add(photoUrl);
      return next;
    });
  }

  const activeMembers = members
    .filter((member) => member.active)
    .sort((a, b) => a.displayOrder - b.displayOrder || a.name.localeCompare(b.name, 'pt-BR'));

  const coordinators = activeMembers.filter(
    (member) => member.category === 'FACULTY' && Boolean(member.isCoordinator),
  );
  const facultyMembers = activeMembers.filter(
    (member) => member.category === 'FACULTY' && !member.isCoordinator,
  );
  const students = activeMembers.filter((member) => member.category === 'STUDENT');

  const hasCoordinators = coordinators.length > 0;
  const hasDirectoryPanels = facultyMembers.length > 0 || students.length > 0;
  const hasActiveMembers = hasCoordinators || hasDirectoryPanels;

  const layoutClass =
    hasCoordinators && hasDirectoryPanels
      ? 'nupee-team__layout'
      : 'nupee-team__layout nupee-team__layout--single';

  const leadsClass =
    !hasDirectoryPanels && coordinators.length > 1
      ? 'nupee-team__leads nupee-team__leads--grid'
      : 'nupee-team__leads';

  return (
    <section id="equipe" className="nupee-team" aria-labelledby="team-title">
      <Container>
        <div className="nupee-team__header">
          <SectionHeading
            id="team-title"
            kicker={content.kicker}
            title={
              <>
                Coordenação, docentes e <em>discentes pesquisadores</em>.
              </>
            }
            subtitle={content.subtitle}
          />
          {content.provisionalNote ? (
            <span className="nupee-provisional-note">{content.provisionalNote}</span>
          ) : null}
        </div>

        {groupPhoto ? (
          <figure className="nupee-team__group-figure">
            <img
              className="nupee-team__group-img"
              src={groupPhoto.src}
              alt={groupPhoto.alt}
            />
            {groupPhoto.caption || groupPhoto.sourceLabel ? (
              <figcaption className="nupee-team__group-caption">
                {groupPhoto.caption ? <span>{groupPhoto.caption}</span> : null}
                {groupPhoto.sourceLabel ? <span>{groupPhoto.sourceLabel}</span> : null}
              </figcaption>
            ) : null}
          </figure>
        ) : null}

        {loading ? (
          <div className="nupee-public-status" role="status" aria-live="polite">
            <p className="nupee-public-status__text">Carregando relação de integrantes do NUPEE...</p>
          </div>
        ) : null}

        {!loading && error ? (
          <div className="nupee-public-status nupee-public-status--error" role="alert">
            <p className="nupee-public-status__text">{error}</p>
            {onRetry ? (
              <div>
                <Button type="button" variant="outline" size="sm" onClick={onRetry}>
                  Tentar novamente
                </Button>
              </div>
            ) : null}
          </div>
        ) : null}

        {!loading && !error && !hasActiveMembers ? (
          <div className="nupee-public-status">
            <p className="nupee-public-status__text">
              Nenhum integrante ativo divulgado no momento.
            </p>
          </div>
        ) : null}

        {!loading && !error && hasActiveMembers ? (
          <div className={layoutClass}>
            {hasCoordinators ? (
              <div className={leadsClass}>
                {coordinators.map((coordinator) => {
                  const hasFooter = Boolean(
                    coordinator.links?.lattesUrl || content.coordinatorBadge,
                  );
                  const photoUrl = coordinator.photoUrl ?? null;
                  const showPhoto = Boolean(photoUrl) && !failedPhotoUrls.has(photoUrl!);

                  return (
                    <article
                      key={coordinator.id}
                      className="nupee-team__lead"
                      aria-labelledby={`team-coordinator-${coordinator.id}`}
                    >
                      <div>
                        <div className="nupee-team__lead-top">
                          <div>
                            {coordinator.role ? (
                              <span className="nupee-team__lead-kicker">{coordinator.role}</span>
                            ) : null}
                            <h3
                              id={`team-coordinator-${coordinator.id}`}
                              className="nupee-team__lead-name"
                            >
                              {coordinator.name}
                            </h3>
                          </div>
                          {showPhoto ? (
                            <img
                              className="nupee-team__lead-photo"
                              src={photoUrl!}
                              alt={`Retrato de ${coordinator.name}`}
                              onError={() => markPhotoFailed(photoUrl!)}
                            />
                          ) : (
                            <EndodonticMotif className="nupee-team__lead-motif" />
                          )}
                        </div>
                        {coordinator.bio ? (
                          <p className="nupee-team__lead-bio">{coordinator.bio}</p>
                        ) : null}
                      </div>

                      {hasFooter ? (
                        <div className="nupee-team__lead-footer">
                          {coordinator.links?.lattesUrl ? (
                            <LattesLink
                              className="nupee-team__lead-link"
                              url={coordinator.links.lattesUrl}
                              memberName={coordinator.name}
                            />
                          ) : null}
                          {content.coordinatorBadge ? (
                            <span className="nupee-team__lead-tag">
                              {content.coordinatorBadge}
                            </span>
                          ) : null}
                        </div>
                      ) : null}
                    </article>
                  );
                })}
              </div>
            ) : null}

            {hasDirectoryPanels ? (
              <div className="nupee-team__directory-stack">
                {renderDirectoryPanel(
                  'faculty',
                  content.faculty,
                  facultyMembers,
                  failedPhotoUrls,
                  markPhotoFailed,
                )}
                {renderDirectoryPanel(
                  'students',
                  content.students,
                  students,
                  failedPhotoUrls,
                  markPhotoFailed,
                )}
              </div>
            ) : null}
          </div>
        ) : null}
      </Container>
    </section>
  );
}
