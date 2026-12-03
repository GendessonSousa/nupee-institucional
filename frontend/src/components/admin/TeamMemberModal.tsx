import { useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiError } from '../../types/api';
import type {
  CreateTeamMemberPayload,
  TeamMember,
  TeamMemberCategory,
  UpdateTeamMemberPayload,
} from '../../types/team';
import { Button } from '../ui/Button';
import { formatPhotoErrorMessage, PhotoUploader } from './PhotoUploader';
import { useDialogAccessibility } from './useDialogAccessibility';

interface TeamMemberModalProps {
  member: TeamMember | null;
  defaultDisplayOrder: number;
  onClose: () => void;
  onCreateMember: (payload: CreateTeamMemberPayload) => Promise<TeamMember>;
  onUpdateMember: (id: string, payload: UpdateTeamMemberPayload) => Promise<TeamMember>;
  onUploadPhoto: (id: string, file: File) => Promise<TeamMember>;
  onDeletePhoto: (id: string) => Promise<TeamMember>;
}

interface MemberFormValues {
  name: string;
  category: TeamMemberCategory;
  isCoordinator: boolean;
  role: string;
  bio: string;
  lattesUrl: string;
  active: boolean;
  displayOrder: string;
}

type FieldErrors = Record<string, string>;

function isValidHttpUrl(value: string): boolean {
  try {
    const parsed = new URL(value);
    return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && Boolean(parsed.host);
  } catch {
    return false;
  }
}

function toInitialFormValues(member: TeamMember | null, defaultDisplayOrder: number): MemberFormValues {
  if (!member) {
    return {
      name: '',
      category: 'STUDENT',
      isCoordinator: false,
      role: '',
      bio: '',
      lattesUrl: '',
      active: true,
      displayOrder: String(Math.max(0, defaultDisplayOrder)),
    };
  }
  return {
    name: member.name ?? '',
    category: member.category,
    isCoordinator: Boolean(member.isCoordinator) && member.category === 'FACULTY',
    role: member.role ?? '',
    bio: member.bio ?? '',
    lattesUrl: member.links?.lattesUrl ?? '',
    active: member.active,
    displayOrder: String(member.displayOrder ?? 0),
  };
}

function normalizeOptional(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function validateMemberForm(values: MemberFormValues): FieldErrors {
  const errors: FieldErrors = {};
  const trimmedName = values.name.trim();
  const trimmedRole = values.role.trim();
  const trimmedLattes = values.lattesUrl.trim();
  const trimmedOrder = values.displayOrder.trim();

  if (!trimmedName) {
    errors.name = 'Nome do integrante é obrigatório.';
  } else if (trimmedName.length > 160) {
    errors.name = 'Nome do integrante deve ter no máximo 160 caracteres.';
  }

  if (values.isCoordinator && values.category !== 'FACULTY') {
    errors.isCoordinator = 'Apenas integrantes da categoria Docente podem atuar como coordenadores.';
  }

  if (trimmedRole.length > 160) {
    errors.role = 'Cargo ou função deve ter no máximo 160 caracteres.';
  }

  if (trimmedLattes.length > 500) {
    errors.lattesUrl = 'URL do Currículo Lattes deve ter no máximo 500 caracteres.';
  } else if (trimmedLattes && !isValidHttpUrl(trimmedLattes)) {
    errors.lattesUrl = 'Informe uma URL válida iniciando com http:// ou https://.';
  }

  if (!/^\d+$/.test(trimmedOrder)) {
    errors.displayOrder = 'Informe um número inteiro igual ou maior que zero para a ordem.';
  }

  return errors;
}

export function TeamMemberModal({
  member,
  defaultDisplayOrder,
  onClose,
  onCreateMember,
  onUpdateMember,
  onUploadPhoto,
  onDeletePhoto,
}: TeamMemberModalProps) {
  const [activeMember, setActiveMember] = useState<TeamMember | null>(member);
  const [values, setValues] = useState<MemberFormValues>(() =>
    toInitialFormValues(member, defaultDisplayOrder),
  );
  const [pendingPhotoFile, setPendingPhotoFile] = useState<File | null>(null);
  const [photoPostCreateError, setPhotoPostCreateError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [photoBusy, setPhotoBusy] = useState(false);

  const prevMemberIdRef = useRef<string | null>(member?.id ?? null);
  const dialogRef = useRef<HTMLDivElement | null>(null);
  const nameInputRef = useRef<HTMLInputElement | null>(null);
  const modalBusy = submitting || photoBusy;

  useEffect(() => {
    const nextMemberId = member?.id ?? null;
    if (prevMemberIdRef.current === nextMemberId) {
      return;
    }
    prevMemberIdRef.current = nextMemberId;
    setActiveMember(member);
    setValues(toInitialFormValues(member, defaultDisplayOrder));
    setPendingPhotoFile(null);
    setPhotoPostCreateError(null);
    setFieldErrors({});
    setSubmitError(null);
  }, [member, defaultDisplayOrder]);

  useDialogAccessibility({
    isOpen: true,
    dialogRef,
    initialFocusRef: nameInputRef,
    onEscape: () => {
      if (!modalBusy) {
        onClose();
      }
    },
  });

  const isEditing = Boolean(activeMember);

  function clearFieldError(key: string) {
    if (fieldErrors[key]) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next[key];
        return next;
      });
    }
  }

  function handleCategoryChange(nextCategory: TeamMemberCategory) {
    setValues((prev) => ({
      ...prev,
      category: nextCategory,
      isCoordinator: nextCategory === 'FACULTY' ? prev.isCoordinator : false,
    }));
    clearFieldError('category');
    clearFieldError('isCoordinator');
  }

  async function handleUploadForMember(memberId: string, file: File) {
    setPhotoPostCreateError(null);
    const updated = await onUploadPhoto(memberId, file);
    setActiveMember(updated);
    setSubmitError(null);
  }

  async function handleDeleteForMember(memberId: string) {
    setPhotoPostCreateError(null);
    const updated = await onDeletePhoto(memberId);
    setActiveMember(updated);
    setSubmitError(null);
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (modalBusy) {
      return;
    }

    setSubmitError(null);
    setPhotoPostCreateError(null);

    const validationErrors = validateMemberForm(values);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setSubmitError('Revise os campos destacados antes de salvar.');
      return;
    }

    const payload: UpdateTeamMemberPayload = {
      name: values.name.trim(),
      category: values.category,
      isCoordinator: values.category === 'FACULTY' ? values.isCoordinator : false,
      role: normalizeOptional(values.role),
      bio: normalizeOptional(values.bio),
      lattesUrl: normalizeOptional(values.lattesUrl),
      active: values.active,
      displayOrder: Number.parseInt(values.displayOrder.trim(), 10),
    };

    setFieldErrors({});
    setSubmitting(true);

    try {
      if (activeMember) {
        const updated = await onUpdateMember(activeMember.id, payload);
        setActiveMember(updated);
        onClose();
        return;
      }

      const created = await onCreateMember(payload);
      if (!pendingPhotoFile) {
        onClose();
        return;
      }

      // Após criação bem-sucedida, vincula a foto pelo ID gerado; falhas mantêm o cadastro em edição sem duplicar.
      setActiveMember(created);
      setValues(toInitialFormValues(created, defaultDisplayOrder));
      try {
        const withPhoto = await onUploadPhoto(created.id, pendingPhotoFile);
        setActiveMember(withPhoto);
        setPendingPhotoFile(null);
        onClose();
      } catch (photoError) {
        if (photoError instanceof ApiError && photoError.status === 401) {
          return;
        }
        setPhotoPostCreateError(formatPhotoErrorMessage(photoError, 'upload'));
        setSubmitError(
          'O integrante foi cadastrado, mas não foi possível concluir o envio da foto. Tente enviar novamente abaixo ou feche para continuar.',
        );
      }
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
        setSubmitError(error.message);
      } else {
        setSubmitError('Não foi possível salvar o integrante. Verifique a conexão e tente novamente.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="nupee-modal-backdrop" role="presentation">
      <div
        ref={dialogRef}
        tabIndex={-1}
        className="nupee-modal-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="team-modal-title"
        aria-describedby="team-modal-subtitle"
      >
        <header className="nupee-modal-dialog__header">
          <div>
            <h2 id="team-modal-title" className="nupee-modal-dialog__title">
              {isEditing ? 'Editar integrante' : 'Novo integrante'}
            </h2>
            <p id="team-modal-subtitle" className="nupee-modal-dialog__subtitle">
              Preencha os dados acadêmicos e configure exibição, coordenação e fotografia.
            </p>
          </div>
          <Button type="button" variant="ghost" size="sm" onClick={onClose} disabled={modalBusy}>
            Fechar
          </Button>
        </header>

        {submitError ? (
          <div className="nupee-alert nupee-alert--error" role="alert">
            {submitError}
          </div>
        ) : null}

        <form className="nupee-form-grid" onSubmit={(e) => void handleSubmit(e)} noValidate>
          <div className="nupee-field">
            <label htmlFor="member-name" className="nupee-field__label">
              Nome completo<span className="nupee-field__required" aria-hidden="true">*</span>
            </label>
            <input
              ref={nameInputRef}
              id="member-name"
              name="name"
              type="text"
              className="nupee-field__control"
              value={values.name}
              onChange={(e) => {
                setValues((prev) => ({ ...prev, name: e.target.value }));
                clearFieldError('name');
              }}
              aria-invalid={Boolean(fieldErrors.name)}
              aria-describedby={fieldErrors.name ? 'err-member-name' : undefined}
              disabled={modalBusy}
            />
            {fieldErrors.name ? (
              <span id="err-member-name" className="nupee-field__error">
                {fieldErrors.name}
              </span>
            ) : null}
          </div>

          <div className="nupee-inst-row nupee-inst-row--two">
            <div className="nupee-field">
              <label htmlFor="member-category" className="nupee-field__label">
                Categoria<span className="nupee-field__required" aria-hidden="true">*</span>
              </label>
              <select
                id="member-category"
                name="category"
                className="nupee-field__control"
                value={values.category}
                onChange={(e) => handleCategoryChange(e.target.value as TeamMemberCategory)}
                aria-invalid={Boolean(fieldErrors.category)}
                aria-describedby={fieldErrors.category ? 'err-member-category' : undefined}
                disabled={modalBusy}
              >
                <option value="FACULTY">Docente</option>
                <option value="STUDENT">Discente</option>
              </select>
              {fieldErrors.category ? (
                <span id="err-member-category" className="nupee-field__error">
                  {fieldErrors.category}
                </span>
              ) : null}
            </div>

            <div className="nupee-field">
              <label htmlFor="member-order" className="nupee-field__label">
                Ordem de exibição<span className="nupee-field__required" aria-hidden="true">*</span>
              </label>
              <input
                id="member-order"
                name="displayOrder"
                type="number"
                min={0}
                step={1}
                className="nupee-field__control"
                value={values.displayOrder}
                onChange={(e) => {
                  setValues((prev) => ({ ...prev, displayOrder: e.target.value }));
                  clearFieldError('displayOrder');
                }}
                aria-invalid={Boolean(fieldErrors.displayOrder)}
                aria-describedby={fieldErrors.displayOrder ? 'err-member-order' : undefined}
                disabled={modalBusy}
              />
              {fieldErrors.displayOrder ? (
                <span id="err-member-order" className="nupee-field__error">
                  {fieldErrors.displayOrder}
                </span>
              ) : null}
            </div>
          </div>

          <div className="nupee-field">
            <label htmlFor="member-role" className="nupee-field__label">
              Cargo ou atuação
            </label>
            <input
              id="member-role"
              name="role"
              type="text"
              className="nupee-field__control"
              placeholder="Ex.: Coordenador, Docente colaborador, Pesquisador discente"
              value={values.role}
              onChange={(e) => {
                setValues((prev) => ({ ...prev, role: e.target.value }));
                clearFieldError('role');
              }}
              aria-invalid={Boolean(fieldErrors.role)}
              aria-describedby={fieldErrors.role ? 'err-member-role' : undefined}
              disabled={modalBusy}
            />
            {fieldErrors.role ? (
              <span id="err-member-role" className="nupee-field__error">
                {fieldErrors.role}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="member-bio" className="nupee-field__label">
              Biografia ou resumo acadêmico
            </label>
            <textarea
              id="member-bio"
              name="bio"
              className="nupee-field__control nupee-field__textarea"
              value={values.bio}
              onChange={(e) => {
                setValues((prev) => ({ ...prev, bio: e.target.value }));
                clearFieldError('bio');
              }}
              aria-invalid={Boolean(fieldErrors.bio)}
              aria-describedby={fieldErrors.bio ? 'err-member-bio' : undefined}
              disabled={modalBusy}
            />
            {fieldErrors.bio ? (
              <span id="err-member-bio" className="nupee-field__error">
                {fieldErrors.bio}
              </span>
            ) : null}
          </div>

          <div className="nupee-field">
            <label htmlFor="member-lattes" className="nupee-field__label">
              Link do Currículo Lattes
            </label>
            <input
              id="member-lattes"
              name="lattesUrl"
              type="url"
              className="nupee-field__control"
              placeholder="http://lattes.cnpq.br/..."
              value={values.lattesUrl}
              onChange={(e) => {
                setValues((prev) => ({ ...prev, lattesUrl: e.target.value }));
                clearFieldError('lattesUrl');
              }}
              aria-invalid={Boolean(fieldErrors.lattesUrl)}
              aria-describedby={fieldErrors.lattesUrl ? 'err-member-lattes' : undefined}
              disabled={modalBusy}
            />
            {fieldErrors.lattesUrl ? (
              <span id="err-member-lattes" className="nupee-field__error">
                {fieldErrors.lattesUrl}
              </span>
            ) : null}
          </div>

          <div className="nupee-checkbox-group">
            <label className="nupee-checkbox">
              <input
                id="member-coordinator"
                type="checkbox"
                checked={values.isCoordinator}
                disabled={modalBusy || values.category !== 'FACULTY'}
                aria-invalid={Boolean(fieldErrors.isCoordinator)}
                aria-describedby={
                  fieldErrors.isCoordinator
                    ? 'err-member-coordinator member-coordinator-hint'
                    : 'member-coordinator-hint'
                }
                onChange={(e) => {
                  setValues((prev) => ({ ...prev, isCoordinator: e.target.checked }));
                  clearFieldError('isCoordinator');
                }}
              />
              <span>Destacar na coordenação do núcleo</span>
            </label>
            <span id="member-coordinator-hint" className="nupee-field__hint">
              Apenas integrantes da categoria Docente podem ser marcados como coordenadores.
            </span>
            {fieldErrors.isCoordinator ? (
              <span id="err-member-coordinator" className="nupee-field__error">
                {fieldErrors.isCoordinator}
              </span>
            ) : null}

            <label className="nupee-checkbox">
              <input
                type="checkbox"
                checked={values.active}
                disabled={modalBusy}
                onChange={(e) => setValues((prev) => ({ ...prev, active: e.target.checked }))}
              />
              <span>Integrante ativo (visível no site institucional)</span>
            </label>
          </div>

          <PhotoUploader
            memberId={activeMember?.id ?? null}
            memberName={values.name}
            currentPhotoUrl={activeMember?.photoUrl ?? null}
            pendingFile={pendingPhotoFile}
            disabled={submitting}
            externalError={photoPostCreateError}
            onBusyChange={setPhotoBusy}
            onPendingFileChange={(file) => {
              setPendingPhotoFile(file);
              setPhotoPostCreateError(null);
            }}
            onUploadExisting={async (file) => {
              if (!activeMember) {
                return;
              }
              await handleUploadForMember(activeMember.id, file);
            }}
            onDeleteExisting={async () => {
              if (!activeMember) {
                return;
              }
              await handleDeleteForMember(activeMember.id);
            }}
          />

          <div className="nupee-modal-dialog__footer">
            <Button type="button" variant="outline" size="md" onClick={onClose} disabled={modalBusy}>
              {activeMember && photoPostCreateError ? 'Concluir sem foto' : 'Cancelar'}
            </Button>
            <Button type="submit" variant="primary" size="md" disabled={modalBusy}>
              {submitting
                ? 'Salvando...'
                : isEditing
                  ? 'Salvar alterações'
                  : 'Cadastrar integrante'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}
