# ADR-027: Installable web app (PWA) without caching personal data

## Status
Accepted (2026-12-15). Implemented in the web PR `feat/web-pwa-install`.

## Date
2026-12-15

## Context
- The web already had a manifest (`src/app/manifest.ts`, `display: standalone`) and icons, so
  browsers could install it, but nothing in the app said so. It had no shortcuts and nothing to show
  when the network is down.
- The owner asked for the "install as an app" experience of a sibling project. That project caches
  whole pages for offline use, which is fine for public recipes.
- BrewDeck's pages and `/api/*` responses belong to a signed-in user. Data cached on the device
  would stay there after logout and on a shared phone or computer.

## Decision
- **Manifest:** add `id`, `scope` and long-press shortcuts (brew sessions, recipes, coffees). The
  description and shortcut names follow the request's language (ADR-015), so the route renders per
  request.
- **Service worker** (`public/sw.js`, registered only in production builds):
  - Never intercepts `/api/*`, non-GET requests or other origins.
  - Never caches page HTML. A navigation goes to the network; if it fails, the cached `/offline`
    page is shown.
  - Caches only the `/offline` page, the build assets it needs and any `/_next/static/*` or
    `/icons/*` file (hashed or fixed, the same for every user).
  - `VERSION` in the file is bumped when its behavior changes; old `brewdeck-*` caches are deleted.
- **"Install app"** in the navigation: Chrome, Edge and Android open the browser's install dialog
  (`beforeinstallprompt`); iPhone and iPad get the Share → Add to Home Screen steps. Hidden inside
  the installed app and on browsers that cannot install.
- No feature flag: the change is complete in one PR, frontend only, and has no server side effects.

## Consequences
- The app opens full screen from the home screen. Offline, it explains that it needs a connection
  instead of the browser's error page.
- No offline reading of coffees, recipes or sessions. Doing that later needs its own decision
  (what to store, encryption, clearing on logout).
- The offline page is cached in the language active when the service worker installed.
- A broken service worker can keep serving old assets. Recovery: ship a fixed `sw.js` with a new
  `VERSION`, or as a last resort a `sw.js` that unregisters itself.
