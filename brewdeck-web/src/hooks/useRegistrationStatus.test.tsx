import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useRegistrationStatus } from './useRegistrationStatus';
import * as registrationApi from '@/lib/api/registration';

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

afterEach(() => vi.restoreAllMocks());

describe('useRegistrationStatus', () => {
  it('reports closed while loading, then the server answer', async () => {
    // Arrange
    vi.spyOn(registrationApi, 'getRegistrationStatus').mockResolvedValue({ open: false });

    // Act
    const { result } = renderHook(() => useRegistrationStatus(), { wrapper });

    // Assert
    expect(result.current).toMatchObject({ isLoading: true, open: false });
    await waitFor(() => expect(result.current.isLoading).toBe(false));
    expect(result.current.open).toBe(false);
  });

  it('reports open when the server says so', async () => {
    // Arrange
    vi.spyOn(registrationApi, 'getRegistrationStatus').mockResolvedValue({ open: true });

    // Act
    const { result } = renderHook(() => useRegistrationStatus(), { wrapper });

    // Assert
    await waitFor(() => expect(result.current.open).toBe(true));
  });

  it('reports open when the request fails, leaving the decision to the API', async () => {
    // Arrange
    vi.spyOn(registrationApi, 'getRegistrationStatus').mockRejectedValue(new Error('network'));

    // Act
    const { result } = renderHook(() => useRegistrationStatus(), { wrapper });

    // Assert
    await waitFor(() => expect(result.current.isLoading).toBe(false));
    expect(result.current.open).toBe(true);
  });
});
