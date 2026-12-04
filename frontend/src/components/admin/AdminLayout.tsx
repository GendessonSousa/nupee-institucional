import { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import nupeeLogo from '../../assets/institutional/NupeeLogo.png';
import { useAuth } from '../../contexts/AuthContext';
import { Button } from '../ui/Button';
import { Container } from '../ui/Container';
import '../../styles/admin.css';

export function AdminLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [loggingOut, setLoggingOut] = useState(false);

  async function handleLogout() {
    if (loggingOut) {
      return;
    }
    setLoggingOut(true);
    try {
      await logout();
      navigate('/login', { replace: true });
    } finally {
      setLoggingOut(false);
    }
  }

  return (
    <div className="nupee-admin-shell">
      <a className="skip-link" href="#admin-main-content">
        Pular para o conteúdo principal
      </a>
      <header className="nupee-admin-header">
        <Container>
          <div className="nupee-admin-header__inner">
            <Link to="/admin/institucional" className="nupee-admin-brand">
              <img
                className="nupee-admin-brand__logo"
                src={nupeeLogo}
                alt="Logotipo do NUPEE"
                width={36}
                height={36}
              />
              <span className="nupee-admin-brand__name">NUPEE</span>
              <span className="nupee-admin-brand__badge">Painel Administrativo</span>
            </Link>

            <div className="nupee-admin-header__actions">
              {user ? (
                <div className="nupee-admin-user">
                  <span className="nupee-admin-user__name">{user.name}</span>
                  <span className="nupee-admin-user__email">{user.email}</span>
                </div>
              ) : null}

              <Button
                variant="outline-light"
                size="sm"
                onClick={() => void handleLogout()}
                disabled={loggingOut}
              >
                {loggingOut ? 'Saindo...' : 'Sair'}
              </Button>
            </div>
          </div>
        </Container>
      </header>

      <nav className="nupee-admin-nav" aria-label="Navegação administrativa">
        <Container>
          <div className="nupee-admin-nav__inner">
            <div className="nupee-admin-nav__links">
              <NavLink
                to="/admin/institucional"
                className={({ isActive }) =>
                  isActive
                    ? 'nupee-admin-nav__link nupee-admin-nav__link--active'
                    : 'nupee-admin-nav__link'
                }
              >
                Informações Institucionais
              </NavLink>
              <NavLink
                to="/admin/equipe"
                className={({ isActive }) =>
                  isActive
                    ? 'nupee-admin-nav__link nupee-admin-nav__link--active'
                    : 'nupee-admin-nav__link'
                }
              >
                Equipe
              </NavLink>
            </div>

            <Link to="/" className="nupee-admin-nav__public">
              Ver site público
            </Link>
          </div>
        </Container>
      </nav>

      <main id="admin-main-content" className="nupee-admin-main" tabIndex={-1}>
        <Container>
          <Outlet />
        </Container>
      </main>
    </div>
  );
}
