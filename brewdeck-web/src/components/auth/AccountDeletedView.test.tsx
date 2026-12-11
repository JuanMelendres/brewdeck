import { screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AccountDeletedView } from './AccountDeletedView';
import { renderWithTheme } from '@/test/renderWithTheme';

let registrationStatus = { isLoading: false, open: true };
vi.mock('@/hooks/useRegistrationStatus', () => ({ useRegistrationStatus: () => registrationStatus }));

describe('AccountDeletedView', () => {
  afterEach(() => {
    registrationStatus = { isLoading: false, open: true };
  });

  it('offers a new account while registration is open', () => {
    // Act
    renderWithTheme(<AccountDeletedView />);

    // Assert
    expect(screen.getByRole('link', { name: /create a new account/i })).toHaveAttribute('href', '/register');
  });

  it('offers no new account while registration is closed', () => {
    // Arrange
    registrationStatus = { isLoading: false, open: false };

    // Act
    renderWithTheme(<AccountDeletedView />);

    // Assert
    expect(screen.getByRole('heading', { name: /your account was deleted/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /create a new account/i })).not.toBeInTheDocument();
  });
});
