import { vi } from 'vitest';
import type { TurnstileApi } from '@/components/auth/TurnstileWidget';

/**
 * Installs a fake `window.turnstile` (Cloudflare's widget API) so tests never load the real script.
 * `solve(token)` plays the user passing the challenge; `expire()` plays the token expiring.
 */
export function installTurnstileStub() {
  let callbacks: { pass?: (token: string) => void; expire?: () => void } = {};
  const api: TurnstileApi = {
    render: vi.fn((_container, options) => {
      callbacks = { pass: options.callback, expire: options['expired-callback'] };
      return 'widget-1';
    }),
    reset: vi.fn(),
    remove: vi.fn(),
  };
  window.turnstile = api;
  return {
    api,
    solve: (token: string) => callbacks.pass?.(token),
    expire: () => callbacks.expire?.(),
    uninstall: () => {
      delete window.turnstile;
    },
  };
}
