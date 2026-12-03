import type { ReactNode } from 'react';
import type { InstitutionalContact } from '../../types/institutional';
import { Footer } from './Footer';
import { Header } from './Header';
import './layout.css';

interface SiteLayoutProps {
  children: ReactNode;
  footerSummary?: string | null;
  contact?: InstitutionalContact | null;
}

export function SiteLayout({ children, footerSummary, contact }: SiteLayoutProps) {
  return (
    <div className="nupee-layout">
      <a className="skip-link" href="#main-content">
        Pular para o conteúdo principal
      </a>
      <Header />
      <main id="main-content" className="nupee-main" tabIndex={-1}>
        {children}
      </main>
      <Footer summary={footerSummary} contact={contact} />
    </div>
  );
}
