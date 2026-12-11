'use client';

import { useQuery } from '@tanstack/react-query';
import { getRegistrationStatus } from '@/lib/api/registration';
import { keys } from '@/lib/query/keys';

/**
 * Whether sign-up is open (closed launch, ADR-026). Sign-up stays hidden until the server confirms
 * it is open, so a closed environment never flashes the link. A failed request reports "open": the
 * API still decides, and answers 404 when it is closed.
 */
export function useRegistrationStatus() {
  const query = useQuery({
    queryKey: keys.registration.status,
    queryFn: getRegistrationStatus,
    staleTime: 60 * 1000,
    retry: false,
  });
  return {
    isLoading: query.isLoading,
    open: query.isError ? true : query.data?.open === true,
  };
}
