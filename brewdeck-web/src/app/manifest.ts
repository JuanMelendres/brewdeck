import type { MetadataRoute } from 'next';
import { getTranslations } from 'next-intl/server';
import { palettes } from '@/lib/theme/tokens';

/**
 * Makes BrewDeck installable as an app (PWA). Icons come from `scripts/generate-brand-icons.mjs`.
 * Text follows the request's language (ADR-015), so this route renders per request.
 */
export default async function manifest(): Promise<MetadataRoute.Manifest> {
  const t = await getTranslations('pwa.manifest');
  return {
    id: '/',
    name: 'BrewDeck',
    short_name: 'BrewDeck',
    description: t('description'),
    start_url: '/',
    scope: '/',
    display: 'standalone',
    background_color: palettes.light.background.default,
    theme_color: palettes.light.primary.main,
    icons: [
      { src: '/icons/icon-192.png', sizes: '192x192', type: 'image/png', purpose: 'any' },
      { src: '/icons/icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'any' },
      { src: '/icons/icon-maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
    ],
    // Long-press on the home-screen icon.
    shortcuts: [
      { name: t('shortcuts.brewSessions'), url: '/brew-sessions' },
      { name: t('shortcuts.recipes'), url: '/recipes' },
      { name: t('shortcuts.coffees'), url: '/coffees' },
    ],
  };
}
