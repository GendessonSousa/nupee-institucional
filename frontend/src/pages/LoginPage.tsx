import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import nupeeLogo from '../assets/institutional/NupeeLogo.png';
import { Button } from '../components/ui/Button';
import { useAuth } from '../contexts/AuthContext';
import { ApiError } from '../types/api';
import '../styles/admin.css';

interface LoginLocationState {
  from?: string;
}

interface LoginFieldErrors {
  email?: string;
  password?: string;
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function resolveRedirectTarget(state: unknown): string {
  if (state && typeof state === 'object' && 'from' in state) {
    const candidate = (state as LoginLocationState).from;
    if (typeof candidate === 'string' && candidate.startsWith('/') && !candidate.startsWith('//')) {
      return candidate;
    }
  }
  return '/admin/institucional';
}

export function LoginPage() {
  const { status, sessionNotice, login, clearSessionNotice } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fieldErrors, setFieldErrors] = useState<LoginFieldErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const redirectTarget = resolveRedirectTarget(location.state);

  if (status === 'loading') {
    return (
      <main className="nupee-auth-status" role="status" aria-live="polite">
        <div className="nupee-auth-status__card">
          <p className="nupee-auth-status__title">Verificando sessão...</p>
          <p className="nupee-auth-status__text">Aguarde enquanto confirmamos seu acesso.</p>
        </div>
      </main>
    );
  }

  if (status === 'authenticated') {
    return <Navigate to={redirectTarget} replace />;
  }

  function validateForm(): LoginFieldErrors {
    const nextErrors: LoginFieldErrors = {};
    const trimmedEmail = email.trim();

    if (!trimmedEmail) {
      nextErrors.email = 'Informe o e-mail administrativo.';
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      nextErrors.email = 'Informe um e-mail válido.';
    }

    if (!password) {
      nextErrors.password = 'Informe a senha.';
    }

    return nextErrors;
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }

    setSubmitError(null);
    clearSessionNotice();

    const validationErrors = validateForm();
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      return;
    }

    setFieldErrors({});
    setSubmitting(true);
    try {
      await login({ email: email.trim(), password });
      navigate(redirectTarget, { replace: true });
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status === 400 && error.fieldErrors.length > 0) {
          const mappedErrors: LoginFieldErrors = {};
          for (const item of error.fieldErrors) {
            if (item.field === 'email' && !mappedErrors.email) {
              mappedErrors.email = item.message;
            } else if (item.field === 'password' && !mappedErrors.password) {
              mappedErrors.password = item.message;
            }
          }
          setFieldErrors(mappedErrors);
        }
        setSubmitError(error.message);
      } else {
        setSubmitError('Não foi possível conectar ao servidor. Tente novamente.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="nupee-login-page">
      <section className="nupee-login-card" aria-labelledby="login-heading">
        <header className="nupee-login-card__header">
          <div className="nupee-login-card__brand">
            <img
              className="nupee-login-card__logo"
              src={nupeeLogo}
              alt="Logotipo do NUPEE"
              width={40}
              height={40}
            />
            <div>
              <span className="nupee-login-card__eyebrow">Painel Administrativo</span>
              <h1 id="login-heading" className="nupee-login-card__title">
                Acesso restrito
              </h1>
            </div>
          </div>
          <p className="nupee-login-card__subtitle">
            Entre com sua conta administrativa para gerenciar as informações institucionais do NUPEE.
          </p>
        </header>

        {sessionNotice ? (
          <div className="nupee-alert nupee-alert--info" role="status" aria-live="polite">
            {sessionNotice}
          </div>
        ) : null}

        {submitError ? (
          <div className="nupee-alert nupee-alert--error" role="alert">
            {submitError}
          </div>
        ) : null}

        <form className="nupee-form-grid" onSubmit={(e) => void handleSubmit(e)} noValidate>
          <div className="nupee-field">
            <label htmlFor="login-email" className="nupee-field__label">
              E-mail<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="email"
              className="nupee-field__control"
              value={email}
              onChange={(event) => {
                setEmail(event.target.value);
                if (fieldErrors.email) {
                  setFieldErrors((prev) => ({ ...prev, email: undefined }));
                }
              }}
              aria-invalid={Boolean(fieldErrors.email)}
              aria-describedby={fieldErrors.email ? 'login-email-error' : undefined}
              disabled={submitting}
            />
            {fieldErrors.email ? (
              <span id="login-email-error" className="nupee-field__error">
                {fieldErrors.email}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="login-password" className="nupee-field__label">
              Senha<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              className="nupee-field__control"
              value={password}
              onChange={(event) => {
                setPassword(event.target.value);
                if (fieldErrors.password) {
                  setFieldErrors((prev) => ({ ...prev, password: undefined }));
                }
              }}
              aria-invalid={Boolean(fieldErrors.password)}
              aria-describedby={fieldErrors.password ? 'login-password-error' : undefined}
              disabled={submitting}
            />
            {fieldErrors.password ? (
              <span id="login-password-error" className="nupee-field__error">
                {fieldErrors.password}
              </span>
            ) : null}
          </div>

          <Button type="submit" variant="primary" size="md" disabled={submitting}>
            {submitting ? 'Entrando...' : 'Entrar no painel'}
          </Button>
        </form>

        <footer className="nupee-login-card__footer">
          <Link to="/">Voltar para o site institucional</Link>
        </footer>
      </section>
    </main>
  );
}
