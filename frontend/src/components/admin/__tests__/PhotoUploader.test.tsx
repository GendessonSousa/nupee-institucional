import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../../types/api';
import { MAX_TEAM_PHOTO_BYTES, PhotoUploader } from '../PhotoUploader';

describe('PhotoUploader', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:preview-url');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('rejects unsupported file formats and files larger than 5 MB client-side', async () => {
    const onPendingFileChange = vi.fn();
    const onUploadExisting = vi.fn().mockResolvedValue(undefined);
    const user = userEvent.setup({ applyAccept: false });

    render(
      <PhotoUploader
        memberId="1"
        memberName="Ana Clara"
        currentPhotoUrl={null}
        pendingFile={null}
        onPendingFileChange={onPendingFileChange}
        onUploadExisting={onUploadExisting}
        onDeleteExisting={vi.fn().mockResolvedValue(undefined)}
      />,
    );

    const fileInput = screen.getByLabelText(/Fotografia individual/i);

    await user.upload(fileInput, new File([], 'vazio.jpg', { type: 'image/jpeg' }));
    expect(screen.getByRole('alert')).toHaveTextContent('O arquivo selecionado está vazio.');
    expect(onUploadExisting).not.toHaveBeenCalled();

    await user.upload(fileInput, new File(['svg'], 'avatar.svg', { type: 'image/svg+xml' }));
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Formato não suportado. Selecione uma imagem JPEG, PNG ou WEBP.',
    );
    expect(onUploadExisting).not.toHaveBeenCalled();

    const oversized = new File([new Uint8Array(MAX_TEAM_PHOTO_BYTES + 1)], 'grande.jpg', {
      type: 'image/jpeg',
    });
    await user.upload(fileInput, oversized);
    expect(screen.getByRole('alert')).toHaveTextContent('A imagem excede o limite máximo de 5 MB.');
    expect(onUploadExisting).not.toHaveBeenCalled();
  });

  it('shows friendly upload error for existing member and supports photo removal confirmation', async () => {
    const onUploadExisting = vi
      .fn()
      .mockRejectedValueOnce(new ApiError(413, 'Payload too large'))
      .mockResolvedValueOnce(undefined);
    const onDeleteExisting = vi.fn().mockResolvedValue(undefined);
    const validFile = new File(['png'], 'retrato.png', { type: 'image/png' });
    const user = userEvent.setup();

    const { rerender } = render(
      <PhotoUploader
        memberId="5"
        memberName="Dra. Sofia"
        currentPhotoUrl="/api/public/media/team/atual.jpg"
        pendingFile={null}
        onPendingFileChange={vi.fn()}
        onUploadExisting={onUploadExisting}
        onDeleteExisting={onDeleteExisting}
      />,
    );

    const fileInput = screen.getByLabelText(/Fotografia individual/i);
    await user.upload(fileInput, validFile);

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(
        'A imagem excede o limite máximo de 5 MB permitido pelo servidor.',
      );
    });

    rerender(
      <PhotoUploader
        memberId="5"
        memberName="Dra. Sofia"
        currentPhotoUrl="/api/public/media/team/atual.jpg"
        pendingFile={validFile}
        onPendingFileChange={vi.fn()}
        onUploadExisting={onUploadExisting}
        onDeleteExisting={onDeleteExisting}
      />,
    );

    await user.click(screen.getByRole('button', { name: 'Tentar enviar foto novamente' }));
    await waitFor(() => {
      expect(screen.getByText('Foto atualizada com sucesso.')).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: 'Remover foto' }));
    expect(screen.getByText('Remover a fotografia atual deste integrante?')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Cancelar' }));
    expect(onDeleteExisting).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Remover foto' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar remoção' }));
    await waitFor(() => {
      expect(onDeleteExisting).toHaveBeenCalledTimes(1);
    });
  });

  it('surfaces friendly error and keeps controls enabled when deleting photo fails', async () => {
    const onDeleteExisting = vi
      .fn()
      .mockRejectedValueOnce(new ApiError(500, 'Falha interna ao excluir imagem.'));
    const user = userEvent.setup();

    render(
      <PhotoUploader
        memberId="8"
        memberName="Prof. Lucas"
        currentPhotoUrl="/api/public/media/team/lucas.jpg"
        pendingFile={null}
        onPendingFileChange={vi.fn()}
        onUploadExisting={vi.fn().mockResolvedValue(undefined)}
        onDeleteExisting={onDeleteExisting}
      />,
    );

    await user.click(screen.getByRole('button', { name: 'Remover foto' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar remoção' }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Falha interna ao excluir imagem.');
    });
    expect(screen.getByRole('button', { name: 'Confirmar remoção' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeEnabled();
  });
});
