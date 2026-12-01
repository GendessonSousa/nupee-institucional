import { Container } from '../components/ui/Container';
import { SectionHeading } from '../components/ui/SectionHeading';
import type { InstitutionalInfo } from '../types/institutional';
import './PurposeSection.css';

interface PurposeSectionProps {
  info: Pick<InstitutionalInfo, 'mission' | 'vision' | 'values' | 'objectives'>;
}

interface PurposeEntry {
  index: string;
  label: string;
  title: string;
  text: string;
}

export function PurposeSection({ info }: PurposeSectionProps) {
  const entries: PurposeEntry[] = [
    { index: '01', label: 'Propósito', title: 'Missão', text: info.mission },
    { index: '02', label: 'Horizonte', title: 'Visão', text: info.vision },
    { index: '03', label: 'Princípios', title: 'Valores', text: info.values },
    { index: '04', label: 'Metas', title: 'Objetivos', text: info.objectives },
  ];

  return (
    <section id="diretrizes" className="nupee-purpose" aria-labelledby="purpose-title">
      <Container>
        <div className="nupee-purpose__header">
          <SectionHeading
            id="purpose-title"
            kicker="03 • Diretrizes Institucionais"
            title={
              <>
                Missão, visão, valores e <em>objetivos</em>.
              </>
            }
            subtitle="Fundamentos que orientam a atuação científica, acadêmica e extensionista do NUPEE."
          />
          <span className="nupee-provisional-note">
            Textos preliminares do site atual • Em validação (Issue #4)
          </span>
        </div>

        <div className="nupee-purpose__grid">
          {entries.map((entry) => (
            <article key={entry.index} className="nupee-purpose-item">
              <span className="nupee-purpose-item__meta">
                {entry.index} • {entry.label}
              </span>
              <h3 className="nupee-purpose-item__title">{entry.title}</h3>
              <p className="nupee-purpose-item__text">{entry.text}</p>
            </article>
          ))}
        </div>
      </Container>
    </section>
  );
}
