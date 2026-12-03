import endodonticsMicroscopeImg from '../assets/scientific/endodontics-microscope.jpg';
import dentinTubulesSemImg from '../assets/scientific/dentin-tubules-sem.jpg';
import { LinkButton } from '../components/ui/Button';
import { Container } from '../components/ui/Container';
import { EndodonticMotif } from '../components/ui/EndodonticMotif';
import './HeroSection.css';

interface HeroSectionProps {
  eyebrow: string;
  description: string;
  quoteText?: string | null;
  quoteAuthor?: string | null;
}

export function HeroSection({
  eyebrow,
  description,
  quoteText,
  quoteAuthor,
}: HeroSectionProps) {
  return (
    <section id="inicio" className="nupee-hero" aria-labelledby="hero-title">
      <EndodonticMotif className="nupee-hero__motif" />
      <Container>
        <div className="nupee-hero__grid">
          <div className="nupee-hero__content">
            <span className="nupee-hero__eyebrow">{eyebrow}</span>
            <h1 id="hero-title" className="nupee-hero__title">
              Ciência, <em>pesquisa</em> e formação em Endodontia.
            </h1>
            <p className="nupee-hero__lead">{description}</p>

            {quoteText ? (
              <blockquote className="nupee-hero__quote">
                <span className="nupee-hero__quote-status">
                  Citação preliminar (sujeita à validação institucional)
                </span>
                <p className="nupee-hero__quote-text">“{quoteText}”</p>
                {quoteAuthor ? (
                  <cite className="nupee-hero__quote-author">— {quoteAuthor}</cite>
                ) : null}
              </blockquote>
            ) : null}

            <span className="nupee-provisional-note">
              Textos e marca provisórios • Em validação (Issue #4)
            </span>

            <div className="nupee-hero__actions">
              <LinkButton href="#eixos" variant="primary" size="lg">
                Eixos de atuação
              </LinkButton>
              <LinkButton href="#sobre" variant="outline" size="lg">
                Sobre o NUPEE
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
  );
}
