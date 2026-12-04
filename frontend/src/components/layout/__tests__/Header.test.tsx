import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { Header } from '../Header';

describe('Header mobile navigation behavior', () => {
  const originalInnerWidth = window.innerWidth;

  beforeEach(() => {
    Object.defineProperty(window, 'innerWidth', {
      configurable: true,
      writable: true,
      value: 360,
    });
  });

  afterEach(() => {
    Object.defineProperty(window, 'innerWidth', {
      configurable: true,
      writable: true,
      value: originalInnerWidth,
    });
  });

  it('opens mobile menu, closes on Escape restoring focus, and closes when clicking a mobile link', async () => {
    const user = userEvent.setup();
    render(<Header />);

    const toggleButton = screen.getByRole('button', { name: 'Abrir menu de navegação' });
    expect(toggleButton).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByRole('navigation', { name: 'Navegação mobile' })).not.toBeInTheDocument();

    await user.click(toggleButton);
    const mobileNav = screen.getByRole('navigation', { name: 'Navegação mobile' });
    expect(mobileNav).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Fechar menu de navegação' })).toHaveAttribute(
      'aria-expanded',
      'true',
    );

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('navigation', { name: 'Navegação mobile' })).not.toBeInTheDocument();
    expect(toggleButton).toHaveFocus();

    await user.click(toggleButton);
    const reopenedNav = screen.getByRole('navigation', { name: 'Navegação mobile' });
    await user.click(within(reopenedNav).getByRole('link', { name: /Equipe/i }));
    expect(screen.queryByRole('navigation', { name: 'Navegação mobile' })).not.toBeInTheDocument();
  });

  it('closes mobile menu when clicking outside header and when resizing to desktop width', async () => {
    const user = userEvent.setup();
    render(
      <div>
        <Header />
        <main>
          <button type="button">Conteúdo externo</button>
        </main>
      </div>,
    );

    const toggleButton = screen.getByRole('button', { name: 'Abrir menu de navegação' });
    await user.click(toggleButton);
    expect(screen.getByRole('navigation', { name: 'Navegação mobile' })).toBeInTheDocument();

    // Clique fora fecha o menu
    fireEvent.pointerDown(screen.getByRole('button', { name: 'Conteúdo externo' }));
    expect(screen.queryByRole('navigation', { name: 'Navegação mobile' })).not.toBeInTheDocument();

    // Redimensionar dentro da faixa mobile mantém o menu aberto; cruzar para >= 1024px fecha
    await user.click(toggleButton);
    expect(screen.getByRole('navigation', { name: 'Navegação mobile' })).toBeInTheDocument();

    Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 768 });
    fireEvent(window, new Event('resize'));
    expect(screen.getByRole('navigation', { name: 'Navegação mobile' })).toBeInTheDocument();

    Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 1024 });
    fireEvent(window, new Event('resize'));
    expect(screen.queryByRole('navigation', { name: 'Navegação mobile' })).not.toBeInTheDocument();
  });
});
