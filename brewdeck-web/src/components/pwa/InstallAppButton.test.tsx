import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { InstallAppButton } from './InstallAppButton';
import type { InstallPrompt } from '@/hooks/useInstallPrompt';
import { renderWithTheme } from '@/test/renderWithTheme';

const install = vi.fn().mockResolvedValue(undefined);
let prompt: InstallPrompt = { canInstall: false, isIos: false, isStandalone: false, install };
vi.mock('@/hooks/useInstallPrompt', () => ({ useInstallPrompt: () => prompt }));

describe('InstallAppButton', () => {
  afterEach(() => {
    prompt = { canInstall: false, isIos: false, isStandalone: false, install };
    install.mockClear();
  });

  it('opens the browser install dialog when the browser offers one', async () => {
    prompt = { ...prompt, canInstall: true };
    const onDone = vi.fn();
    renderWithTheme(<InstallAppButton onDone={onDone} />);

    await userEvent.click(screen.getByRole('button', { name: 'Install app' }));

    expect(install).toHaveBeenCalledTimes(1);
    expect(onDone).toHaveBeenCalled();
  });

  it('explains Add to Home Screen on iPhone and iPad', async () => {
    prompt = { ...prompt, isIos: true };
    renderWithTheme(<InstallAppButton />);

    await userEvent.click(screen.getByRole('button', { name: 'Install app' }));

    expect(screen.getByRole('dialog', { name: 'Add BrewDeck to your Home Screen' })).toBeInTheDocument();
    expect(screen.getByText(/Add to Home Screen/, { selector: 'li' })).toBeInTheDocument();
    expect(install).not.toHaveBeenCalled();
  });

  it('is hidden inside the installed app', () => {
    prompt = { ...prompt, canInstall: true, isStandalone: true };
    renderWithTheme(<InstallAppButton />);

    expect(screen.queryByRole('button', { name: 'Install app' })).not.toBeInTheDocument();
  });

  it('is hidden on a browser that cannot install', () => {
    renderWithTheme(<InstallAppButton />);

    expect(screen.queryByRole('button', { name: 'Install app' })).not.toBeInTheDocument();
  });

  it('speaks Spanish', () => {
    prompt = { ...prompt, canInstall: true };
    renderWithTheme(<InstallAppButton />, { locale: 'es' });

    expect(screen.getByRole('button', { name: 'Instalar app' })).toBeInTheDocument();
  });
});
