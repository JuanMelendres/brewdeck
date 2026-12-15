import { existsSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it, vi } from 'vitest';
import { palettes } from '@/lib/theme/tokens';
import manifest from './manifest';

vi.mock('next-intl/server', () => ({
  getTranslations: async (namespace: string) => (key: string) => `${namespace}.${key}`,
}));

const PUBLIC_DIR = join(__dirname, '..', '..', 'public');

describe('manifest', () => {
  it('opens BrewDeck as a standalone app from the home screen', async () => {
    const result = await manifest();

    expect(result).toMatchObject({ id: '/', name: 'BrewDeck', start_url: '/', scope: '/', display: 'standalone' });
    expect(result.theme_color).toBe(palettes.light.primary.main);
    expect(result.description).toBe('pwa.manifest.description');
  });

  it('lists 192 and 512 px icons plus a maskable one, all present in public/', async () => {
    const icons = (await manifest()).icons ?? [];

    expect(icons.map((icon) => `${icon.sizes} ${icon.purpose}`)).toEqual([
      '192x192 any',
      '512x512 any',
      '512x512 maskable',
    ]);
    icons.forEach((icon) => expect(existsSync(join(PUBLIC_DIR, icon.src))).toBe(true));
  });

  it('offers translated shortcuts to brew sessions, recipes and coffees', async () => {
    const shortcuts = (await manifest()).shortcuts ?? [];

    expect(shortcuts).toEqual([
      { name: 'pwa.manifest.shortcuts.brewSessions', url: '/brew-sessions' },
      { name: 'pwa.manifest.shortcuts.recipes', url: '/recipes' },
      { name: 'pwa.manifest.shortcuts.coffees', url: '/coffees' },
    ]);
  });
});
