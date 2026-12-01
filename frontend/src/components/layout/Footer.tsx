import { Container } from '../ui/Container';
import { SITE_NAV_ITEMS } from './Header';
import './layout.css';

export function Footer() {
  return (
    <footer id="contato" className="nupee-footer">
      <Container>
        <div className="nupee-footer__layout">
          <div>
            <span className="nupee-footer__kicker">04 • Contato e Identidade Institucional</span>
            <p className="nupee-footer__statement">
              Ciência, pesquisa e formação em Endodontia.
            </p>
            <p className="nupee-footer__note">
              [CONTEÚDO PROVISÓRIO] Espaço reservado para descrição institucional curta e referência
              ao vínculo acadêmico após validação com a coordenação do NUPEE.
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
              <p className="nupee-footer__placeholder">
                E-mail institucional, redes sociais e localização oficial serão exibidos nesta área
                na Issue #8 após confirmação.
              </p>
            </div>
          </div>
        </div>

        <div className="nupee-footer__colophon">
          <p>NUPEE Institucional — Direção visual base (Issue #5)</p>
          <p>
            Imagens científicas (Wikimedia Commons): CC BY 4.0 (O. Dugornay/Ifremer) e CC BY-SA 4.0
            (Endodontist NYC; Daood et al.)
          </p>
        </div>
      </Container>
    </footer>
  );
}
