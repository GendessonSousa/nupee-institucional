import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { INSTITUTIONAL_PRELIMINARY_CONTENT } from '../../../data/institutionalContent';
import type { InstitutionalInfo } from '../../../types/institutional';
import { ApiError } from '../../../types/api';
import { InstitutionalForm } from '../InstitutionalForm';

function cloneInstitutional(): InstitutionalInfo {
  return structuredClone({
    ...INSTITUTIONAL_PRELIMINARY_CONTENT,
    updatedAt: '2026-12-02T12:00:00Z',
  });
}

describe('InstitutionalForm', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('organizes fields into four blocks, tracks isDirty, and restores original values on discard', async () => {
    const initial = cloneInstitutional();
    const onSave = vi.fn().mockResolvedValue(initial);
    const user = userEvent.setup();

    render(<InstitutionalForm initialData={initial} onSave={onSave} />);

    expect(screen.getByRole('heading', { name: 'Apresentação' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Sobre e Pilares' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Missão, Visão, Valores e Objetivos' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Contatos' })).toBeInTheDocument();

    const saveButton = screen.getByRole('button', { name: 'Salvar alterações' });
    const discardButton = screen.getByRole('button', { name: 'Descartar alterações' });
    expect(saveButton).toBeDisabled();
    expect(discardButton).toBeDisabled();

    const eyebrowInput = screen.getByLabelText(/Sobretítulo de abertura/i);
    await user.clear(eyebrowInput);
    await user.type(eyebrowInput, 'NUPEE • Novo Texto');

    expect(screen.getByText('Existem alterações não salvas neste formulário.')).toBeInTheDocument();
    expect(saveButton).toBeEnabled();
    expect(discardButton).toBeEnabled();

    await user.click(discardButton);

    expect(eyebrowInput).toHaveValue(initial.heroEyebrow);
    expect(screen.queryByText('Existem alterações não salvas neste formulário.')).not.toBeInTheDocument();
    expect(saveButton).toBeDisabled();
  });

  it('validates fields client-side before submitting and submits updated pillars cleanly', async () => {
    const initial = cloneInstitutional();
    const savedResponse: InstitutionalInfo = {
      ...cloneInstitutional(),
      heroEyebrow: 'NUPEE • Atualizado',
      pillars: [
        initial.pillars[0]!,
        { ...initial.pillars[1]!, description: 'Nova descrição de pesquisa.' },
        initial.pillars[2]!,
      ],
    };
    const onSave = vi.fn().mockResolvedValue(savedResponse);
    const user = userEvent.setup();

    render(<InstitutionalForm initialData={initial} onSave={onSave} />);

    const eyebrowInput = screen.getByLabelText(/Sobretítulo de abertura/i);
    const researchInput = screen.getByLabelText(/Eixo Pesquisa/i);

    await user.clear(eyebrowInput);
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));

    expect(onSave).not.toHaveBeenCalled();
    expect(screen.getByText('Sobretítulo de abertura é obrigatório.')).toBeInTheDocument();

    await user.type(eyebrowInput, 'NUPEE • Atualizado');
    await user.clear(researchInput);
    await user.type(researchInput, 'Nova descrição de pesquisa.');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));

    await waitFor(() => {
      expect(onSave).toHaveBeenCalledTimes(1);
    });
    const sentInfo = onSave.mock.calls[0]![0] as InstitutionalInfo;
    expect(sentInfo.heroEyebrow).toBe('NUPEE • Atualizado');
    expect(sentInfo.pillars[1]?.description).toBe('Nova descrição de pesquisa.');
    expect(screen.getByText('Informações institucionais atualizadas com sucesso.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeDisabled();
  });

  it('maps backend 400 fieldErrors to the corresponding inputs', async () => {
    const initial = cloneInstitutional();
    const onSave = vi.fn().mockRejectedValue(
      new ApiError(400, 'Erro de validação nos dados enviados.', [
        { field: 'teachingDescription', message: 'Descrição de Ensino inválida no servidor.' },
        { field: 'contact.email', message: 'E-mail rejeitado pelo servidor.' },
      ]),
    );
    const user = userEvent.setup();

    render(<InstitutionalForm initialData={initial} onSave={onSave} />);

    const teachingInput = screen.getByLabelText(/Eixo Ensino/i);
    await user.type(teachingInput, ' editado');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));

    await waitFor(() => {
      expect(screen.getByText('Erro de validação nos dados enviados.')).toBeInTheDocument();
    });
    expect(screen.getByText('Descrição de Ensino inválida no servidor.')).toBeInTheDocument();
    expect(screen.getByText('E-mail rejeitado pelo servidor.')).toBeInTheDocument();
    expect(teachingInput).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText(/E-mail institucional/i)).toHaveAttribute('aria-invalid', 'true');

    await user.click(screen.getByRole('button', { name: 'Descartar alterações' }));
    expect(teachingInput).toHaveValue(initial.pillars[0]!.description);
    expect(screen.queryByText('Descrição de Ensino inválida no servidor.')).not.toBeInTheDocument();
  });

  it('preserves edited values and isDirty state when saving fails with 500 or network error', async () => {
    const initial = cloneInstitutional();
    const onSave = vi
      .fn()
      .mockRejectedValueOnce(new ApiError(500, 'Ocorreu um erro interno no servidor.'))
      .mockRejectedValueOnce(new TypeError('Network failure'));
    const user = userEvent.setup();

    render(<InstitutionalForm initialData={initial} onSave={onSave} />);

    const eyebrowInput = screen.getByLabelText(/Sobretítulo de abertura/i);
    await user.clear(eyebrowInput);
    await user.type(eyebrowInput, 'NUPEE • Rascunho Preservado');

    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Ocorreu um erro interno no servidor.');
    });
    expect(eyebrowInput).toHaveValue('NUPEE • Rascunho Preservado');
    expect(screen.getByText('Existem alterações não salvas neste formulário.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeEnabled();

    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(
        'Não foi possível salvar as alterações. Tente novamente.',
      );
    });
    expect(eyebrowInput).toHaveValue('NUPEE • Rascunho Preservado');
    expect(screen.getByRole('button', { name: 'Descartar alterações' })).toBeEnabled();
  });
});
