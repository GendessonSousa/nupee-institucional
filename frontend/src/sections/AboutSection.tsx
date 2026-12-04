import fluorescenceMicroscopyImg from '../assets/scientific/fluorescence-microscopy.jpg';
import { Container } from '../components/ui/Container';
import { SectionHeading } from '../components/ui/SectionHeading';
import type { InstitutionalPartner } from '../types/institutional';
import './AboutSection.css';

interface AboutSectionProps {
  aboutSummary: string;
  partner: InstitutionalPartner;
}

export function AboutSection({ aboutSummary, partner }: AboutSectionProps) {
  return (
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
              kicker="01 • Sobre o NUPEE"
              title={
                <>
                  Rigor científico conectado à <em>prática endodôntica</em>.
                </>
              }
            />
            <p className="nupee-about__text">{aboutSummary}</p>

            <div className="nupee-about__partner">
              <span className="nupee-about__partner-kicker">Parceria Institucional</span>
              <h3 className="nupee-about__partner-title">{partner.name}</h3>
              <p className="nupee-about__partner-desc">{partner.description}</p>
              <a
                className="nupee-about__partner-link"
                href={partner.url}
                target="_blank"
                rel="noopener noreferrer"
              >
                {`Acessar site institucional de ${partner.name}`}{' '}
                <span className="sr-only">(abre em nova aba)</span>
              </a>
            </div>

            <span className="nupee-provisional-note nupee-provisional-note--dark">
              Referência preliminar do site atual • Em validação (Issue #4)
            </span>
          </div>
        </div>
      </Container>
    </section>
  );
}
