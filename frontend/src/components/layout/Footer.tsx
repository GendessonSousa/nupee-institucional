import type { InstitutionalContact } from '../../types/institutional';
import { Container } from '../ui/Container';
import { SITE_NAV_ITEMS } from './Header';
import './layout.css';

interface FooterProps {
  summary?: string | null;
  contact?: InstitutionalContact | null;
}

export function Footer({ summary, contact }: FooterProps) {
  return (
    <footer id="contato" className="nupee-footer">
      <Container>
        <div className="nupee-footer__layout">
          <div>
            <span className="nupee-footer__kicker">05 • Contato e Identidade Institucional</span>
            <p className="nupee-footer__statement">
              Ciência, pesquisa e formação em Endodontia.
            </p>
            {summary ? <p className="nupee-footer__note">{summary}</p> : null}
            <p className="nupee-footer__status">
              Conteúdo institucional preliminar • Em validação (Issue #4)
            </p>
          </div>

          <div className="nupee-footer__columns">
            <nav aria-label="Links do rodapé">
              <h2 className="nupee-footer__heading">Índice</h2>
              <ul className="nupee-footer__list">
                <li>
                  <a className="nupee-footer__link" href="#inicio">
                    Início
                  </a>
                </li>
                {SITE_NAV_ITEMS.map((item) => (
                  <li key={item.href}>
                    <a className="nupee-footer__link" href={item.href}>
                      {item.label}
                    </a>
                  </li>
                ))}
              </ul>
            </nav>

            <div>
              <h2 className="nupee-footer__heading">Canais Oficiais</h2>
              {contact ? (
                <ul className="nupee-footer__channels">
                  <li>
                    <span className="nupee-footer__channel-label">E-mail</span>
                    <a className="nupee-footer__link" href={`mailto:${contact.email}`}>
                      {contact.email}
                    </a>
                  </li>
                  <li>
                    <span className="nupee-footer__channel-label">Instagram</span>
                    <a
                      className="nupee-footer__link"
                      href={contact.instagramUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      {contact.instagramHandle}{' '}
                      <span className="sr-only">(Instagram, abre em nova aba)</span>
                    </a>
                  </li>
                </ul>
              ) : (
                <p className="nupee-footer__note">
                  Canais institucionais disponíveis assim que o conteúdo oficial for carregado.
                </p>
              )}
            </div>
          </div>
        </div>

        <div className="nupee-footer__colophon">
          <p>NUPEE — Núcleo de Pesquisa e Estudos em Endodontia</p>
          <p>
            Imagens científicas (Wikimedia Commons): CC BY 4.0 (O. Dugornay/Ifremer) e CC BY-SA 4.0
            (Endodontist NYC; Daood et al.)
          </p>
        </div>
      </Container>
    </footer>
  );
}
