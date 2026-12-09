'use client';

import { useQuery } from '@tanstack/react-query';
import { getCaptchaConfig } from '@/lib/api/captcha';
import { keys } from '@/lib/query/keys';

/**
 * The Turnstile settings for the auth forms (ADR-025). A failed request reports "not enabled": the
 * API still decides, and answers CAPTCHA_FAILED if it does require a token.
 */
export function useCaptchaConfig() {
  const query = useQuery({
    queryKey: keys.captcha.config,
    queryFn: getCaptchaConfig,
    staleTime: 60 * 1000,
    retry: false,
  });
  return {
    isLoading: query.isLoading,
    enabled: query.data?.enabled === true,
    siteKey: query.data?.siteKey ?? null,
  };
}
