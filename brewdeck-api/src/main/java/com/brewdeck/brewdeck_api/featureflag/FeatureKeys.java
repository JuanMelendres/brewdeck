package com.brewdeck.brewdeck_api.featureflag;

/**
 * Centralized, typed feature keys. Never scatter raw flag-key string literals through the codebase
 * — reference a constant here so renames and removals are mechanical and greppable. Keys are
 * stable, descriptive, kebab-case, and match the {@code feature_key} column seeded via Flyway.
 */
public final class FeatureKeys {

  /** AI recipe suggestion + improvement (POST /api/recipes/suggest, /api/recipes/{id}/improve). */
  public static final String AI_RECIPE_ASSISTANT = "brew-recipe-ai-assistant";

  /**
   * Blocks accounts with an unverified email from everything except verifying (ADR-012). RELEASE
   * flag, off by default until real email delivery is confirmed.
   */
  public static final String REQUIRE_EMAIL_VERIFICATION = "auth-require-email-verification";

  /**
   * Email change with confirmation from the new address (ADR-019). RELEASE flag, off until the web
   * flow ships. Guards request and confirm; cancel is never guarded.
   */
  public static final String EMAIL_CHANGE = "auth-email-change";

  /**
   * Privacy notice and terms (LEGAL-01). RELEASE flag, off until a lawyer approves the texts. When
   * on, sign-up requires accepting {@code LegalTerms.CURRENT_VERSION}.
   */
  public static final String LEGAL_TERMS = "legal-terms";

  /**
   * Cloudflare Turnstile on register, login and forgot-password (ADR-025). RELEASE flag, off until
   * the widget and keys exist; dev first, then staging. Failing closed when Turnstile is down.
   */
  public static final String TURNSTILE = "auth-turnstile";

  /**
   * Whether anyone can sign up (ADR-026 closed launch). RELEASE flag: on in local, dev, test and
   * staging; off in prod until the go-live checklist is done. While off, register answers 404.
   */
  public static final String REGISTRATION = "auth-registration";

  private FeatureKeys() {}
}
