import { SiteLayout } from './components/layout/SiteLayout';
import { Container } from './components/ui/Container';
import { EndodonticMotif } from './components/ui/EndodonticMotif';
import { SectionHeading } from './components/ui/SectionHeading';
import { INSTITUTIONAL_PRELIMINARY_CONTENT } from './data/institutionalContent';
import { AboutSection } from './sections/AboutSection';
import { HeroSection } from './sections/HeroSection';
import { PillarsSection } from './sections/PillarsSection';
import { PurposeSection } from './sections/PurposeSection';
import './App.css';

export function App() {
  const content = INSTITUTIONAL_PRELIMINARY_CONTENT;

  return (
    <SiteLayout>
      <HeroSection
        eyebrow={content.heroEyebrow}
        description={content.heroDescription}
        quoteText={content.quoteText}
        quoteAuthor={content.quoteAuthor}
      />

      <AboutSection aboutSummary={content.aboutSummary} partner={content.partner} />

      <PillarsSection pillars={content.pillars} />

      <PurposeSection info={content} />

      {/* 04. Equipe (espaço estrutural reservado até a Issue #8) */}
      <section id="equipe" className="nupee-team" aria-labelledby="team-title">
        <Container>
          <SectionHeading
            id="team-title"
            kicker="04 • Equipe de Pesquisa"
            title={
              <>
                Estrutura assimétrica para <em>coordenação e discentes</em>.
              </>
            }
            subtitle="Na Issue #8 e nas entregas dinâmicas, os integrantes ativos serão carregados do backend e ordenados pelo painel administrativo."
          />

          <div className="nupee-team__layout">
            <article className="nupee-team__lead-slot" aria-label="Destaque reservado para coordenação">
              <div className="nupee-team__lead-top">
                <div>
                  <span className="nupee-team__lead-kicker">Coordenação Docente</span>
                  <h3 className="nupee-team__lead-title">[Espaço reservado — Docente]</h3>
                </div>
                <EndodonticMotif className="nupee-team__lead-motif" />
              </div>
              <p className="nupee-team__lead-desc">
                [CONTEÚDO PROVISÓRIO] Destaque assimétrico para foto autorizada, titulação, linha de
                atuação e link acadêmico após validação na Issue #4.
              </p>
            </article>

            <div className="nupee-team__members-panel">
              <div>
                <span className="nupee-provisional-note">
                  Lista oficial e fotos em validação (Issue #4 / Issue #8)
                </span>
              </div>

              <div className="nupee-team__slots">
                <div className="nupee-team__slot">
                  <span className="nupee-team__slot-label">DISCENTE 01</span>
                  <p className="nupee-team__slot-name">[Nome a confirmar]</p>
                  <p className="nupee-team__slot-role">Pesquisador(a) Discente</p>
                </div>
                <div className="nupee-team__slot">
                  <span className="nupee-team__slot-label">DISCENTE 02</span>
                  <p className="nupee-team__slot-name">[Nome a confirmar]</p>
                  <p className="nupee-team__slot-role">Pesquisador(a) Discente</p>
                </div>
                <div className="nupee-team__slot">
                  <span className="nupee-team__slot-label">DISCENTE 03</span>
                  <p className="nupee-team__slot-name">[Nome a confirmar]</p>
                  <p className="nupee-team__slot-role">Pesquisador(a) Discente</p>
                </div>
                <div className="nupee-team__slot">
                  <span className="nupee-team__slot-label">DISCENTE 04</span>
                  <p className="nupee-team__slot-name">[Nome a confirmar]</p>
                  <p className="nupee-team__slot-role">Pesquisador(a) Discente</p>
                </div>
              </div>
            </div>
          </div>
        </Container>
      </section>
    </SiteLayout>
  );
}

export default App;
