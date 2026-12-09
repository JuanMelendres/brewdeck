import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ForgotPasswordForm } from './ForgotPasswordForm';
import { ApiError } from '@/lib/api/client';
import { renderWithTheme } from '@/test/renderWithTheme';
import { installTurnstileStub } from '@/test/turnstileStub';

const forgotPasswordMock = vi.fn();
vi.mock('@/lib/api/auth', () => ({
  forgotPassword: (body: unknown) => forgotPasswordMock(body),
}));

let captchaConfig = { isLoading: false, enabled: false, siteKey: null as string | null };
vi.mock('@/hooks/useCaptchaConfig', () => ({ useCaptchaConfig: () => captchaConfig }));

describe('ForgotPasswordForm', () => {
  afterEach(() => {
    vi.clearAllMocks();
    captchaConfig = { isLoading: false, enabled: false, siteKey: null };
    delete window.turnstile;
  });

  it('sends the Turnstile token and explains when the check is unavailable', async () => {
    // Arrange
    captchaConfig = { isLoading: false, enabled: true, siteKey: 'site-key' };
    const stub = installTurnstileStub();
    forgotPasswordMock.mockRejectedValue(
      new ApiError(503, 'Unavailable', undefined, undefined, 'CAPTCHA_UNAVAILABLE'),
    );
    renderWithTheme(<ForgotPasswordForm />);
    await waitFor(() => expect(stub.api.render).toHaveBeenCalled());
    act(() => stub.solve('token-1'));
    await userEvent.type(screen.getByLabelText(/^email$/i), 'brewer@example.com');

    // Act
    await userEvent.click(screen.getByRole('button', { name: /send reset link/i }));

    // Assert
    await waitFor(() =>
      expect(forgotPasswordMock).toHaveBeenCalledWith({
        email: 'brewer@example.com',
        captchaToken: 'token-1',
      }),
    );
    expect(await screen.findByText(/security check is unavailable/i)).toBeInTheDocument();
    expect(stub.api.reset).toHaveBeenCalledWith('widget-1');
  });

  it('validates the email field', async () => {
    renderWithTheme(<ForgotPasswordForm />);
    await userEvent.click(screen.getByRole('button', { name: /send reset link/i }));
    expect(await screen.findByText(/email is required/i)).toBeInTheDocument();
    expect(forgotPasswordMock).not.toHaveBeenCalled();
  });

  it('submits the email and shows the generic confirmation', async () => {
    forgotPasswordMock.mockResolvedValue({ message: 'ok' });
    renderWithTheme(<ForgotPasswordForm />);
    await userEvent.type(screen.getByLabelText(/email/i), 'a@b.com');
    await userEvent.click(screen.getByRole('button', { name: /send reset link/i }));
    await waitFor(() => expect(forgotPasswordMock).toHaveBeenCalledWith({ email: 'a@b.com' }));
    expect(await screen.findByText(/if that email exists/i)).toBeInTheDocument();
  });

  it('shows an error alert on failure', async () => {
    forgotPasswordMock.mockRejectedValue(new Error('network'));
    renderWithTheme(<ForgotPasswordForm />);
    await userEvent.type(screen.getByLabelText(/email/i), 'a@b.com');
    await userEvent.click(screen.getByRole('button', { name: /send reset link/i }));
    expect(await screen.findByText(/could not send the reset link/i)).toBeInTheDocument();
  });

  it('tells the user how long to wait when rate limited', async () => {
    forgotPasswordMock.mockRejectedValue(
      new ApiError(429, 'Too many attempts. Try again in 45 minutes.'),
    );
    renderWithTheme(<ForgotPasswordForm />);
    await userEvent.type(screen.getByLabelText(/email/i), 'a@b.com');
    await userEvent.click(screen.getByRole('button', { name: /send reset link/i }));
    expect(await screen.findByText('Too many attempts. Try again in 45 minutes.')).toBeInTheDocument();
  });
});
