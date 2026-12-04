import nupeeLogo from '../../assets/institutional/NupeeLogo.png';
import { useEffect, useRef, useState } from 'react';
import { Container } from '../ui/Container';
import './layout.css';

export interface NavItem {
  code: string;
  label: string;
  href: string;
}

export const SITE_NAV_ITEMS: NavItem[] = [
  { code: '01', label: 'Apresentação', href: '#sobre' },
  { code: '02', label: 'Eixos', href: '#eixos' },
  { code: '03', label: 'Diretrizes', href: '#diretrizes' },
  { code: '04', label: 'Equipe', href: '#equipe' },
  { code: '05', label: 'Contato', href: '#contato' },
];

export function Header() {
  const [menuOpen, setMenuOpen] = useState(false);
  const headerRef = useRef<HTMLElement>(null);
  const toggleButtonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!menuOpen) {
      return;
    }

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setMenuOpen(false);
        toggleButtonRef.current?.focus();
      }
    }

    function handlePointerDown(event: PointerEvent) {
      const target = event.target as Node | null;
      if (headerRef.current && target && !headerRef.current.contains(target)) {
        setMenuOpen(false);
      }
    }

    function handleResize() {
      if (window.innerWidth >= 1024) {
        setMenuOpen(false);
      }
    }

    window.addEventListener('keydown', handleKeyDown);
    document.addEventListener('pointerdown', handlePointerDown);
    window.addEventListener('resize', handleResize);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      document.removeEventListener('pointerdown', handlePointerDown);
      window.removeEventListener('resize', handleResize);
    };
  }, [menuOpen]);

  function handleNavClick() {
    setMenuOpen(false);
  }

  return (
    <header ref={headerRef} className="nupee-header">
      <Container>
        <div className="nupee-header__inner">
          <a
            href="#inicio"
            className="nupee-brand"
            aria-label="NUPEE — Núcleo de Pesquisa e Estudos em Endodontia"
          >
            <img
              className="nupee-brand__logo"
              src={nupeeLogo}
              alt="Logotipo oficial do NUPEE — Núcleo de Pesquisa e Estudos em Endodontia"
              width={46}
              height={46}
            />
            <span className="nupee-brand__sigla">NUPEE</span>
            <span className="nupee-brand__divider" aria-hidden="true" />
            <span className="nupee-brand__meta">
              <span className="nupee-brand__title">Pesquisa em Endodontia</span>
            </span>
          </a>

          <nav className="nupee-nav-desktop" aria-label="Navegação principal">
            <ul className="nupee-nav-desktop__list">
              {SITE_NAV_ITEMS.map((item) => (
                <li key={item.href}>
                  <a className="nupee-nav-desktop__link" href={item.href}>
                    <span className="nupee-nav-desktop__num" aria-hidden="true">
                      {item.code}
                    </span>
                    <span>{item.label}</span>
                  </a>
                </li>
              ))}
            </ul>
          </nav>

          <button
            ref={toggleButtonRef}
            type="button"
            className="nupee-menu-toggle"
            aria-expanded={menuOpen}
            aria-controls="mobile-navigation"
            aria-label={menuOpen ? 'Fechar menu de navegação' : 'Abrir menu de navegação'}
            onClick={() => setMenuOpen((prev) => !prev)}
          >
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              {menuOpen ? (
                <path
                  d="M6 6L18 18M18 6L6 18"
                  stroke="currentColor"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                />
              ) : (
                <path
                  d="M4 7H20M4 12H20M4 17H20"
                  stroke="currentColor"
                  strokeWidth="2.2"
                  strokeLinecap="round"
                />
              )}
            </svg>
          </button>
        </div>
      </Container>

      {menuOpen ? (
        <nav id="mobile-navigation" className="nupee-nav-mobile" aria-label="Navegação mobile">
          <Container>
            <ul className="nupee-nav-mobile__list">
              {SITE_NAV_ITEMS.map((item) => (
                <li key={item.href}>
                  <a
                    className="nupee-nav-mobile__link"
                    href={item.href}
                    onClick={handleNavClick}
                  >
                    <span className="nupee-nav-desktop__num" aria-hidden="true">
                      {item.code}
                    </span>
                    <span>{item.label}</span>
                  </a>
                </li>
              ))}
            </ul>
          </Container>
        </nav>
      ) : null}
    </header>
  );
}
