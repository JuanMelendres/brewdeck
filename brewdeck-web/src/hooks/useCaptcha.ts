'use client';

import { useCallback, useState } from 'react';
import { useCaptchaConfig } from '@/hooks/useCaptchaConfig';

/**
 * Turnstile state for one auth form (ADR-025). `ready` is true when no token is needed or one has
 * been issued. Call `reset()` after any failed submit: a token can be used only once.
 */
export function useCaptcha() {
  const config = useCaptchaConfig();
  const [token, setToken] = useState<string | null>(null);
  const [resetSignal, setResetSignal] = useState(0);

  const reset = useCallback(() => {
    setToken(null);
    setResetSignal((signal) => signal + 1);
  }, []);

  const required = config.enabled && config.siteKey !== null;
  return {
    required,
    siteKey: config.siteKey,
    token,
    setToken,
    resetSignal,
    reset,
    ready: !required || token !== null,
  };
}
