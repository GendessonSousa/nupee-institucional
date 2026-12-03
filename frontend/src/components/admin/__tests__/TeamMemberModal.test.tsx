import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../../types/api';
import type { TeamMember } from '../../../types/team';
import { TeamMemberModal } from '../TeamMemberModal';

describe('TeamMemberModal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:member-photo');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('validates fields client-side and prevents coordinator highlight for STUDENT category', async () => {
    const onCreateMember = vi.fn();
    const user = userEvent.setup();

    render(
      <TeamMemberModal
        member={null}
        defaultDisplayOrder={2}
        onClose={vi.fn()}
        onCreateMember={onCreateMember}
        onUpdateMember={vi.fn()}
        onUploadPhoto={vi.fn()}
        onDeletePhoto={vi.fn()}
      />,
    );

    const categorySelect = screen.getByLabelText(/Categoria/i);
    const coordinatorCheckbox = screen.getByLabelText(/Destacar na coordenação do núcleo/i);
    expect(categorySelect).toHaveValue('STUDENT');
    expect(coordinatorCheckbox).toBeDisabled();

    await user.selectOptions(categorySelect, 'FACULTY');
    expect(coordinatorCheckbox).toBeEnabled();
    await user.click(coordinatorCheckbox);
    expect(coordinatorCheckbox).toBeChecked();

    await user.selectOptions(categorySelect, 'STUDENT');
    expect(coordinatorCheckbox).not.toBeChecked();
    expect(coordinatorCheckbox).toBeDisabled();

    await user.type(screen.getByLabelText(/Link do Currículo Lattes/i), 'lattes-invalido');
    await user.click(screen.getByRole('button', { name: 'Cadastrar integrante' }));

    expect(onCreateMember).not.toHaveBeenCalled();
    expect(screen.getByText('Nome do integrante é obrigatório.')).toBeInTheDocument();
    expect(
      screen.getByText('Informe uma URL válida iniciando com http:// ou https://.'),
    ).toBeInTheDocument();
  });

  it('creates member before uploading selected photo and prevents duplicate creation if photo upload fails', async () => {
    const createdMember: TeamMember = {
      id: '42',
      name: 'Prof. Dr. Marcos Silva',
      category: 'FACULTY',
      isCoordinator: true,
      role: 'Coordenador',
      bio: null,
      photoUrl: null,
      links: null,
      active: true,
      displayOrder: 1,
    };

    const callSequence: string[] = [];
    const onCreateMember = vi.fn().mockImplementation(async () => {
      callSequence.push('create');
      return createdMember;
    });
    const onUploadPhoto = vi
      .fn()
      .mockImplementationOnce(async () => {
        callSequence.push('upload-fail');
        throw new ApiError(500, 'Erro interno ao gravar foto.');
      })
      .mockImplementationOnce(async () => {
        callSequence.push('upload-ok');
        return { ...createdMember, photoUrl: '/api/public/media/team/marcos.jpg' };
      });
    const onClose = vi.fn();
    const user = userEvent.setup();

    render(
      <TeamMemberModal
        member={null}
        defaultDisplayOrder={1}
        onClose={onClose}
        onCreateMember={onCreateMember}
        onUpdateMember={vi.fn()}
        onUploadPhoto={onUploadPhoto}
        onDeletePhoto={vi.fn()}
      />,
    );

    await user.type(screen.getByLabelText(/Nome completo/i), 'Prof. Dr. Marcos Silva');
    await user.selectOptions(screen.getByLabelText(/Categoria/i), 'FACULTY');
    await user.click(screen.getByLabelText(/Destacar na coordenação do núcleo/i));
    await user.type(screen.getByLabelText(/Cargo ou atuação/i), 'Coordenador');

    const file = new File(['imgbytes'], 'marcos.jpg', { type: 'image/jpeg' });
    await user.upload(screen.getByLabelText(/Fotografia individual/i), file);
    expect(onUploadPhoto).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Cadastrar integrante' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Editar integrante' })).toBeInTheDocument();
    });
    expect(callSequence).toEqual(['create', 'upload-fail']);
    expect(onCreateMember).toHaveBeenCalledTimes(1);
    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Tentar enviar foto novamente' }));

    await waitFor(() => {
      expect(screen.getByText('Foto atualizada com sucesso.')).toBeInTheDocument();
    });
    expect(callSequence).toEqual(['create', 'upload-fail', 'upload-ok']);
    expect(onCreateMember).toHaveBeenCalledTimes(1);
  });

  it('blocks closing and saving while photo upload or deletion is in progress and unlocks on failure', async () => {
    const existingMember: TeamMember = {
      id: '15',
      name: 'Profa. Clara',
      category: 'FACULTY',
      isCoordinator: false,
      role: 'Docente',
      bio: 'Endodontia.',
      photoUrl: '/api/public/media/team/clara.jpg',
      links: null,
      active: true,
      displayOrder: 1,
    };

    let rejectUpload!: (error: unknown) => void;
    let rejectDelete!: (error: unknown) => void;
    const onUploadPhoto = vi.fn().mockImplementation(
      () =>
        new Promise<TeamMember>((_resolve, reject) => {
          rejectUpload = reject;
        }),
    );
    const onDeletePhoto = vi.fn().mockImplementation(
      () =>
        new Promise<TeamMember>((_resolve, reject) => {
          rejectDelete = reject;
        }),
    );
    const onUpdateMember = vi.fn();
    const onClose = vi.fn();
    const user = userEvent.setup();

    render(
      <TeamMemberModal
        member={existingMember}
        defaultDisplayOrder={2}
        onClose={onClose}
        onCreateMember={vi.fn()}
        onUpdateMember={onUpdateMember}
        onUploadPhoto={onUploadPhoto}
        onDeletePhoto={onDeletePhoto}
      />,
    );

    const file = new File(['pngbytes'], 'clara-nova.png', { type: 'image/png' });
    await user.upload(screen.getByLabelText(/Fotografia individual/i), file);

    expect(screen.getByRole('button', { name: 'Fechar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeDisabled();

    await user.keyboard('{Escape}');
    expect(onClose).not.toHaveBeenCalled();

    rejectUpload(new TypeError('Network failure'));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(
        'Não foi possível enviar a foto. Verifique sua conexão e tente novamente.',
      );
    });

    expect(screen.getByRole('button', { name: 'Fechar' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeEnabled();

    await user.click(screen.getByRole('button', { name: 'Remover foto' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar remoção' }));

    expect(screen.getByRole('button', { name: 'Fechar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeDisabled();

    rejectDelete(new ApiError(500, 'Erro ao excluir fotografia.'));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Erro ao excluir fotografia.');
    });

    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(onUpdateMember).not.toHaveBeenCalled();
  });

  it('associates backend 400 fieldErrors for category and bio via aria-invalid and aria-describedby', async () => {
    const onCreateMember = vi.fn().mockRejectedValue(
      new ApiError(400, 'Erro de validação nos dados enviados.', [
        { field: 'category', message: 'Categoria inválida no servidor.' },
        { field: 'bio', message: 'Biografia excedeu o limite permitido.' },
      ]),
    );
    const user = userEvent.setup();

    render(
      <TeamMemberModal
        member={null}
        defaultDisplayOrder={0}
        onClose={vi.fn()}
        onCreateMember={onCreateMember}
        onUpdateMember={vi.fn()}
        onUploadPhoto={vi.fn()}
        onDeletePhoto={vi.fn()}
      />,
    );

    await user.type(screen.getByLabelText(/Nome completo/i), 'Integrante Teste');
    await user.click(screen.getByRole('button', { name: 'Cadastrar integrante' }));

    const categorySelect = screen.getByLabelText(/Categoria/i);
    const bioTextarea = screen.getByLabelText(/Biografia ou resumo acadêmico/i);

    await waitFor(() => {
      expect(screen.getByText('Categoria inválida no servidor.')).toBeInTheDocument();
    });
    expect(screen.getByText('Biografia excedeu o limite permitido.')).toBeInTheDocument();
    expect(categorySelect).toHaveAttribute('aria-invalid', 'true');
    expect(categorySelect).toHaveAttribute('aria-describedby', 'err-member-category');
    expect(bioTextarea).toHaveAttribute('aria-invalid', 'true');
    expect(bioTextarea).toHaveAttribute('aria-describedby', 'err-member-bio');
  });
});
