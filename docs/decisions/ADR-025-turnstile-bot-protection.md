# ADR-025: Bot protection with Cloudflare Turnstile on the auth forms (flagged rollout)

## Status
Accepted (2026-12-08). Implemented: API #408, web #410. Widget and keys set up and the flag on in
`dev` and `staging` on 2026-12-09 (staging after release #412).

## Date
2026-12-08

## Context
- The web runs on Cloud Run behind Cloud Run domain mappings, with DNS-only records on Cloudflare
  ([ADR-024](ADR-024-web-on-cloud-run-and-domain.md)). Retiring Vercel removed its bot firewall
  (backlog OPS-03), so registration is open with no bot protection beyond the auth rate limits.
- The per-IP rate limits act as **one shared bucket** behind the Next proxy
  ([ADR-011](ADR-011-in-memory-auth-rate-limiting.md), backlog PROD-01). They cannot tell one bot
  from all users, so they are a weak defense against scripted sign-ups and credential stuffing.
- Cloudflare's own bot features (Bot Fight Mode, AI-bot blocking, WAF) need a **proxied** record.
  The owner reviewed the options on 2026-12-08:
  - Proxying in front of a Cloud Run domain mapping is not supported. Guides say to keep the
    record DNS-only so Google can issue and renew its certificate.
  - Cloudflare's free plan cannot override the Host header or SNI (Enterprise only), so the proxy
    cannot point at the `run.app` URL directly.
  - A Cloudflare Worker could act as a reverse proxy, but it adds a moving part and a
    100k-requests-per-day cap.
- The abuse that matters for BrewDeck happens on three **anonymous** forms: register, login and
  forgot-password.

## Decision

- **Use Cloudflare Turnstile**, a free CAPTCHA alternative that works without the proxy, on
  `POST /api/auth/register`, `POST /api/auth/login` and `POST /api/auth/forgot-password`.
- **Backend is the source of truth:**
  - Each of those request records gains an optional `captchaToken`.
  - With the flag on, the service verifies the token with Turnstile's `siteverify` endpoint
    **before any side effect**: before creating a user, checking a password, or sending mail.
  - A missing, invalid, expired or already-used token gives **`400`** with `"code":
    "CAPTCHA_FAILED"`.
  - The verified hostname must be one of BrewDeck's own hosts.
  - With the flag off, the token is ignored and behavior is unchanged.
- **Fail closed:** if `siteverify` cannot be reached or times out (short timeout, a few seconds), the
  request gets **`503`** with `"code": "CAPTCHA_UNAVAILABLE"`. Bots never slip through during an
  outage, while real users are blocked until Cloudflare recovers. The per-account rate limits stay
  as the second line (owner decision, 2026-12-08).
- **Public configuration endpoint:** `GET /api/auth/captcha` returns `{ "enabled": boolean,
  "siteKey": string | null }`.
  - The forms are anonymous, and `/api/feature-flags` requires a session.
  - The site key is public by design. It comes from the environment at runtime, so images are not
    rebuilt per environment.
- **Secrets:** the Turnstile secret key is `TURNSTILE_SECRET_KEY`, held in Secret Manager. The site
  key is `TURNSTILE_SITE_KEY`, a plain env var. If the flag is on and either is missing, every
  protected request fails closed with `CAPTCHA_UNAVAILABLE`.
- **Frontend:**
  - A `TurnstileWidget` component loads `https://challenges.cloudflare.com/turnstile/v0/api.js`
    (explicit render) on the three forms only when the config says `enabled`.
  - It sends the token with the form and resets the widget after any failed submit, because a
    token can be used only once.
  - The CSP allows `https://challenges.cloudflare.com` in `script-src` and `frame-src`.
  - Texts come from `messages/{en,es}.json`.
- **Tests and local development** use Cloudflare's documented **test keys** (always-pass and
  always-fail site and secret keys). No Cloudflare account is needed, and CI never calls
  Cloudflare: backend tests stub the verifier, and E2E runs with the flag off.
- **Feature flag:** `auth-turnstile`, type RELEASE, owner Juan (product owner).
  - Seeded **off in every environment**.
  - Enabled environments: `dev` first, then `staging` after the owner's checks.
  - Expires 2027-03-31.
  - Removal condition: enabled in staging and prod and stable for 2 weeks; then make the check
    unconditional and delete the flag rows, `FeatureKeys` entry and tests of the disabled path.
- **Privacy:** Turnstile processes the visitor's IP and browser signals, so Cloudflare becomes a
  processor. The privacy notice drafts (es/en) and `docs/legal/README.md` add it in the same change
  that turns the flag on.

## Rollout
1. This ADR.
2. API: flag seed (V38), verifier, `GET /api/auth/captcha`, request fields, error codes, tests,
   OpenAPI, Postman and docs.
3. Web: widget, config hook, the three forms, CSP, i18n and tests.
4. Owner creates the Turnstile widget (hostnames `dev.brewdeck.com.mx`, `staging.brewdeck.com.mx`;
   Managed mode). Its secret goes to Secret Manager and the keys go to the dev and staging services.
   Then the privacy notice and legal README add Cloudflare, and the flag is turned on in `dev`,
   then `staging`.

## Consequences
- **Positive:**
  - Scripted sign-ups, credential stuffing and reset-mail spam need a real browser challenge.
  - It works with the current DNS-only setup and costs nothing.
  - The backend enforces it.
- **Negative:**
  - A Cloudflare outage blocks register, login and forgot-password while the flag is on (fail
    closed).
  - One more third-party script and processor; CSP exceptions for `challenges.cloudflare.com`.
  - Some privacy tools or old browsers may fail the challenge.
- **Not covered:** caching, AI-crawler blocking and a general WAF. These still need the proxy and
  are revisited with production hosting (PROD-02).

## Alternatives Considered
- **Orange-cloud proxy with SSL Full:** rejected. Certificate renewal through the proxy is
  undocumented and may fail; SSL Full does not validate Google's certificate.
- **Cloudflare Worker reverse proxy:** deferred. It gives the full bot/CDN feature set, at the cost
  of a moving part and a daily request cap.
- **Google reCAPTCHA:** not chosen. It now runs through Google Cloud reCAPTCHA with a monthly free
  quota (Assumption: limits not re-checked for this ADR), and it shares more browser data with
  Google than Turnstile does.
- **hCaptcha:** viable, but Turnstile is free with no visible puzzle in most cases, and DNS is
  already on Cloudflare.
- **Fail open on outage:** rejected by the owner; an attacker who can cause timeouts would bypass
  the check.
