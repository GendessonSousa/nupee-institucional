import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { INSTITUTIONAL_PRELIMINARY_CONTENT } from '../../data/institutionalContent';
import { resetApiClientState } from '../../services/apiClient';
import { AdminInstitutionalPage } from '../AdminInstitutionalPage';

describe('AdminInstitutionalPage', () => {
  beforeEach(() => {
    resetApiClientState();
    vi.restoreAllMocks();
  });

  it('shows load error on failure and recovers when clicking retry', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 500, message: 'Erro ao consultar dados.', fieldErrors: [] }), {
          status: 500,
        }),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            ...INSTITUTIONAL_PRELIMINARY_CONTENT,
            updatedAt: '2026-12-02T15:30:00Z',
          }),
          { status: 200 },
        ),
      );

    const user = userEvent.setup();
    render(<AdminInstitutionalPage />);

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Erro ao consultar dados.');
    });

    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => {
      expect(screen.getByLabelText(/Sobretítulo de abertura/i)).toHaveValue(
        INSTITUTIONAL_PRELIMINARY_CONTENT.heroEyebrow,
      );
    });
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });
});
