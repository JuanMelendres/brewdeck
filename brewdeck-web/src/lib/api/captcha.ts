import { apiFetch } from './client';

/**
 * Whether register, login and forgot-password need a Cloudflare Turnstile token, and the public site
 * key for the widget (ADR-025). `siteKey` is null when the server has none configured.
 */
export type CaptchaConfig = { enabled: boolean; siteKey: string | null };

/** Public: the auth forms have no session yet. */
export function getCaptchaConfig(): Promise<CaptchaConfig> {
  return apiFetch<CaptchaConfig>('/api/auth/captcha');
}
