import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { OfflineView } from './OfflineView';
import { renderWithTheme } from '@/test/renderWithTheme';

describe('OfflineView', () => {
  it('says the app is offline and offers a retry', () => {
    renderWithTheme(<OfflineView />);

    expect(screen.getByRole('heading', { name: 'You are offline' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('speaks Spanish', () => {
    renderWithTheme(<OfflineView />, { locale: 'es' });

    expect(screen.getByRole('heading', { name: 'Sin conexión' })).toBeInTheDocument();
  });
});
