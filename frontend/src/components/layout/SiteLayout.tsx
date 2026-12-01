import type { ReactNode } from 'react';
import { Footer } from './Footer';
import { Header } from './Header';
import './layout.css';

interface SiteLayoutProps {
  children: ReactNode;
}

export function SiteLayout({ children }: SiteLayoutProps) {
  return (
    <div className="nupee-layout">
      <a className="skip-link" href="#main-content">
        Pular para o conteúdo principal
      </a>
      <Header />
      <main id="main-content" className="nupee-main" tabIndex={-1}>
        {children}
      </main>
      <Footer />
    </div>
  );
}
