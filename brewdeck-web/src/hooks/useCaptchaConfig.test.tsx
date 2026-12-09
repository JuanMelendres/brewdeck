import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useCaptchaConfig } from './useCaptchaConfig';
import * as captchaApi from '@/lib/api/captcha';

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

afterEach(() => vi.restoreAllMocks());

describe('useCaptchaConfig', () => {
  it('returns the server settings', async () => {
    vi.spyOn(captchaApi, 'getCaptchaConfig').mockResolvedValue({ enabled: true, siteKey: 'site-key' });

    const { result } = renderHook(() => useCaptchaConfig(), { wrapper });

    await waitFor(() => expect(result.current.isLoading).toBe(false));
    expect(result.current).toMatchObject({ enabled: true, siteKey: 'site-key' });
  });

  it('reports not enabled when the request fails', async () => {
    vi.spyOn(captchaApi, 'getCaptchaConfig').mockRejectedValue(new Error('network'));

    const { result } = renderHook(() => useCaptchaConfig(), { wrapper });

    await waitFor(() => expect(result.current.isLoading).toBe(false));
    expect(result.current).toMatchObject({ enabled: false, siteKey: null });
  });
});
