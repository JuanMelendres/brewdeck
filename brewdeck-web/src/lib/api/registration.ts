import { apiFetch } from './client';

/** Whether anyone can sign up in this environment (flag `auth-registration`, ADR-026). */
export type RegistrationStatus = { open: boolean };

/** Public: the sign-in and sign-up pages have no session yet. */
export function getRegistrationStatus(): Promise<RegistrationStatus> {
  return apiFetch<RegistrationStatus>('/api/auth/registration');
}
