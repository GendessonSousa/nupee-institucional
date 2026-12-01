import type { ReactNode } from 'react';
import './ui.css';

interface SectionHeadingProps {
  title: ReactNode;
  kicker?: string;
  subtitle?: string;
  tone?: 'light' | 'dark';
  id?: string;
}

export function SectionHeading({
  title,
  kicker,
  subtitle,
  tone = 'light',
  id,
}: SectionHeadingProps) {
  const classes =
    tone === 'dark'
      ? 'nupee-section-heading nupee-section-heading--dark'
      : 'nupee-section-heading';

  return (
    <header className={classes}>
      {kicker ? <span className="nupee-section-heading__kicker">{kicker}</span> : null}
      <h2 id={id} className="nupee-section-heading__title">
        {title}
      </h2>
      {subtitle ? <p className="nupee-section-heading__subtitle">{subtitle}</p> : null}
    </header>
  );
}
