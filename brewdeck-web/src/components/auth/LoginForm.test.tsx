import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { LoginForm } from './LoginForm';
import { ApiError } from '@/lib/api/client';
import { renderWithTheme } from '@/test/renderWithTheme';
import { installTurnstileStub } from '@/test/turnstileStub';

const pushMock = vi.fn();
vi.mock('next/navigation', () => ({ useRouter: () => ({ push: pushMock, replace: vi.fn() }) }));

const loginMock = vi.fn();
vi.mock('@/lib/auth/AuthProvider', () => ({ useAuth: () => ({ login: loginMock }) }));

let captchaConfig = { isLoading: false, enabled: false, siteKey: null as string | null };
vi.mock('@/hooks/useCaptchaConfig', () => ({ useCaptchaConfig: () => captchaConfig }));

let registrationStatus = { isLoading: false, open: true };
vi.mock('@/hooks/useRegistrationStatus', () => ({ useRegistrationStatus: () => registrationStatus }));

describe('LoginForm', () => {
  afterEach(() => {
    vi.clearAllMocks();
    captchaConfig = { isLoading: false, enabled: false, siteKey: null };
    registrationStatus = { isLoading: false, open: true };
    delete window.turnstile;
  });

  it('links to sign-up while registration is open', () => {
    // Act
    renderWithTheme(<LoginForm />);

    // Assert
    expect(screen.getByRole('link', { name: /^register$/i })).toHaveAttribute('href', '/register');
  });

  it('hides the sign-up link while registration is closed', () => {
    // Arrange
    registrationStatus = { isLoading: false, open: false };

    // Act
    renderWithTheme(<LoginForm />);

    // Assert
    expect(screen.queryByRole('link', { name: /^register$/i })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /log in/i })).toBeInTheDocument();
  });

  it('waits for the Turnstile challenge, then sends its token', async () => {
    // Arrange
    captchaConfig = { isLoading: false, enabled: true, siteKey: 'site-key' };
    const stub = installTurnstileStub();
    loginMock.mockResolvedValue(undefined);
    renderWithTheme(<LoginForm />);
    await userEvent.type(screen.getByLabelText(/^email$/i), 'brewer@example.com');
    await userEvent.type(screen.getByLabelText(/^password$/i, { selector: 'input' }), 'brew-test-pass-001');
    const submit = screen.getByRole('button', { name: /log in/i });
    expect(submit).toBeDisabled();

    // Act
    await waitFor(() => expect(stub.api.render).toHaveBeenCalled());
    act(() => stub.solve('token-1'));
    await userEvent.click(submit);

    // Assert
    await waitFor(() =>
      expect(loginMock).toHaveBeenCalledWith({
        email: 'brewer@example.com',
        password: 'brew-test-pass-001',
        captchaToken: 'token-1',
      }),
    );
  });

  it('explains a rejected Turnstile token and asks for a new challenge', async () => {
    // Arrange
    captchaConfig = { isLoading: false, enabled: true, siteKey: 'site-key' };
    const stub = installTurnstileStub();
    loginMock.mockRejectedValue(
      new ApiError(400, 'The security check failed', undefined, undefined, 'CAPTCHA_FAILED'),
    );
    renderWithTheme(<LoginForm />);
    await waitFor(() => expect(stub.api.render).toHaveBeenCalled());
    act(() => stub.solve('token-1'));
    await userEvent.type(screen.getByLabelText(/^email$/i), 'brewer@example.com');
    await userEvent.type(screen.getByLabelText(/^password$/i, { selector: 'input' }), 'brew-test-pass-001');

    // Act
    await userEvent.click(screen.getByRole('button', { name: /log in/i }));

    // Assert
    expect(await screen.findByText(/security check failed or expired/i)).toBeInTheDocument();
    expect(stub.api.reset).toHaveBeenCalledWith('widget-1');
    expect(screen.getByRole('button', { name: /log in/i })).toBeDisabled();
  });

  it('validates required fields', async () => {
    renderWithTheme(<LoginForm />);
    await userEvent.click(screen.getByRole('button', { name: /log in/i }));
    expect(await screen.findByText(/email is required/i)).toBeInTheDocument();
  });

  it('shows the form and its validation errors in Spanish', async () => {
    renderWithTheme(<LoginForm />, { locale: 'es' });
    await userEvent.click(screen.getByRole('button', { name: 'Iniciar sesión' }));
    expect(await screen.findByText('El correo es obligatorio')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Regístrate' })).toHaveAttribute('href', '/register');
  });

  it('submits credentials and redirects on success', async () => {
    loginMock.mockResolvedValue(undefined);
    renderWithTheme(<LoginForm />);
    await userEvent.type(screen.getByLabelText(/email/i), 'a@b.com');
    await userEvent.type(screen.getByLabelText(/password/i, { selector: 'input' }), 'password1');
    await userEvent.click(screen.getByRole('button', { name: /log in/i }));
    await waitFor(() => expect(loginMock).toHaveBeenCalledWith({ email: 'a@b.com', password: 'password1' }));
    expect(pushMock).toHaveBeenCalledWith('/dashboard');
  });

  it('shows an error alert on 401', async () => {
    loginMock.mockRejectedValue(new Error('bad creds'));
    renderWithTheme(<LoginForm />);
    await userEvent.type(screen.getByLabelText(/email/i), 'a@b.com');
    await userEvent.type(screen.getByLabelText(/password/i, { selector: 'input' }), 'password1');
    await userEvent.click(screen.getByRole('button', { name: /log in/i }));
    expect(await screen.findByText(/could not log in/i)).toBeInTheDocument();
  });

  it('tells the user how long to wait when rate limited', async () => {
    loginMock.mockRejectedValue(new ApiError(429, 'Too many attempts. Try again in 5 minutes.'));
    renderWithTheme(<LoginForm />);
    await userEvent.type(screen.getByLabelText(/email/i), 'a@b.com');
    await userEvent.type(screen.getByLabelText(/password/i, { selector: 'input' }), 'password1');
    await userEvent.click(screen.getByRole('button', { name: /log in/i }));
    expect(await screen.findByText('Too many attempts. Try again in 5 minutes.')).toBeInTheDocument();
    expect(screen.queryByText(/could not log in/i)).not.toBeInTheDocument();
  });
});
