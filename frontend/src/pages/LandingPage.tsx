import { useCallback, useEffect, useRef, useState } from 'react';
import { SiteLayout } from '../components/layout/SiteLayout';
import { Button } from '../components/ui/Button';
import { Container } from '../components/ui/Container';
import { TEAM_GROUP_PHOTO, TEAM_SECTION_CONTENT } from '../data/teamContent';
import { AboutSection } from '../sections/AboutSection';
import { HeroSection } from '../sections/HeroSection';
import { PillarsSection } from '../sections/PillarsSection';
import { PurposeSection } from '../sections/PurposeSection';
import { TeamSection } from '../sections/TeamSection';
import { publicSiteService } from '../services/publicSiteService';
import { ApiError } from '../types/api';
import type { InstitutionalInfo } from '../types/institutional';
import type { TeamMember } from '../types/team';

export function LandingPage() {
  const [institutional, setInstitutional] = useState<InstitutionalInfo | null>(null);
  const [institutionalLoading, setInstitutionalLoading] = useState(true);
  const [institutionalError, setInstitutionalError] = useState<string | null>(null);

  const [teamMembers, setTeamMembers] = useState<TeamMember[]>([]);
  const [teamLoading, setTeamLoading] = useState(true);
  const [teamError, setTeamError] = useState<string | null>(null);

  const institutionalControllerRef = useRef<AbortController | null>(null);
  const teamControllerRef = useRef<AbortController | null>(null);

  const loadInstitutional = useCallback(async () => {
    institutionalControllerRef.current?.abort();
    const controller = new AbortController();
    institutionalControllerRef.current = controller;

    setInstitutionalLoading(true);
    setInstitutionalError(null);
    try {
      const response = await publicSiteService.getPublicInstitutional(controller.signal);
      if (!controller.signal.aborted && institutionalControllerRef.current === controller) {
        setInstitutional(response);
      }
    } catch (error) {
      if (controller.signal.aborted || (error instanceof Error && error.name === 'AbortError')) {
        return;
      }
      if (institutionalControllerRef.current !== controller) {
        return;
      }
      setInstitutional(null);
      setInstitutionalError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível carregar as informações institucionais no momento.',
      );
    } finally {
      if (!controller.signal.aborted && institutionalControllerRef.current === controller) {
        setInstitutionalLoading(false);
      }
    }
  }, []);

  const loadTeam = useCallback(async () => {
    teamControllerRef.current?.abort();
    const controller = new AbortController();
    teamControllerRef.current = controller;

    setTeamLoading(true);
    setTeamError(null);
    try {
      const response = await publicSiteService.getPublicTeam(controller.signal);
      if (!controller.signal.aborted && teamControllerRef.current === controller) {
        setTeamMembers(response);
      }
    } catch (error) {
      if (controller.signal.aborted || (error instanceof Error && error.name === 'AbortError')) {
        return;
      }
      if (teamControllerRef.current !== controller) {
        return;
      }
      setTeamMembers([]);
      setTeamError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível carregar a lista de integrantes no momento.',
      );
    } finally {
      if (!controller.signal.aborted && teamControllerRef.current === controller) {
        setTeamLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    void loadInstitutional();
    void loadTeam();
    return () => {
      institutionalControllerRef.current?.abort();
      teamControllerRef.current?.abort();
    };
  }, [loadInstitutional, loadTeam]);

  return (
    <SiteLayout
      footerSummary={institutional?.footerSummary}
      contact={institutional?.contact}
    >
      {institutionalLoading ? (
        <section className="nupee-public-band" aria-label="Carregamento do conteúdo institucional">
          <Container>
            <div className="nupee-public-status" role="status" aria-live="polite">
              <p className="nupee-public-status__title">Carregando informações institucionais...</p>
              <p className="nupee-public-status__text">
                Aguarde um instante enquanto buscamos o conteúdo oficial do NUPEE.
              </p>
            </div>
          </Container>
        </section>
      ) : null}

      {!institutionalLoading && institutionalError ? (
        <section className="nupee-public-band" aria-label="Erro ao carregar conteúdo institucional">
          <Container>
            <div className="nupee-public-status nupee-public-status--error" role="alert">
              <h1 className="nupee-public-status__title">
                Não foi possível carregar o conteúdo institucional
              </h1>
              <p className="nupee-public-status__text">{institutionalError}</p>
              <div>
                <Button
                  type="button"
                  variant="primary"
                  size="md"
                  onClick={() => void loadInstitutional()}
                >
                  Tentar novamente
                </Button>
              </div>
            </div>
          </Container>
        </section>
      ) : null}

      {!institutionalLoading && !institutionalError && institutional ? (
        <>
          <HeroSection
            eyebrow={institutional.heroEyebrow}
            description={institutional.heroDescription}
            quoteText={institutional.quoteText}
            quoteAuthor={institutional.quoteAuthor}
          />

          <AboutSection
            aboutSummary={institutional.aboutSummary}
            partner={institutional.partner}
          />

          <PillarsSection pillars={institutional.pillars} />

          <PurposeSection info={institutional} />
        </>
      ) : null}

      <TeamSection
        members={teamMembers}
        groupPhoto={TEAM_GROUP_PHOTO}
        content={TEAM_SECTION_CONTENT}
        loading={teamLoading}
        error={teamError}
        onRetry={() => void loadTeam()}
      />
    </SiteLayout>
  );
}
