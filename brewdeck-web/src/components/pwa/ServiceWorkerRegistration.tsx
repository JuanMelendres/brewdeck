'use client';

import { useEffect } from 'react';

/**
 * Registers public/sw.js, which shows the offline page when the installed app has no network.
 * Production builds only: in `pnpm dev` a service worker would serve stale assets over hot reload.
 */
export function ServiceWorkerRegistration() {
  useEffect(() => {
    if (process.env.NODE_ENV !== 'production' || !('serviceWorker' in navigator)) return;
    navigator.serviceWorker.register('/sw.js').catch(() => {
      // Without a service worker the app still works online; nothing to tell the user.
    });
  }, []);
  return null;
}
