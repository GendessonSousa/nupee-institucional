import { Container } from '../components/ui/Container';
import { SectionHeading } from '../components/ui/SectionHeading';
import type { PillarItem } from '../types/institutional';
import './PillarsSection.css';

interface PillarsSectionProps {
  pillars: PillarItem[];
}

export function PillarsSection({ pillars }: PillarsSectionProps) {
  return (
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
              subtitle="Integração dos pilares universitários aplicados ao estudo científico e à prática clínica em Endodontia."
            />
            <span className="nupee-provisional-note">
              Textos preliminares do site atual • Em validação (Issue #4)
            </span>
          </div>

          <ol className="nupee-pillars__list">
            {pillars.map((pillar) => (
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
  );
}
