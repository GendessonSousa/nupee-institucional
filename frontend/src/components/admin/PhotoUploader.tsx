import { useEffect, useId, useRef, useState, type ChangeEvent } from 'react';
import { ApiError } from '../../types/api';
import { Button } from '../ui/Button';

export const MAX_TEAM_PHOTO_BYTES = 5 * 1024 * 1024;
const ALLOWED_IMAGE_MIME_TYPES = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp']);
const ALLOWED_IMAGE_EXTENSION_PATTERN = /\.(jpe?g|png|webp)$/i;

interface PhotoUploaderProps {
  memberId: string | null;
  memberName: string;
  currentPhotoUrl: string | null;
  pendingFile: File | null;
  disabled?: boolean;
  externalError?: string | null;
  onPendingFileChange: (file: File | null) => void;
  onUploadExisting: (file: File) => Promise<void>;
  onDeleteExisting: () => Promise<void>;
  onBusyChange?: (busy: boolean) => void;
}

export function validateTeamPhotoFile(file: File): string | null {
  if (file.size <= 0) {
    return 'O arquivo selecionado está vazio.';
  }
  const hasValidMime = file.type ? ALLOWED_IMAGE_MIME_TYPES.has(file.type.toLowerCase()) : false;
  const hasValidExtension = ALLOWED_IMAGE_EXTENSION_PATTERN.test(file.name);
  if (file.type ? !hasValidMime : !hasValidExtension) {
    return 'Formato não suportado. Selecione uma imagem JPEG, PNG ou WEBP.';
  }
  if (file.size > MAX_TEAM_PHOTO_BYTES) {
    return 'A imagem excede o limite máximo de 5 MB.';
  }
  return null;
}

export function formatPhotoErrorMessage(error: unknown, action: 'upload' | 'delete'): string {
  if (error instanceof ApiError) {
    if (error.status === 413) {
      return 'A imagem excede o limite máximo de 5 MB permitido pelo servidor.';
    }
    return error.message;
  }
  return action === 'upload'
    ? 'Não foi possível enviar a foto. Verifique sua conexão e tente novamente.'
    : 'Não foi possível remover a foto. Verifique sua conexão e tente novamente.';
}

export function PhotoUploader({
  memberId,
  memberName,
  currentPhotoUrl,
  pendingFile,
  disabled = false,
  externalError = null,
  onPendingFileChange,
  onUploadExisting,
  onDeleteExisting,
  onBusyChange,
}: PhotoUploaderProps) {
  const inputId = useId();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const onBusyChangeRef = useRef(onBusyChange);
  onBusyChangeRef.current = onBusyChange;
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [localError, setLocalError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);

  useEffect(() => {
    return () => {
      onBusyChangeRef.current?.(false);
    };
  }, []);

  useEffect(() => {
    if (!pendingFile || typeof URL.createObjectURL !== 'function') {
      setPreviewUrl(null);
      return;
    }
    const objectUrl = URL.createObjectURL(pendingFile);
    setPreviewUrl(objectUrl);
    return () => {
      URL.revokeObjectURL(objectUrl);
    };
  }, [pendingFile]);

  const activeError = localError ?? externalError;
  const displayedPhotoUrl = previewUrl ?? currentPhotoUrl;
  const busy = disabled || uploading || deleting;

  function clearFileInput() {
    if (inputRef.current) {
      inputRef.current.value = '';
    }
  }

  async function executeUpload(file: File) {
    setLocalError(null);
    setStatusMessage(null);
    setConfirmingDelete(false);
    setUploading(true);
    onBusyChangeRef.current?.(true);
    try {
      await onUploadExisting(file);
      onPendingFileChange(null);
      clearFileInput();
      setStatusMessage('Foto atualizada com sucesso.');
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      setLocalError(formatPhotoErrorMessage(error, 'upload'));
    } finally {
      setUploading(false);
      onBusyChangeRef.current?.(false);
    }
  }

  async function handleFileChange(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0] ?? null;
    if (!file) {
      return;
    }

    setLocalError(null);
    setStatusMessage(null);
    setConfirmingDelete(false);

    const validationError = validateTeamPhotoFile(file);
    if (validationError) {
      setLocalError(validationError);
      onPendingFileChange(null);
      clearFileInput();
      return;
    }

    onPendingFileChange(file);
    if (memberId) {
      await executeUpload(file);
    }
  }

  async function handleConfirmDelete() {
    setLocalError(null);
    setStatusMessage(null);
    setDeleting(true);
    onBusyChangeRef.current?.(true);
    try {
      await onDeleteExisting();
      onPendingFileChange(null);
      clearFileInput();
      setConfirmingDelete(false);
      setStatusMessage('Foto removida com sucesso.');
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        return;
      }
      setLocalError(formatPhotoErrorMessage(error, 'delete'));
    } finally {
      setDeleting(false);
      onBusyChangeRef.current?.(false);
    }
  }

  return (
    <div className="nupee-photo-uploader">
      <div className="nupee-photo-uploader__row">
        <div className="nupee-photo-uploader__preview">
          {displayedPhotoUrl ? (
            <img
              className="nupee-photo-uploader__img"
              src={displayedPhotoUrl}
              alt={memberName.trim() ? `Pré-visualização da foto de ${memberName.trim()}` : 'Pré-visualização da foto'}
            />
          ) : (
            <span className="nupee-photo-uploader__placeholder" aria-hidden="true">
              Sem foto
            </span>
          )}
        </div>

        <div className="nupee-photo-uploader__controls">
          <label htmlFor={inputId} className="nupee-field__label">
            Fotografia individual (opcional)
          </label>
          <input
            ref={inputRef}
            id={inputId}
            type="file"
            accept="image/jpeg,image/png,image/webp"
            className="nupee-photo-uploader__input"
            onChange={(e) => void handleFileChange(e)}
            disabled={busy}
          />
          <p className="nupee-field__hint">
            Formatos aceitos: JPEG, PNG ou WEBP com até 5 MB.
            {!memberId ? ' A imagem selecionada será enviada automaticamente após criar o integrante.' : ''}
          </p>

          <div className="nupee-photo-uploader__buttons">
            {memberId && pendingFile ? (
              <Button
                type="button"
                variant="secondary"
                size="sm"
                onClick={() => void executeUpload(pendingFile)}
                disabled={busy}
              >
                {uploading ? 'Enviando foto...' : 'Tentar enviar foto novamente'}
              </Button>
            ) : null}

            {!memberId && pendingFile ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => {
                  onPendingFileChange(null);
                  setLocalError(null);
                  clearFileInput();
                }}
                disabled={busy}
              >
                Limpar foto selecionada
              </Button>
            ) : null}

            {memberId && currentPhotoUrl && !confirmingDelete ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => {
                  setLocalError(null);
                  setStatusMessage(null);
                  setConfirmingDelete(true);
                }}
                disabled={busy}
              >
                Remover foto
              </Button>
            ) : null}
          </div>
        </div>
      </div>

      {confirmingDelete ? (
        <div className="nupee-photo-uploader__confirm" role="region" aria-label="Confirmação para remover foto">
          <span>Remover a fotografia atual deste integrante?</span>
          <div className="nupee-photo-uploader__buttons">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => setConfirmingDelete(false)}
              disabled={busy}
            >
              Cancelar
            </Button>
            <Button
              type="button"
              variant="primary"
              size="sm"
              onClick={() => void handleConfirmDelete()}
              disabled={busy}
            >
              {deleting ? 'Removendo...' : 'Confirmar remoção'}
            </Button>
          </div>
        </div>
      ) : null}

      {uploading ? (
        <p className="nupee-alert nupee-alert--info" role="status" aria-live="polite">
          Enviando fotografia...
        </p>
      ) : null}

      {statusMessage ? (
        <p className="nupee-alert nupee-alert--success" role="status" aria-live="polite">
          {statusMessage}
        </p>
      ) : null}

      {activeError ? (
        <p className="nupee-alert nupee-alert--error" role="alert">
          {activeError}
        </p>
      ) : null}
    </div>
  );
}
