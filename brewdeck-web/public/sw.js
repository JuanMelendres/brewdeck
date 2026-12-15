// BrewDeck service worker: makes the installed app open with a friendly page when there is no
// network. Registered by src/components/pwa/ServiceWorkerRegistration.tsx (production builds only).
//
// Privacy rule: nothing personal is stored on the device. /api/* is never intercepted and page HTML
// (which can belong to a signed-in user) is never cached. Only the /offline page and build assets
// (/_next/static/*, hashed and identical for every user) and /icons/* are cached.
//
// Bump VERSION whenever this file's behavior changes; the old caches are deleted on activate.
const VERSION = 'v1';
const PREFIX = 'brewdeck-';
const STATIC_CACHE = `${PREFIX}static-${VERSION}`;
const OFFLINE_URL = '/offline';

self.addEventListener('install', (event) => {
  event.waitUntil(
    (async () => {
      const cache = await caches.open(STATIC_CACHE);
      const assets = new Set(['/icons/icon-192.png']);
      const response = await fetch(OFFLINE_URL, { cache: 'reload' });
      if (response.ok) {
        // The offline page's own CSS and scripts, so it renders without the network.
        const html = await response.clone().text();
        for (const match of html.matchAll(/(?:href|src)="(\/_next\/static\/[^"]+)"/g)) {
          assets.add(match[1]);
        }
        await cache.put(OFFLINE_URL, response);
      }
      await cache.addAll([...assets]);
      await self.skipWaiting();
    })(),
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    (async () => {
      for (const name of await caches.keys()) {
        if (name.startsWith(PREFIX) && name !== STATIC_CACHE) await caches.delete(name);
      }
      await self.clients.claim();
    })(),
  );
});

async function cacheFirst(request) {
  const cached = await caches.match(request);
  if (cached) return cached;
  const response = await fetch(request);
  if (response.ok) {
    const cache = await caches.open(STATIC_CACHE);
    await cache.put(request, response.clone());
  }
  return response;
}

async function networkOrOfflinePage(request) {
  try {
    return await fetch(request);
  } catch {
    const offline = await caches.match(OFFLINE_URL);
    return offline ?? Response.error();
  }
}

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return;

  if (request.mode === 'navigate') {
    event.respondWith(networkOrOfflinePage(request));
  } else if (url.pathname.startsWith('/_next/static/') || url.pathname.startsWith('/icons/')) {
    event.respondWith(cacheFirst(request));
  }
});
