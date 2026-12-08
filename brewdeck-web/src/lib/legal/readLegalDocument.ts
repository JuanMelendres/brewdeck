import privacyEn from '../../../content/legal/privacy.en.md?raw';
import privacyEs from '../../../content/legal/privacy.es.md?raw';
import termsEn from '../../../content/legal/terms.en.md?raw';
import termsEs from '../../../content/legal/terms.es.md?raw';
import type { AppLocale } from '@/i18n/config';

export type LegalDocumentKind = 'privacy' | 'terms';

/**
 * The legal texts (LEGAL-01). The Markdown files in `content/legal/` stay the single source; they
 * are bundled at build time (`?raw` imports, see the Turbopack rule in `next.config.ts`) instead of
 * read from disk, so the pages also work on hosts without a filesystem, such as Cloudflare Workers.
 */
const LEGAL_DOCUMENTS: Record<LegalDocumentKind, Record<AppLocale, string>> = {
  privacy: { en: privacyEn, es: privacyEs },
  terms: { en: termsEn, es: termsEs },
};

export function readLegalDocument(kind: LegalDocumentKind, locale: AppLocale): string {
  return LEGAL_DOCUMENTS[kind][locale];
}
