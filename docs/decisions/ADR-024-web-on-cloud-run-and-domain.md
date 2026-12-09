# ADR-024: Web on Cloud Run and the brewdeck.com.mx domain on Cloudflare

## Status
Accepted (2026-12-08). Amends [ADR-017](ADR-017-staging-hosting.md) for the web app; the API and
database parts of ADR-017 stay as they are. Evidence: the
[Cloudflare, Amplify and Cloud Run hosting spike](../product/spikes/cloudflare-amplify-hosting-spike.md).

## Date
2026-12-08

## Context
- The owner will **charge for BrewDeck**. ADR-017 put the web on Vercel Hobby, whose terms are
  personal and non-commercial only. Vercel Pro costs $20 USD per member per month.
- The target is still $0 per month for hosting; a domain is acceptable.
- ADR-013 still applies: the browser talks only to the web origin, and the Next server proxies
  `/api/*` to the API (refresh cookie `SameSite=Strict`, `Path=/api/auth`).
- Options measured in the spike (2026-12-08):
  - **Cloudflare Workers Free** (OpenNext adapter): works after one change, but server rendering
    used ~20–40 ms CPU per page (p50 27 ms) against a 10 ms per-request limit. Workers Paid
    ($5 USD/month) removes the limit.
  - **Cloud Run:** p50 19 ms server time per request, ~3.4 s first request after idle, no CPU cap
    per request, commercial use allowed, inside the free tier that already hosts the API.
  - **AWS Amplify:** cannot run the Spring Boot API; new accounts' free plan ends after 6 months.
- `brewdeck.com` was not available; the owner bought **`brewdeck.com.mx`** and put its DNS on
  Cloudflare (Free plan).

## Decision

- **Web:** Google Cloud Run service `brewdeck-web-<env>`, built from `brewdeck-web/Dockerfile`
  (Next.js `standalone` output, Node 24, non-root, port 8080).
  - Size and scaling (staging): 1 vCPU, 512 MiB, startup CPU boost, `min-instances=0`,
    `max-instances=1`, request-based billing, `us-central1`.
  - Runtime service account `brewdeck-web-runtime` with **no roles**: the web needs no Google Cloud
    access and cannot read the API's secrets.
  - `API_PROXY_TARGET` is a **build argument**, because `rewrites()` is evaluated at build time.
    The deploy workflow reads it from the live API service.
  - `output: "standalone"` only when `NEXT_OUTPUT=standalone` (the Docker build), so `pnpm start`
    and the E2E suite keep the default output.
- **Release flow:** `.github/workflows/deploy-web-staging.yml` deploys on pushes to `master` that
  touch `brewdeck-web/**`, with the same Workload Identity Federation and deployer service account
  as the API (ADR-017). A candidate revision gets no traffic until `/login`, `/privacy` and the
  `/api/*` proxy pass; then traffic moves.
- **Domain and DNS:** `brewdeck.com.mx`, DNS on Cloudflare Free.
  - `staging.brewdeck.com.mx` → Cloud Run **domain mapping** (free; Google-managed certificate).
  - The record is `CNAME → ghs.googlehosted.com`, **DNS only**. The Cloudflare proxy (CDN) stays
    off, because Google renews the certificate by reaching Cloud Run directly.
  - Subdomains: `staging.` now (it is also the UAT environment; there is no separate `uat`),
    `dev.` when a dev environment exists, the apex and `www.` for production. The API gets no
    hostname of its own (ADR-013).
- **API settings:** `BREWDECK_MAIL_FRONTEND_BASE_URL` points at the web domain;
  `CORS_ALLOWED_ORIGINS` lists it.
- **Fallback:** the OpenNext/Wrangler build (`pnpm cf:build`, `wrangler.jsonc`) stays in the
  repository. If Cloud Run's free tier or cold starts become a problem, the web can move to
  Cloudflare Workers Paid without code changes.

### dev environment (added 2026-12-08)

The owner chose these:
- **dev follows `develop`.** Every merge that touches the API or the web redeploys it to
  `dev.brewdeck.com.mx`, Dependabot merges included.
- **Separate Neon project.** `brewdeck-dev` has its own free quota and no staging data.
- **AI stays off.** The setting is the same as in staging.

What it reuses, and what it does not:
- **Shared with staging:** the Google Cloud project, the Artifact Registry repository (separate
  `-dev` image packages) and the Gmail sender.
- **Separate:** services, runtime accounts, secrets, the GitHub environment (`dev`, deploy branch
  `develop`), the deployer account and the **Workload Identity pool** (`github-dev`, which only
  accepts `refs/heads/develop`).
  - The pool is separate because staging's deployer trusts any token from its own pool for this
    repository. A develop provider in that pool would let code merged to `develop`, including
    automerged dependencies, deploy staging.
- **Spring profile:** `staging` (the hosted settings), with
  `BREWDECK_FEATURE_FLAGS_ENVIRONMENT=dev`, so flags read their `dev` rows.

Setup: [staging runbook §16](../development/staging-deployment.md).

## Consequences

- **Positive:**
  - Commercial use is allowed at $0 within Cloud Run's free tier, which does not expire.
  - Web and API share one provider, one deploy mechanism and one set of credentials; the web
    deploys after a release like the API does (backlog OPS-09 no longer depends on Vercel).
  - Fewer processors of personal data once Vercel is turned off.
- **Negative:**
  - ~3–4 s first request after the web has been idle (scale to zero).
  - Static files (JS/CSS) are served by Cloud Run and count against the free tier until a CDN sits
    in front.
  - Cloud Run domain mapping is in preview in `us-central1` and needed ~51 min for the first
    certificate, then a few minutes until every Google edge served it.
  - The web and the API share the free tier (180,000 vCPU-s per month).
- **Security:**
  - The web's runtime account has no permissions; the deployer may act as it
    (`roles/iam.serviceAccountUser` on that account only).
  - The Cloudflare API token is scoped to the `brewdeck.com.mx` zone (DNS edit, zone settings) and
    lives only on the owner's machine (`~/brewdeck-staging/cloudflare.env`, mode 600).
  - The `run.app` URLs stay public (backlog PROD-01 still applies).
- **Follow-ups:**
  - ~~Turn off the Vercel project, remove its URL from `CORS_ALLOWED_ORIGINS`, and remove Vercel as
    a processor from the privacy notice and the legal README (LEGAL-01) in the same change.~~ Done 2026-12-08.
  - Decide on Cloudflare caching (proxied record) with a certificate strategy that survives
    renewal.
  - Production environment and the apex domain (PROD-02); a domain-based email sender (PROD-03).

## Alternatives Considered

- **Vercel Pro:** works with no changes, but $20 USD per member per month.
- **Cloudflare Workers Free:** rejected; SSR CPU per page is 2–4× the 10 ms limit.
- **Cloudflare Workers Paid ($5 USD/month):** viable and kept as the fallback.
- **Cloudflare Containers for the API:** rejected; no free allowance and slow JVM start on small
  instances.
- **AWS Amplify:** rejected; no JVM backend and the free plan expires.
- **Netlify Free:** allows commercial use, but its credit cost for SSR was not measured; not needed
  once Cloud Run worked.
- **A Google load balancer instead of domain mapping:** rejected; about $18 USD per month.
