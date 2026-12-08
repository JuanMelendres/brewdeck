import { describe, expect, it } from 'vitest';
import { readLegalDocument } from '@/lib/legal/readLegalDocument';

describe('readLegalDocument', () => {
  it('returns the English privacy notice', () => {
    // Act
    const markdown = readLegalDocument('privacy', 'en');

    // Assert
    expect(markdown).toMatch(/^# BrewDeck privacy notice/);
  });

  it('returns the Spanish privacy notice', () => {
    // Act
    const markdown = readLegalDocument('privacy', 'es');

    // Assert
    expect(markdown).toMatch(/^# Aviso de privacidad integral de BrewDeck/);
  });

  it.each(['en', 'es'] as const)('returns non-empty terms in %s that differ from the privacy notice', (locale) => {
    // Act
    const terms = readLegalDocument('terms', locale);

    // Assert
    expect(terms.trim().length).toBeGreaterThan(0);
    expect(terms).not.toBe(readLegalDocument('privacy', locale));
  });
});
