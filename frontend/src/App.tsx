import endodonticsMicroscopeImg from './assets/scientific/endodontics-microscope.jpg';
import dentinTubulesSemImg from './assets/scientific/dentin-tubules-sem.jpg';
import fluorescenceMicroscopyImg from './assets/scientific/fluorescence-microscopy.jpg';
import { SiteLayout } from './components/layout/SiteLayout';
import { LinkButton } from './components/ui/Button';
import { Container } from './components/ui/Container';
import { EndodonticMotif } from './components/ui/EndodonticMotif';
import { SectionHeading } from './components/ui/SectionHeading';
import './App.css';

interface PillarPreview {
  index: string;
  title: string;
  description: string;
}

const PILLARS_PREVIEW: PillarPreview[] = [
  {
    index: '01',
    title: 'Ensino',
    description:
      '[CONTEÚDO PROVISÓRIO] Espaço reservado para os textos validados sobre formação científica, estudos dirigidos e fundamentos clínicos em Endodontia (Issue #6).',
  },
  {
    index: '02',
    title: 'Pesquisa',
    description:
      '[CONTEÚDO PROVISÓRIO] Espaço reservado para linhas de investigação laboratorial e clínica, iniciação científica e produção baseada em evidências (Issue #6).',
  },
  {
    index: '03',
    title: 'Extensão',
    description:
      '[CONTEÚDO PROVISÓRIO] Espaço reservado para ações educativas, integração acadêmica e impacto social vinculados ao núcleo (Issue #6).',
  },
];

export function App() {
  return (
    <SiteLayout>
      {/* 00. Hero editorial assimétrico */}
      <section id="inicio" className="nupee-hero" aria-labelledby="hero-title">
        <EndodonticMotif className="nupee-hero__motif" />
        <Container>
          <div className="nupee-hero__grid">
            <div className="nupee-hero__content">
              <span className="nupee-hero__eyebrow">NUPEE • Pesquisa em Endodontia</span>
              <h1 id="hero-title">
                Ciência, <em>pesquisa</em> e formação em Endodontia.
              </h1>
              <p className="nupee-hero__lead">
                [CONTEÚDO PROVISÓRIO — Aguardando validação] Direção visual base de editorial
                científico para o Núcleo de Pesquisa e Estudos em Endodontia. Textos definitivos
                entrarão na Issue #6.
              </p>
              <span className="nupee-provisional-note">
                Estrutura visual da Issue #5 • Sem conteúdo institucional definitivo
              </span>
              <div className="nupee-hero__actions">
                <LinkButton href="#eixos" variant="primary" size="lg">
                  Eixos de atuação
                </LinkButton>
                <LinkButton href="#sobre" variant="outline" size="lg">
                  Apresentação institucional
                </LinkButton>
              </div>
            </div>

            <div className="nupee-hero__visual">
              <figure className="nupee-hero__plate">
                <div className="nupee-hero__image-wrap">
                  <img
                    className="nupee-hero__image"
                    src={endodonticsMicroscopeImg}
                    alt="Microscópio operatório utilizado em Endodontia com radiografia radicular ao fundo"
                  />
                </div>
                <figcaption className="nupee-hero__caption">
                  <span>FIG. 01 — MICROSCOPIA ENDODÔNTICA</span>
                  <span>CC BY-SA 4.0</span>
                </figcaption>
              </figure>

              <figure className="nupee-hero__inset">
                <img
                  className="nupee-hero__inset-img"
                  src={dentinTubulesSemImg}
                  alt="Micrografia eletrônica de varredura (20.000x) mostrando túbulos dentinários"
                />
                <figcaption className="nupee-hero__inset-label">
                  MEV 20.000× • Túbulos dentinários (1 µm)
                </figcaption>
              </figure>
            </div>
          </div>
        </Container>
      </section>

      {/* 01. Apresentação institucional (bloco azul profundo) */}
      <section id="sobre" className="nupee-about" aria-labelledby="about-title">
        <Container>
          <div className="nupee-about__grid">
            <figure className="nupee-about__figure">
              <img
                className="nupee-about__img"
                src={fluorescenceMicroscopyImg}
                alt="Lâmina sob lente de microscópio óptico de fluorescência em ambiente laboratorial"
              />
              <figcaption className="nupee-about__figcaption">
                FIG. 02 — MICROSCOPIA DE FLUORESCÊNCIA • CC BY 4.0
              </figcaption>
            </figure>

            <div className="nupee-about__body">
              <SectionHeading
                id="about-title"
                tone="dark"
                kicker="01 • Apresentação Institucional"
                title={
                  <>
                    Rigor científico conectado à <em>prática endodôntica</em>.
                  </>
                }
              />
              <p className="nupee-about__text">
                [CONTEÚDO PROVISÓRIO] Esta faixa demonstra o contraste editorial em azul profundo
                para a futura seção Sobre, parceria institucional e diretrizes estratégicas (Missão,
                Visão, Valores e Objetivos — Issues #6 e #7).
              </p>
              <blockquote className="nupee-about__rule">
                Composição reservada para destaque editorial ou citação científica validada com a
                coordenação.
              </blockquote>
              <span className="nupee-provisional-note nupee-provisional-note--dark">
                Textos oficiais pendentes da validação institucional (Issue #4)
              </span>
            </div>
          </div>
        </Container>
      </section>

      {/* 02. Ensino, Pesquisa e Extensão (índice editorial numerado) */}
      <section id="eixos" className="nupee-pillars" aria-labelledby="pillars-title">
        <Container>
          <div className="nupee-pillars__grid">
            <div className="nupee-pillars__intro">
              <SectionHeading
                id="pillars-title"
                kicker="02 • Ensino, Pesquisa e Extensão"
                title={
                  <>
                    Três frentes articuladas em <em>produção acadêmica</em>.
                  </>
                }
                subtitle="Layout de índice editorial que substitui sequências genéricas de cards, mantendo leitura escaneável em mobile e desktop."
              />
              <span className="nupee-provisional-note">
                Demonstrativo estrutural • Conteúdo definitivo na Issue #6
              </span>
            </div>

            <ol className="nupee-pillars__list">
              {PILLARS_PREVIEW.map((pillar) => (
                <li key={pillar.index} className="nupee-pillar-row">
                  <span className="nupee-pillar-row__index" aria-hidden="true">
                    {pillar.index}
                  </span>
                  <div>
                    <h3 className="nupee-pillar-row__title">{pillar.title}</h3>
                    <p className="nupee-pillar-row__desc">{pillar.description}</p>
                  </div>
                </li>
              ))}
            </ol>
          </div>
        </Container>
      </section>

      {/* 03. Equipe (composição assimétrica) */}
      <section id="equipe" className="nupee-team" aria-labelledby="team-title">
        <Container>
          <SectionHeading
            id="team-title"
            kicker="03 • Equipe de Pesquisa"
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
