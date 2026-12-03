import { useCallback, useEffect, useState } from 'react';
import { InstitutionalForm } from '../components/admin/InstitutionalForm';
import { Button } from '../components/ui/Button';
import { institutionalAdminService } from '../services/institutionalAdminService';
import { ApiError } from '../types/api';
import type { InstitutionalInfo } from '../types/institutional';
import '../styles/admin.css';

function formatUpdatedAt(value?: string): string | null {
  if (!value) {
    return null;
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return null;
  }
  return new Intl.DateTimeFormat('pt-BR', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(date);
}

export function AdminInstitutionalPage() {
  const [data, setData] = useState<InstitutionalInfo | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const loadData = useCallback(async (signal?: AbortSignal) => {
    setLoading(true);
    setLoadError(null);
    try {
      const response = await institutionalAdminService.getInstitutionalInfo(signal);
      if (!signal?.aborted) {
        setData(response);
      }
    } catch (error) {
      if (signal?.aborted || (error instanceof Error && error.name === 'AbortError')) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      setLoadError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível carregar as informações institucionais.',
      );
    } finally {
      if (!signal?.aborted) {
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    void loadData(controller.signal);
    return () => controller.abort();
  }, [loadData]);

  async function handleSave(updatedDraft: InstitutionalInfo): Promise<InstitutionalInfo> {
    const saved = await institutionalAdminService.updateInstitutionalInfo(updatedDraft);
    setData(saved);
    return saved;
  }

  const formattedUpdatedAt = formatUpdatedAt(data?.updatedAt);

  return (
    <section aria-labelledby="admin-institutional-heading">
      <header className="nupee-admin-page-head">
        <h1 id="admin-institutional-heading" className="nupee-admin-page-head__title">
          Informações Institucionais
        </h1>
        <p className="nupee-admin-page-head__subtitle">
          Edite os textos institucionais, pilares acadêmicos e canais de contato publicados no site do NUPEE.
        </p>
        {formattedUpdatedAt ? (
          <span className="nupee-admin-page-head__meta">
            Última atualização registrada: {formattedUpdatedAt}
          </span>
        ) : null}
      </header>

      {loading ? (
        <div className="nupee-alert nupee-alert--info" role="status" aria-live="polite">
          Carregando informações institucionais...
        </div>
      ) : null}

      {!loading && loadError ? (
        <div className="nupee-inst-block" role="alert">
          <p className="nupee-alert nupee-alert--error">{loadError}</p>
          <div>
            <Button variant="primary" size="sm" onClick={() => void loadData()}>
              Tentar novamente
            </Button>
          </div>
        </div>
      ) : null}

      {!loading && !loadError && data ? (
        <InstitutionalForm initialData={data} onSave={handleSave} />
      ) : null}
    </section>
  );
}
