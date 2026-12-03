import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../../contexts/AuthContext';
import { Button } from '../ui/Button';

export function ProtectedRoute() {
  const { status, sessionCheckError, refreshSession } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return (
      <main className="nupee-auth-status" role="status" aria-live="polite">
        <div className="nupee-auth-status__card">
          <p className="nupee-auth-status__title">Verificando sessão administrativa...</p>
          <p className="nupee-auth-status__text">Aguarde um instante enquanto confirmamos suas credenciais.</p>
        </div>
      </main>
    );
  }

  if (status === 'error') {
    return (
      <main className="nupee-auth-status" role="alert">
        <div className="nupee-auth-status__card">
          <h1 className="nupee-auth-status__heading">Falha ao verificar a sessão</h1>
          <p className="nupee-auth-status__text">
            {sessionCheckError ?? 'Não foi possível conectar ao servidor no momento.'}
          </p>
          <Button variant="primary" onClick={() => void refreshSession()}>
            Tentar novamente
          </Button>
        </div>
      </main>
    );
  }

  if (status !== 'authenticated') {
    const requestedPath = `${location.pathname}${location.search}${location.hash}`;
    return <Navigate to="/login" replace state={{ from: requestedPath }} />;
  }

  return <Outlet />;
}
