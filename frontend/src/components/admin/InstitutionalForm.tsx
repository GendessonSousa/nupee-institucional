import { useContext, useEffect, useState, type FormEvent } from 'react';
import { UNSAFE_DataRouterContext, useBlocker } from 'react-router-dom';
import { ApiError } from '../../types/api';
import type { InstitutionalInfo } from '../../types/institutional';
import { Button } from '../ui/Button';
import '../../styles/admin.css';

interface InstitutionalFormProps {
  initialData: InstitutionalInfo;
  onSave: (data: InstitutionalInfo) => Promise<InstitutionalInfo>;
}

interface InstitutionalFormValues {
  heroEyebrow: string;
  heroDescription: string;
  quoteText: string;
  quoteAuthor: string;
  aboutSummary: string;
  partnerName: string;
  partnerDescription: string;
  partnerUrl: string;
  teachingDescription: string;
  researchDescription: string;
  extensionDescription: string;
  mission: string;
  vision: string;
  values: string;
  objectives: string;
  footerSummary: string;
  contactEmail: string;
  instagramHandle: string;
  instagramUrl: string;
}

type FieldErrors = Record<string, string>;

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function findPillarDescription(info: InstitutionalInfo, index: string, fallbackPosition: number): string {
  const match = info.pillars.find((pillar) => pillar.index === index);
  return (match ?? info.pillars[fallbackPosition])?.description ?? '';
}

function toFormValues(info: InstitutionalInfo): InstitutionalFormValues {
  return {
    heroEyebrow: info.heroEyebrow ?? '',
    heroDescription: info.heroDescription ?? '',
    quoteText: info.quoteText ?? '',
    quoteAuthor: info.quoteAuthor ?? '',
    aboutSummary: info.aboutSummary ?? '',
    partnerName: info.partner?.name ?? '',
    partnerDescription: info.partner?.description ?? '',
    partnerUrl: info.partner?.url ?? '',
    teachingDescription: findPillarDescription(info, '01', 0),
    researchDescription: findPillarDescription(info, '02', 1),
    extensionDescription: findPillarDescription(info, '03', 2),
    mission: info.mission ?? '',
    vision: info.vision ?? '',
    values: info.values ?? '',
    objectives: info.objectives ?? '',
    footerSummary: info.footerSummary ?? '',
    contactEmail: info.contact?.email ?? '',
    instagramHandle: info.contact?.instagramHandle ?? '',
    instagramUrl: info.contact?.instagramUrl ?? '',
  };
}

function toInstitutionalInfo(values: InstitutionalFormValues, base: InstitutionalInfo): InstitutionalInfo {
  const existingPillars = base.pillars;
  return {
    heroEyebrow: values.heroEyebrow,
    heroDescription: values.heroDescription,
    quoteText: values.quoteText.trim() ? values.quoteText.trim() : null,
    quoteAuthor: values.quoteAuthor.trim() ? values.quoteAuthor.trim() : null,
    aboutSummary: values.aboutSummary,
    partner: {
      name: values.partnerName,
      description: values.partnerDescription,
      url: values.partnerUrl,
    },
    pillars: [
      {
        index: existingPillars[0]?.index ?? '01',
        title: existingPillars[0]?.title ?? 'Ensino',
        description: values.teachingDescription,
      },
      {
        index: existingPillars[1]?.index ?? '02',
        title: existingPillars[1]?.title ?? 'Pesquisa',
        description: values.researchDescription,
      },
      {
        index: existingPillars[2]?.index ?? '03',
        title: existingPillars[2]?.title ?? 'Extensão',
        description: values.extensionDescription,
      },
    ],
    mission: values.mission,
    vision: values.vision,
    values: values.values,
    objectives: values.objectives,
    footerSummary: values.footerSummary,
    contact: {
      email: values.contactEmail,
      instagramHandle: values.instagramHandle,
      instagramUrl: values.instagramUrl,
    },
    updatedAt: base.updatedAt,
  };
}

function areValuesEqual(a: InstitutionalFormValues, b: InstitutionalFormValues): boolean {
  return (Object.keys(a) as Array<keyof InstitutionalFormValues>).every((key) => a[key] === b[key]);
}

function isValidHttpUrl(value: string): boolean {
  try {
    const parsed = new URL(value);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

function validateFormValues(values: InstitutionalFormValues): FieldErrors {
  const errors: FieldErrors = {};

  if (!values.heroEyebrow.trim()) {
    errors.heroEyebrow = 'Sobretítulo de abertura é obrigatório.';
  } else if (values.heroEyebrow.trim().length > 120) {
    errors.heroEyebrow = 'Sobretítulo de abertura deve ter no máximo 120 caracteres.';
  }

  if (!values.heroDescription.trim()) {
    errors.heroDescription = 'Descrição principal é obrigatória.';
  }

  if (values.quoteAuthor.trim().length > 160) {
    errors.quoteAuthor = 'Autor da citação deve ter no máximo 160 caracteres.';
  }

  if (!values.aboutSummary.trim()) {
    errors.aboutSummary = 'Resumo sobre o NUPEE é obrigatório.';
  }

  if (!values.partnerName.trim()) {
    errors['partner.name'] = 'Nome da instituição parceira é obrigatório.';
  } else if (values.partnerName.trim().length > 200) {
    errors['partner.name'] = 'Nome da instituição parceira deve ter no máximo 200 caracteres.';
  }

  if (!values.partnerDescription.trim()) {
    errors['partner.description'] = 'Descrição da parceria é obrigatória.';
  }

  if (!values.partnerUrl.trim()) {
    errors['partner.url'] = 'URL da instituição parceira é obrigatória.';
  } else if (values.partnerUrl.trim().length > 500) {
    errors['partner.url'] = 'URL da instituição parceira deve ter no máximo 500 caracteres.';
  } else if (!isValidHttpUrl(values.partnerUrl.trim())) {
    errors['partner.url'] = 'Informe uma URL válida iniciando com http:// ou https://.';
  }

  if (!values.teachingDescription.trim()) {
    errors.teachingDescription = 'Descrição do eixo Ensino é obrigatória.';
  }
  if (!values.researchDescription.trim()) {
    errors.researchDescription = 'Descrição do eixo Pesquisa é obrigatória.';
  }
  if (!values.extensionDescription.trim()) {
    errors.extensionDescription = 'Descrição do eixo Extensão é obrigatória.';
  }

  if (!values.mission.trim()) {
    errors.mission = 'Missão institucional é obrigatória.';
  }
  if (!values.vision.trim()) {
    errors.vision = 'Visão institucional é obrigatória.';
  }
  if (!values.values.trim()) {
    errors.values = 'Valores institucionais são obrigatórios.';
  }
  if (!values.objectives.trim()) {
    errors.objectives = 'Objetivos institucionais são obrigatórios.';
  }
  if (!values.footerSummary.trim()) {
    errors.footerSummary = 'Resumo do rodapé é obrigatório.';
  }

  if (!values.contactEmail.trim()) {
    errors['contact.email'] = 'E-mail institucional é obrigatório.';
  } else if (values.contactEmail.trim().length > 255) {
    errors['contact.email'] = 'E-mail institucional deve ter no máximo 255 caracteres.';
  } else if (!EMAIL_PATTERN.test(values.contactEmail.trim())) {
    errors['contact.email'] = 'E-mail institucional inválido.';
  }

  if (!values.instagramHandle.trim()) {
    errors['contact.instagramHandle'] = 'Usuário do Instagram é obrigatório.';
  } else if (values.instagramHandle.trim().length > 100) {
    errors['contact.instagramHandle'] = 'Usuário do Instagram deve ter no máximo 100 caracteres.';
  }

  if (!values.instagramUrl.trim()) {
    errors['contact.instagramUrl'] = 'URL do Instagram é obrigatória.';
  } else if (values.instagramUrl.trim().length > 500) {
    errors['contact.instagramUrl'] = 'URL do Instagram deve ter no máximo 500 caracteres.';
  } else if (!isValidHttpUrl(values.instagramUrl.trim())) {
    errors['contact.instagramUrl'] = 'Informe uma URL válida iniciando com http:// ou https://.';
  }

  return errors;
}

function InternalNavigationBlocker({ when }: { when: boolean }) {
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      when &&
      (currentLocation.pathname !== nextLocation.pathname ||
        currentLocation.search !== nextLocation.search ||
        currentLocation.hash !== nextLocation.hash),
  );

  useEffect(() => {
    if (!when && blocker.state === 'blocked') {
      blocker.reset();
    }
  }, [when, blocker]);

  useEffect(() => {
    if (blocker.state !== 'blocked') {
      return;
    }
    const resetBlocker = blocker.reset;
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        resetBlocker();
      }
    }
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [blocker]);

  if (blocker.state !== 'blocked') {
    return null;
  }

  return (
    <div className="nupee-confirm-backdrop" role="presentation">
      <div
        className="nupee-confirm-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="unsaved-nav-title"
        aria-describedby="unsaved-nav-desc"
      >
        <h3 id="unsaved-nav-title" className="nupee-confirm-dialog__title">
          Descartar alterações não salvas?
        </h3>
        <p id="unsaved-nav-desc" className="nupee-confirm-dialog__text">
          Existem alterações pendentes neste formulário. Se você sair agora, as modificações não salvas serão perdidas.
        </p>
        <div className="nupee-confirm-dialog__actions">
          <Button type="button" variant="outline" size="sm" onClick={() => blocker.reset()}>
            Continuar editando
          </Button>
          <Button type="button" variant="primary" size="sm" onClick={() => blocker.proceed()}>
            Sair sem salvar
          </Button>
        </div>
      </div>
    </div>
  );
}

export function InstitutionalForm({ initialData, onSave }: InstitutionalFormProps) {
  const hasDataRouter = Boolean(useContext(UNSAFE_DataRouterContext));
  const [baselineData, setBaselineData] = useState<InstitutionalInfo>(initialData);
  const [baselineValues, setBaselineValues] = useState<InstitutionalFormValues>(() =>
    toFormValues(initialData),
  );
  const [values, setValues] = useState<InstitutionalFormValues>(() => toFormValues(initialData));
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [saveError, setSaveError] = useState<string | null>(null);
  const [saveSuccess, setSaveSuccess] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    const nextValues = toFormValues(initialData);
    setBaselineData(initialData);
    setBaselineValues(nextValues);
    setValues(nextValues);
    setFieldErrors({});
  }, [initialData]);

  const isDirty = !areValuesEqual(values, baselineValues);

  useEffect(() => {
    if (!isDirty) {
      return;
    }
    function handleBeforeUnload(event: BeforeUnloadEvent) {
      event.preventDefault();
      event.returnValue = '';
    }
    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => window.removeEventListener('beforeunload', handleBeforeUnload);
  }, [isDirty]);

  function updateField(
    fieldKey: keyof InstitutionalFormValues,
    errorKey: string,
    nextValue: string,
  ) {
    setValues((prev) => ({ ...prev, [fieldKey]: nextValue }));
    setSaveSuccess(null);
    if (fieldErrors[errorKey]) {
      setFieldErrors((prev) => {
        const copy = { ...prev };
        delete copy[errorKey];
        return copy;
      });
    }
  }

  function handleDiscard() {
    setValues(baselineValues);
    setFieldErrors({});
    setSaveError(null);
    setSaveSuccess(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving) {
      return;
    }

    setSaveError(null);
    setSaveSuccess(null);

    const validationErrors = validateFormValues(values);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setSaveError('Revise os campos obrigatórios destacados antes de salvar.');
      return;
    }

    setFieldErrors({});
    setSaving(true);
    try {
      const updated = await onSave(toInstitutionalInfo(values, baselineData));
      const syncedValues = toFormValues(updated);
      setBaselineData(updated);
      setBaselineValues(syncedValues);
      setValues(syncedValues);
      setSaveSuccess('Informações institucionais atualizadas com sucesso.');
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status === 401) {
          return;
        }
        if (error.fieldErrors.length > 0) {
          const mappedErrors: FieldErrors = {};
          for (const item of error.fieldErrors) {
            if (!mappedErrors[item.field]) {
              mappedErrors[item.field] = item.message;
            }
          }
          setFieldErrors(mappedErrors);
        }
        setSaveError(error.message);
      } else {
        setSaveError('Não foi possível salvar as alterações. Tente novamente.');
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="nupee-inst-form" onSubmit={(e) => void handleSubmit(e)} noValidate>
      {hasDataRouter ? <InternalNavigationBlocker when={isDirty} /> : null}
      {saveSuccess ? (
        <div className="nupee-alert nupee-alert--success" role="status" aria-live="polite">
          {saveSuccess}
        </div>
      ) : null}

      {saveError ? (
        <div className="nupee-alert nupee-alert--error" role="alert">
          {saveError}
        </div>
      ) : null}

      {isDirty ? (
        <div className="nupee-alert nupee-alert--warning" role="status">
          Existem alterações não salvas neste formulário.
        </div>
      ) : null}

      {/* Bloco 01 — Apresentação */}
      <section className="nupee-inst-block" aria-labelledby="block-apresentacao">
        <header className="nupee-inst-block__header">
          <span className="nupee-inst-block__index">Bloco 01</span>
          <h2 id="block-apresentacao" className="nupee-inst-block__title">
            Apresentação
          </h2>
          <p className="nupee-inst-block__description">
            Textos iniciais exibidos no topo da página institucional e citação de destaque opcional.
          </p>
        </header>

        <div className="nupee-field">
          <label htmlFor="inst-hero-eyebrow" className="nupee-field__label">
            Sobretítulo de abertura<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <input
            id="inst-hero-eyebrow"
            name="heroEyebrow"
            type="text"
            className="nupee-field__control"
            value={values.heroEyebrow}
            onChange={(e) => updateField('heroEyebrow', 'heroEyebrow', e.target.value)}
            aria-invalid={Boolean(fieldErrors.heroEyebrow)}
            aria-describedby={fieldErrors.heroEyebrow ? 'err-heroEyebrow' : undefined}
            disabled={saving}
          />
          {fieldErrors.heroEyebrow ? (
            <span id="err-heroEyebrow" className="nupee-field__error">
              {fieldErrors.heroEyebrow}
            </span>
          ) : null}
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-hero-description" className="nupee-field__label">
            Descrição principal<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-hero-description"
            name="heroDescription"
            className="nupee-field__control nupee-field__textarea"
            value={values.heroDescription}
            onChange={(e) => updateField('heroDescription', 'heroDescription', e.target.value)}
            aria-invalid={Boolean(fieldErrors.heroDescription)}
            aria-describedby={fieldErrors.heroDescription ? 'err-heroDescription' : undefined}
            disabled={saving}
          />
          {fieldErrors.heroDescription ? (
            <span id="err-heroDescription" className="nupee-field__error">
              {fieldErrors.heroDescription}
            </span>
          ) : null}
        </div>

        <div className="nupee-inst-row nupee-inst-row--two">
          <div className="nupee-field">
            <label htmlFor="inst-quote-text" className="nupee-field__label">
              Citação de destaque (opcional)
            </label>
            <input
              id="inst-quote-text"
              name="quoteText"
              type="text"
              className="nupee-field__control"
              value={values.quoteText}
              onChange={(e) => updateField('quoteText', 'quoteText', e.target.value)}
              aria-invalid={Boolean(fieldErrors.quoteText)}
              aria-describedby={fieldErrors.quoteText ? 'err-quoteText' : undefined}
              disabled={saving}
            />
            {fieldErrors.quoteText ? (
              <span id="err-quoteText" className="nupee-field__error">
                {fieldErrors.quoteText}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="inst-quote-author" className="nupee-field__label">
              Autor da citação (opcional)
            </label>
            <input
              id="inst-quote-author"
              name="quoteAuthor"
              type="text"
              className="nupee-field__control"
              value={values.quoteAuthor}
              onChange={(e) => updateField('quoteAuthor', 'quoteAuthor', e.target.value)}
              aria-invalid={Boolean(fieldErrors.quoteAuthor)}
              aria-describedby={fieldErrors.quoteAuthor ? 'err-quoteAuthor' : undefined}
              disabled={saving}
            />
            {fieldErrors.quoteAuthor ? (
              <span id="err-quoteAuthor" className="nupee-field__error">
                {fieldErrors.quoteAuthor}
              </span>
            ) : null}
          </div>
        </div>
      </section>

      {/* Bloco 02 — Sobre e Pilares */}
      <section className="nupee-inst-block" aria-labelledby="block-sobre-pilares">
        <header className="nupee-inst-block__header">
          <span className="nupee-inst-block__index">Bloco 02</span>
          <h2 id="block-sobre-pilares" className="nupee-inst-block__title">
            Sobre e Pilares
          </h2>
          <p className="nupee-inst-block__description">
            Apresentação do núcleo, dados da instituição parceira e os três eixos acadêmicos.
          </p>
        </header>

        <div className="nupee-field">
          <label htmlFor="inst-about-summary" className="nupee-field__label">
            Resumo sobre o NUPEE<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-about-summary"
            name="aboutSummary"
            className="nupee-field__control nupee-field__textarea"
            value={values.aboutSummary}
            onChange={(e) => updateField('aboutSummary', 'aboutSummary', e.target.value)}
            aria-invalid={Boolean(fieldErrors.aboutSummary)}
            aria-describedby={fieldErrors.aboutSummary ? 'err-aboutSummary' : undefined}
            disabled={saving}
          />
          {fieldErrors.aboutSummary ? (
            <span id="err-aboutSummary" className="nupee-field__error">
              {fieldErrors.aboutSummary}
            </span>
          ) : null}
        </div>

        <div className="nupee-inst-row nupee-inst-row--two">
          <div className="nupee-field">
            <label htmlFor="inst-partner-name" className="nupee-field__label">
              Instituição parceira<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              id="inst-partner-name"
              name="partner.name"
              type="text"
              className="nupee-field__control"
              value={values.partnerName}
              onChange={(e) => updateField('partnerName', 'partner.name', e.target.value)}
              aria-invalid={Boolean(fieldErrors['partner.name'])}
              aria-describedby={fieldErrors['partner.name'] ? 'err-partner-name' : undefined}
              disabled={saving}
            />
            {fieldErrors['partner.name'] ? (
              <span id="err-partner-name" className="nupee-field__error">
                {fieldErrors['partner.name']}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="inst-partner-url" className="nupee-field__label">
              Site da instituição parceira<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              id="inst-partner-url"
              name="partner.url"
              type="url"
              className="nupee-field__control"
              value={values.partnerUrl}
              onChange={(e) => updateField('partnerUrl', 'partner.url', e.target.value)}
              aria-invalid={Boolean(fieldErrors['partner.url'])}
              aria-describedby={fieldErrors['partner.url'] ? 'err-partner-url' : undefined}
              disabled={saving}
            />
            {fieldErrors['partner.url'] ? (
              <span id="err-partner-url" className="nupee-field__error">
                {fieldErrors['partner.url']}
              </span>
            ) : null}
          </div>
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-partner-description" className="nupee-field__label">
            Descrição da parceria<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-partner-description"
            name="partner.description"
            className="nupee-field__control nupee-field__textarea"
            value={values.partnerDescription}
            onChange={(e) => updateField('partnerDescription', 'partner.description', e.target.value)}
            aria-invalid={Boolean(fieldErrors['partner.description'])}
            aria-describedby={fieldErrors['partner.description'] ? 'err-partner-description' : undefined}
            disabled={saving}
          />
          {fieldErrors['partner.description'] ? (
            <span id="err-partner-description" className="nupee-field__error">
              {fieldErrors['partner.description']}
            </span>
          ) : null}
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-teaching" className="nupee-field__label">
            Eixo Ensino<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-teaching"
            name="teachingDescription"
            className="nupee-field__control nupee-field__textarea"
            value={values.teachingDescription}
            onChange={(e) => updateField('teachingDescription', 'teachingDescription', e.target.value)}
            aria-invalid={Boolean(fieldErrors.teachingDescription)}
            aria-describedby={fieldErrors.teachingDescription ? 'err-teachingDescription' : undefined}
            disabled={saving}
          />
          {fieldErrors.teachingDescription ? (
            <span id="err-teachingDescription" className="nupee-field__error">
              {fieldErrors.teachingDescription}
            </span>
          ) : null}
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-research" className="nupee-field__label">
            Eixo Pesquisa<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-research"
            name="researchDescription"
            className="nupee-field__control nupee-field__textarea"
            value={values.researchDescription}
            onChange={(e) => updateField('researchDescription', 'researchDescription', e.target.value)}
            aria-invalid={Boolean(fieldErrors.researchDescription)}
            aria-describedby={fieldErrors.researchDescription ? 'err-researchDescription' : undefined}
            disabled={saving}
          />
          {fieldErrors.researchDescription ? (
            <span id="err-researchDescription" className="nupee-field__error">
              {fieldErrors.researchDescription}
            </span>
          ) : null}
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-extension" className="nupee-field__label">
            Eixo Extensão<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-extension"
            name="extensionDescription"
            className="nupee-field__control nupee-field__textarea"
            value={values.extensionDescription}
            onChange={(e) => updateField('extensionDescription', 'extensionDescription', e.target.value)}
            aria-invalid={Boolean(fieldErrors.extensionDescription)}
            aria-describedby={fieldErrors.extensionDescription ? 'err-extensionDescription' : undefined}
            disabled={saving}
          />
          {fieldErrors.extensionDescription ? (
            <span id="err-extensionDescription" className="nupee-field__error">
              {fieldErrors.extensionDescription}
            </span>
          ) : null}
        </div>
      </section>

      {/* Bloco 03 — Missão, Visão, Valores e Objetivos */}
      <section className="nupee-inst-block" aria-labelledby="block-diretrizes">
        <header className="nupee-inst-block__header">
          <span className="nupee-inst-block__index">Bloco 03</span>
          <h2 id="block-diretrizes" className="nupee-inst-block__title">
            Missão, Visão, Valores e Objetivos
          </h2>
          <p className="nupee-inst-block__description">
            Diretrizes estratégicas apresentadas na seção institucional do site.
          </p>
        </header>

        <div className="nupee-inst-row nupee-inst-row--two">
          <div className="nupee-field">
            <label htmlFor="inst-mission" className="nupee-field__label">
              Missão<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <textarea
              id="inst-mission"
              name="mission"
              className="nupee-field__control nupee-field__textarea"
              value={values.mission}
              onChange={(e) => updateField('mission', 'mission', e.target.value)}
              aria-invalid={Boolean(fieldErrors.mission)}
              aria-describedby={fieldErrors.mission ? 'err-mission' : undefined}
              disabled={saving}
            />
            {fieldErrors.mission ? (
              <span id="err-mission" className="nupee-field__error">
                {fieldErrors.mission}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="inst-vision" className="nupee-field__label">
              Visão<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <textarea
              id="inst-vision"
              name="vision"
              className="nupee-field__control nupee-field__textarea"
              value={values.vision}
              onChange={(e) => updateField('vision', 'vision', e.target.value)}
              aria-invalid={Boolean(fieldErrors.vision)}
              aria-describedby={fieldErrors.vision ? 'err-vision' : undefined}
              disabled={saving}
            />
            {fieldErrors.vision ? (
              <span id="err-vision" className="nupee-field__error">
                {fieldErrors.vision}
              </span>
            ) : null}
          </div>
        </div>

        <div className="nupee-inst-row nupee-inst-row--two">
          <div className="nupee-field">
            <label htmlFor="inst-values" className="nupee-field__label">
              Valores<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <textarea
              id="inst-values"
              name="values"
              className="nupee-field__control nupee-field__textarea"
              value={values.values}
              onChange={(e) => updateField('values', 'values', e.target.value)}
              aria-invalid={Boolean(fieldErrors.values)}
              aria-describedby={fieldErrors.values ? 'err-values' : undefined}
              disabled={saving}
            />
            {fieldErrors.values ? (
              <span id="err-values" className="nupee-field__error">
                {fieldErrors.values}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="inst-objectives" className="nupee-field__label">
              Objetivos<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <textarea
              id="inst-objectives"
              name="objectives"
              className="nupee-field__control nupee-field__textarea"
              value={values.objectives}
              onChange={(e) => updateField('objectives', 'objectives', e.target.value)}
              aria-invalid={Boolean(fieldErrors.objectives)}
              aria-describedby={fieldErrors.objectives ? 'err-objectives' : undefined}
              disabled={saving}
            />
            {fieldErrors.objectives ? (
              <span id="err-objectives" className="nupee-field__error">
                {fieldErrors.objectives}
              </span>
            ) : null}
          </div>
        </div>
      </section>

      {/* Bloco 04 — Contatos */}
      <section className="nupee-inst-block" aria-labelledby="block-contatos">
        <header className="nupee-inst-block__header">
          <span className="nupee-inst-block__index">Bloco 04</span>
          <h2 id="block-contatos" className="nupee-inst-block__title">
            Contatos
          </h2>
          <p className="nupee-inst-block__description">
            Canais oficiais e texto resumo exibidos no rodapé institucional.
          </p>
        </header>

        <div className="nupee-inst-row nupee-inst-row--two">
          <div className="nupee-field">
            <label htmlFor="inst-contact-email" className="nupee-field__label">
              E-mail institucional<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              id="inst-contact-email"
              name="contact.email"
              type="email"
              className="nupee-field__control"
              value={values.contactEmail}
              onChange={(e) => updateField('contactEmail', 'contact.email', e.target.value)}
              aria-invalid={Boolean(fieldErrors['contact.email'])}
              aria-describedby={fieldErrors['contact.email'] ? 'err-contact-email' : undefined}
              disabled={saving}
            />
            {fieldErrors['contact.email'] ? (
              <span id="err-contact-email" className="nupee-field__error">
                {fieldErrors['contact.email']}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="inst-instagram-handle" className="nupee-field__label">
              Usuário do Instagram<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              id="inst-instagram-handle"
              name="contact.instagramHandle"
              type="text"
              className="nupee-field__control"
              value={values.instagramHandle}
              onChange={(e) => updateField('instagramHandle', 'contact.instagramHandle', e.target.value)}
              aria-invalid={Boolean(fieldErrors['contact.instagramHandle'])}
              aria-describedby={
                fieldErrors['contact.instagramHandle'] ? 'err-instagramHandle' : undefined
              }
              disabled={saving}
            />
            {fieldErrors['contact.instagramHandle'] ? (
              <span id="err-instagramHandle" className="nupee-field__error">
                {fieldErrors['contact.instagramHandle']}
              </span>
            ) : null}
          </div>
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-instagram-url" className="nupee-field__label">
            URL do Instagram<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <input
            id="inst-instagram-url"
            name="contact.instagramUrl"
            type="url"
            className="nupee-field__control"
            value={values.instagramUrl}
            onChange={(e) => updateField('instagramUrl', 'contact.instagramUrl', e.target.value)}
            aria-invalid={Boolean(fieldErrors['contact.instagramUrl'])}
            aria-describedby={fieldErrors['contact.instagramUrl'] ? 'err-instagramUrl' : undefined}
            disabled={saving}
          />
          {fieldErrors['contact.instagramUrl'] ? (
            <span id="err-instagramUrl" className="nupee-field__error">
              {fieldErrors['contact.instagramUrl']}
            </span>
          ) : null}
        </div>

        <div className="nupee-field">
          <label htmlFor="inst-footer-summary" className="nupee-field__label">
            Resumo do rodapé<span className="nupee-field__required" aria-hidden="true">*</span>
          </label>
          <textarea
            id="inst-footer-summary"
            name="footerSummary"
            className="nupee-field__control nupee-field__textarea"
            value={values.footerSummary}
            onChange={(e) => updateField('footerSummary', 'footerSummary', e.target.value)}
            aria-invalid={Boolean(fieldErrors.footerSummary)}
            aria-describedby={fieldErrors.footerSummary ? 'err-footerSummary' : undefined}
            disabled={saving}
          />
          {fieldErrors.footerSummary ? (
            <span id="err-footerSummary" className="nupee-field__error">
              {fieldErrors.footerSummary}
            </span>
          ) : null}
        </div>
      </section>

      <div className="nupee-inst-actions">
        <span className="nupee-inst-actions__status">
          {isDirty ? 'Alterações pendentes de salvamento.' : 'Nenhuma alteração pendente.'}
        </span>
        <div className="nupee-inst-actions__buttons">
          <Button
            type="button"
            variant="outline"
            size="md"
            onClick={handleDiscard}
            disabled={!isDirty || saving}
          >
            Descartar alterações
          </Button>
          <Button type="submit" variant="primary" size="md" disabled={saving || !isDirty}>
            {saving ? 'Salvando...' : 'Salvar alterações'}
          </Button>
        </div>
      </div>
    </form>
  );
}
