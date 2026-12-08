# Technical Spike: Cloudflare and AWS Amplify as hosts for BrewDeck

## 1. Summary

Staging runs on **Vercel (web) + Google Cloud Run (API) + Neon (database)** since 2026-10-15
([ADR-017](../../decisions/ADR-017-staging-hosting.md)). The owner has used Cloudflare for client
landing pages and received an email about **AWS Amplify**, and asks:

- **Q:** can the web app and/or the API move to Cloudflare at $0, leaving the database on Neon?
- **Q:** can the whole stack move to Cloudflare, or at least the web app?
- **Q:** can the `brewdeck` domain be bought through Cloudflare?
- **Q:** is AWS Amplify useful for BrewDeck?
- **Decision expected:** where to buy the domain, and whether to move the web app and/or the API
  off the current hosts.

Research date: **2026-12-08**. Prices and limits come from public docs and secondary sources
listed in [Sources](#sources); recheck them before setting anything up.

## 2. Background

Facts from the repository:

- **Web:** Next.js **16.4.3**, React 19, `next-intl`, MUI. `next.config.ts` rewrites `/api/*` to
  the server-side `API_PROXY_TARGET` (ADR-013: the browser only talks to the web origin; the
  refresh cookie is `SameSite=Strict`, `Path=/api/auth`). `proxyTimeout` is 100 s.
- **Web reads files at request time:** `src/lib/legal/readLegalDocument.ts` reads
  `content/legal/**` with `fs`, traced via `outputFileTracingIncludes` (LEGAL-01).
- **API:** Spring Boot 4.1 on Java 21, Docker image, deployed to Cloud Run by
  `.github/workflows/deploy-api-staging.yml` (Workload Identity Federation, health-checked
  revisions). Runs at 1 vCPU / 1 GiB, `min-instances=0`, `max-instances=1`.
- **API startup is CPU-bound:** the [free hosting spike](free-hosting-spike.md) measured ~8 s at
  1 vCPU and ~6.5 min at 0.1 vCPU.
- **Database:** Neon Free, direct endpoint, Flyway on startup. Out of scope here: it stays.
- **Backlog:** `PROD-02` (production hosting, custom domain, Cloudflare in front) and `PROD-03`
  (production email domain, SPF/DKIM) are open and owner-driven.

## 3. Problem Statement

We need to know whether Cloudflare or AWS Amplify can host BrewDeck's **Next.js server** and/or
its **JVM API** at $0 (or close to it) without breaking the ADR-013 proxy/cookie model, and where
to register the domain so that `PROD-02` and `PROD-03` can start.

## 4. Goals

- Compare Cloudflare (Workers, Containers, Registrar) and AWS Amplify with the current setup.
- Say what is free forever, what is free for a while, and what costs money.
- Identify code changes and risks each move would require.
- Recommend a direction and the cheapest POC that would confirm it.

## 5. Non-Goals

- Moving the database off Neon.
- Implementing a migration or changing workflows.
- Choosing a production email provider (`PROD-03`), beyond noting the domain enables it.
- The home-lab option (still deferred).

## 6. Key Questions

- **Q-001:** Can the Next.js app run on Cloudflare's free plan with the current features
  (rewrites proxy, `next-intl`, `fs` reads)?
- **Q-002:** Can the Spring Boot API run on Cloudflare, and at what cost?
- **Q-003:** What does a domain cost at Cloudflare Registrar, and what are the strings attached?
- **Q-004:** Can AWS Amplify host the web app, the API, or both, and is it free long-term?
- **Q-005:** Does any move improve on the current setup enough to justify the work?

## 7. Constraints

- **Cost:** $0/month target; a domain (~$11/year) is acceptable.
- **ADR-013:** browser must keep calling only the web origin; the web server proxies `/api/*`.
- **JVM:** the API needs ~1 GiB and a real vCPU to start in seconds.
- **Ops:** one person; fewer providers and less manual work is better.
- **Commercial use:** if BrewDeck ever earns money, Vercel Hobby's "non-commercial" terms no
  longer fit.

## 8. Options Considered

| Option | Description | Pros | Cons | Complexity | Risk |
|---|---|---|---|---|---|
| **A. Current + domain at Cloudflare** | Vercel + Cloud Run + Neon; buy the domain at Cloudflare Registrar, DNS on Cloudflare, point the web domain at Vercel | No migration; everything already automated; domain at cost | Three providers; Vercel Hobby is non-commercial | Low | Low |
| **B. Web on Cloudflare Workers, API stays on Cloud Run** | Next.js via the OpenNext adapter (`@opennextjs/cloudflare`) on Workers; `API_PROXY_TARGET` still points at Cloud Run | Free plan allows commercial use; domain, DNS and web in one vendor; no idle cold start for the web | 10 ms CPU per request on Free; adapter gaps; `fs` legal pages need rework; new deploy pipeline | Medium | Medium |
| **C. Everything on Cloudflare (Workers + Containers)** | Web as in B; API as a Cloudflare Container behind a Worker | Single vendor besides Neon | **Not free**: Containers require Workers Paid ($5/month); JVM on small tiers starts slowly; Containers are newer | High | Medium–High |
| **D. Web on AWS Amplify Hosting, API stays on Cloud Run** | Next.js SSR on Amplify (Lambda-based) | AWS practice; Git-based deploys | Free only during the new-account Free plan (6 months / credits); a 4th provider; some Next.js features lag | Medium | Medium |
| **E. API on AWS Amplify** | — | — | **Not possible as is**: Amplify Gen 2 backends are TypeScript (Lambda, AppSync, Cognito), not a JVM container | — | — |

## 9. Evaluation Criteria

| Criterion | Description | Weight |
|---|---|---|
| Cost | $0 indefinitely, not just a trial | High |
| Compatibility | Works with ADR-013 proxy, Next.js 16, Spring Boot without rewrites | High |
| Operations | Few providers, automated deploys, little manual work | High |
| Commercial readiness | Terms allow a paid product later | Medium |
| Learning value | Practice with a platform the owner wants to learn | Low |

## 10. Research Findings

### Finding 1: Cloudflare Workers Free can host Next.js, but CPU per request is tight

- **Facts:** Workers Free allows 100,000 requests/day and **10 ms CPU per invocation** (waiting on
  network does not count); over the limit returns error 1102. Memory is 128 MB. Workers Paid
  ($5/month) raises CPU to minutes per request. Since 2026-09-04 the script size limit is
  **64 MiB uncompressed on all plans** (the old 3 MiB Free limit is gone; OpenNext's docs still
  show the old number).
- **Facts:** OpenNext's Cloudflare adapter supports Next.js 16 per recent sources; Node.js
  middleware (Next ≥ 15.2) is not supported. Cloudflare also ships **Vinext**, a Vite-based Next.js
  reimplementation (~94% of the Next.js 16 API); Wrangler's auto-config picks Vinext, OpenNext
  needs manual setup.
- **Assumption:** server-rendering a page with MUI + `next-intl` may exceed 10 ms CPU on cold
  isolates. Not measured.
- **TODO:** confirm OpenNext handles `rewrites()` to an external origin (`/api/*` → Cloud Run) and
  streams long responses (the 100 s `proxyTimeout`).
- **Repository impact:** `readLegalDocument.ts` reads Markdown with `fs` at request time. Workers
  has no real filesystem for traced files; the legal pages would likely need to import the
  Markdown at build time instead.
- **Impact:** Option B is plausible at $0 but must be proven with a POC; if CPU exceeds 10 ms, the
  web costs $5/month.

### Finding 2: The API cannot run on Cloudflare for free

- **Facts:** Cloudflare Containers have **no Free-plan allowance**. They need Workers Paid
  ($5/month), which includes 25 GiB-hours of memory, 375 vCPU-minutes and 200 GB-hours of disk per
  month; usage beyond that is billed per 10 ms. Requests also go through a Worker and a Durable
  Object, both billed.
- **Facts:** predefined instance types range from `lite` (256 MiB, 1/16 vCPU) to `standard-4`;
  `basic` is 1 GiB. Custom types need ≥ 3 GiB per vCPU. Containers can sleep after idle; cold start
  is 1–3 s **plus** app startup, and each wake gets a fresh disk.
- **Assumption:** on a sub-1-vCPU tier the JVM would take well over a minute to start (the earlier
  spike measured 6.5 min at 0.1 vCPU). A 1 vCPU tier with enough memory is `standard-2`
  (6 GiB), which would use up the 25 GiB-hour allowance in about 4 hours awake.
- **Impact:** Option C costs at least $5/month and likely more, versus $0 today on Cloud Run,
  whose free tier does not expire.

### Finding 3: Cloudflare Registrar sells domains at cost, with DNS lock-in

- **Facts:** Cloudflare Registrar charges the registry price plus the ICANN fee, with no markup on
  registration or renewal, and includes WHOIS privacy, DNSSEC and TLS at no extra cost.
- **Facts:** a `.com` is about **$11.17/year** after Verisign's 2026-11-01 increase (secondary
  source; confirm on domains.cloudflare.com). `.dev` and `.app` are sold at wholesale but their
  prices were not confirmed in this research. Both are HSTS-preloaded (HTTPS only), which is fine
  for BrewDeck.
- **Fact (known Cloudflare Registrar rule):** domains registered there must use Cloudflare DNS.
- **Impact:** buying the domain at Cloudflare works with every option above. With Option A,
  point the web domain at Vercel as a **DNS-only** (grey cloud) record, as Vercel recommends;
  Cloud Run needs no custom domain because the browser never calls it (ADR-013). The domain also
  unblocks `PROD-03` (SPF/DKIM).

### Finding 4: AWS Amplify can host the web app, not the Spring Boot API, and is not free long-term

- **Facts:** Amplify Hosting runs Next.js SSR on managed compute (Lambda); official docs list
  Next.js 12–15, while the `@aws-amplify/adapter-nextjs` 1.7.0 release and AWS Japan's 2026 guide
  report Next.js 16 working. On-Demand ISR and some edge/streaming features are not supported.
- **Facts:** AWS accounts created since **2025-07-15** get the new Free Tier: $100 in credits
  (up to $200 with onboarding tasks). A **Free plan account closes after 6 months** or when
  credits run out. Accounts created earlier keep the legacy 12-month free tier.
- **Facts:** published Amplify allowances (secondary sources, to confirm on the AWS pricing page)
  are about 1,000 build minutes, 15 GB served, 5 GB stored and 100 GB-hours of SSR compute per
  month; after that, roughly $0.01/build minute, $0.15/GB served and $0.20/GB-hour of SSR.
- **Facts:** Amplify Gen 2 backends are defined in TypeScript (Lambda, AppSync, Cognito, DynamoDB).
  It does not run a Spring Boot container. Running the API on AWS would mean App Runner, ECS or
  EC2, which ADR-017 already deferred.
- **Impact:** Amplify adds a fourth provider and replaces a free-forever web host with a
  time-limited one. Its value for BrewDeck is AWS practice, not cost.

### Finding 5: The current setup is already the cheapest one that fits the JVM

- **Facts:** Cloud Run's free tier (180,000 vCPU-s, 360,000 GiB-s, 2 M requests per month) does
  not expire, and the deploy pipeline is automated. Vercel Hobby is free but non-commercial.
- **Impact:** the only real gain from moving is commercial-use terms (Option B) and having web +
  domain + DNS in one place. Neither is urgent while BrewDeck is a staging/portfolio project.

## 11. Proof of Concept Plan

Only if the owner wants Option B. Time-box: **half a day**.

- **Build:** deploy `brewdeck-web` from a branch to a `*.workers.dev` URL with
  `@opennextjs/cloudflare`, `API_PROXY_TARGET` pointing at staging Cloud Run.
- **Do not build:** CI workflow, custom domain, Vinext migration.
- **Files likely touched:** `brewdeck-web/package.json` (adapter + Wrangler), a new
  `wrangler.jsonc` and `open-next.config.ts`, and `src/lib/legal/readLegalDocument.ts` (build-time
  import).
- **Validate:**
  1. `wrangler deploy` succeeds; note the uncompressed upload size.
  2. Login, token refresh after access-token expiry, logout (ADR-013 cookie path).
  3. Dashboard, recipes list, a form submit with a server 400, `/privacy` and `/terms` in `en`
     and `es`.
  4. Workers dashboard: CPU time per request (p50/p99) against the 10 ms Free limit; any 1102.
  5. Security headers from `next.config.ts` and `X-Robots-Tag` are present.
- **Success:** all of the above pass on the Free plan with p99 CPU under 10 ms.

## 12. Proof of Concept Results

Run on 2026-12-08, branch `spike/cloudflare-workers-poc`, **locally only** (Wrangler on `workerd`,
the same runtime Cloudflare uses). The API was the `staging`-profile Docker image against the
Compose Postgres and Mailpit (`docs/development/setup.md` §6). Not yet deployed to Cloudflare.

**Changes needed:**

- `@opennextjs/cloudflare` 1.20.20 and `wrangler` 4.171.1 as dev dependencies; `esbuild` and
  `workerd` added to `allowBuilds` in `pnpm-workspace.yaml` (native binaries).
- **Next.js 16.4.3 → 16.4.6** (patch): the adapter's peer range is `>=16.4.5`.
- New `wrangler.jsonc` and `open-next.config.ts`; scripts `cf:build`, `cf:preview`, `cf:deploy`;
  `.open-next/` and `.wrangler/` in `.gitignore` and ESLint's ignores (ESLint crashed scanning the
  generated bundle).
- **Legal pages:** `readLegalDocument` read `content/legal/*.md` with `fs` at request time. On
  Workers this failed with `ENOENT … '/bundle/content/legal/privacy.en.md'` (HTTP 500). It now
  imports the Markdown at build time (`?raw` + a Turbopack `type: 'text'` rule in
  `next.config.ts`, which replaces `outputFileTracingIncludes`). This works on Vercel too. Added
  `readLegalDocument.test.ts`.
- **Build-time note:** `rewrites()` is evaluated during the build, so `API_PROXY_TARGET` must be set
  in the **build** environment (same as on Vercel).

**Results:**

| Check | Result |
|---|---|
| `pnpm cf:build` | Pass |
| Worker size (`wrangler deploy --dry-run`) | 12,106 KiB uncompressed / 2,596 KiB gzip — under the 64 MiB limit (and under the old 3 MiB Free limit) |
| `/`, `/login`, `/dashboard`, `/recipes`, `/coffees` | 200, 11–30 ms warm (local) |
| `/privacy`, `/terms` in `en` and `es` | 500 before the fix, 200 after |
| Security headers, `X-Robots-Tag: noindex` | Present |
| Register → verify email (Mailpit) → login through the Worker's `/api/*` proxy | 202 → 204 → 200 |
| Paginated list, create coffee | 200 (`content` present), 201 |
| Refresh cookie | `Path=/api/auth; Secure; HttpOnly; SameSite=Strict` set through the proxy; refresh 200 with a rotated cookie |
| Logout, then refresh | 204, then 401 |
| Server 400 `validationErrors` | Passed through unchanged |
| 403/429 cases | Same responses with and without the Worker (CSRF header, email verification, rate limit); API behavior, not the proxy |
| `pnpm test` / `type-check` / `lint` / `build` | 504 tests pass; no type or lint errors (3 warnings in files this POC did not touch); Vercel build still passes |

**Deployed run (2026-12-08):** Worker `brewdeck-web-poc` on the owner's Cloudflare account (Free
plan, `*.workers.dev`), built with `API_PROXY_TARGET` = the staging Cloud Run URL. 25 requests to
each of 8 pages, 10 failed logins and 1 cookie-less refresh, from one client in Mexico. CPU time
from `wrangler tail` (215 events):

| Path | CPU p50 | CPU max |
|---|---|---|
| `/`, `/login`, `/register` | 29–40 ms | 274–546 ms |
| `/dashboard`, `/recipes`, `/coffees` | 22–27 ms | 226–351 ms |
| `/privacy`, `/terms` | 20–24 ms | 138–241 ms |
| `/api/auth/login` (proxy only) | 4 ms | 9 ms |
| **All** | **27 ms** (p90 89 ms, p99 351 ms) | 546 ms |

- 201 of 215 requests used more than 10 ms CPU. All still returned the expected status (pages
  200, failed login 401, refresh without cookie 401); no error 1102 in this short run.
- Response time seen by the client: p50 ~0.27–0.34 s per page, ~0.55 s for proxied login.
- Headers (`X-Robots-Tag: noindex`, CSP report-only, `X-Frame-Options`) present.

**Conclusion:** server rendering costs ~20–40 ms CPU per page, 2–4× the Free plan's 10 ms limit.
Cloudflare did not reject these requests, but the documented limit says it may (error 1102), so
**the Free plan is not a safe host**. On **Workers Paid ($5/month)** the per-request limit is
minutes, and the included 30 M CPU-ms/month cover about 1 M page renders at 27 ms. The `/api/*`
proxy alone (4 ms) would fit the Free plan.

**Not validated yet:**

- Long proxied requests (the 100 s `proxyTimeout` for AI) through a deployed Worker.
- A real browser session (login, refresh, CRUD) and the Playwright E2E suite against the Worker.

## 13. Trade-Off Analysis

| Trade-Off | Benefit | Cost |
|---|---|---|
| Stay on Vercel vs move web to Workers | No work, best Next.js compatibility | Non-commercial terms; separate vendor from DNS |
| Workers Free vs Workers Paid | $0 | 10 ms CPU cap may break SSR; Paid is $5/month |
| API on Cloud Run vs Cloudflare Containers | $0, fast 1 vCPU start, automated | One more vendor than an all-Cloudflare stack |
| Amplify vs Vercel/Workers | AWS practice | Free only for 6 months on a new account; 4th provider |
| Domain at Cloudflare vs another registrar | At-cost, free privacy/DNSSEC, DNS + CDN in one place | Must use Cloudflare DNS; transfers out are possible but manual |

## 14. Risks

| Risk | Impact | Likelihood | Mitigation |
|---|---|---|---|
| SSR exceeds 10 ms CPU on Workers Free | Pages fail with 1102 | Medium | POC measurement; fall back to Vercel or pay $5 |
| OpenNext gap (external rewrites, streaming, `fs`) | Login refresh or legal pages break | Medium | POC checklist; build-time Markdown import |
| Cloudflare Containers billing surprise | Monthly cost grows with awake time | Medium | Don't move the API; keep Cloud Run |
| AWS Free plan account closes after 6 months | Web goes down or starts billing | High (by design) | Don't use Amplify for staging; use it only as a separate AWS learning sandbox |
| Proxying Vercel through Cloudflare (orange cloud) | Cache/TLS conflicts, as Vercel warns | Medium | DNS-only record for the Vercel domain |
| Free-tier terms change | Unexpected cost | Low–Medium | Recheck limits before each change; budget alerts |

## 15. Recommendation

**Recommended option: A now (buy the domain at Cloudflare, keep Vercel + Cloud Run + Neon),
with B as an optional POC later.**

- **Domain:** buy it at Cloudflare Registrar (~$11/year for `.com`; confirm `.dev`/`.app` prices).
  Cheapest renewals, free privacy, and Cloudflare DNS is where `PROD-02` wanted to be anyway.
- **API:** keep it on Cloud Run. Cloudflare cannot run it for free (Containers need $5+/month and
  a small vCPU makes the JVM slow to start); Amplify cannot run it at all.
- **Web:** keep it on Vercel for now. Moving to Workers is worth it only when BrewDeck needs
  commercial terms or the owner wants a single vendor, and only after the POC in §11 passes on
  the Free plan.
- **Amplify:** not recommended for BrewDeck. It cannot host the Java API, and its free usage
  ends with the 6-month Free plan on new accounts. Use it, if at all, as an AWS learning sandbox.
- **Assumptions:** traffic stays at staging/portfolio levels; the owner accepts a ~$11/year
  domain; Neon stays.

### POC 2: web on Google Cloud Run (2026-12-08)

The owner asked for a free host that allows commercial use. Cloud Run already hosts the API and its
free tier does not expire, so the web was tried there too.

- **Changes:** `brewdeck-web/Dockerfile` (Node 24, Next `standalone` output, non-root, ~96 MB
  image), `.dockerignore`, and `output` in `next.config.ts` set to `standalone` only when
  `NEXT_OUTPUT=standalone` (the Docker build). Vercel and `pnpm start` (Playwright) are unchanged.
  `API_PROXY_TARGET` is a build argument.
- **Deploy:** service `brewdeck-web-poc` in the staging project, `us-central1`, 1 vCPU, 512 MiB,
  `min-instances=0`, `max-instances=1`, startup CPU boost, public. It runs as a new service account
  `brewdeck-web-runtime` with **no roles** (the web needs no GCP access and cannot read the API's
  secrets).

| Check | Result |
|---|---|
| 8 pages × 25, `/api/auth/refresh` without cookie | All 200; refresh 401 through the proxy |
| Server latency from Cloud Run logs (202 requests) | **p50 19 ms**, p90 33 ms, p99 116 ms |
| Client latency (from Mexico) | ~0.27–0.31 s per page, like Workers |
| Cold start after ~20 min idle | First request 3.4 s (instance up ~1.2 s, `Ready in 0ms`); next 0.32 s |
| Headers, `noindex` | Present |
| `pnpm test` / `type-check` / `lint` / `build` | 504 tests pass; no errors; default build has no `standalone` output |

**Cost estimate (assumption, not measured over a month):** request-based billing charges vCPU time
while requests are in flight, rounded up to 100 ms. At 19 ms per request, the 180,000 vCPU-s
free tier covers on the order of 1.8 M isolated requests per month, shared with the API. A page view
is more than one request (HTML, RSC data, JS/CSS), so static assets should be cached by Cloudflare
(proxied DNS) in front of the web service.

**Conclusion:** Cloud Run runs the web app at **$0** within the free tier, with no CPU cap per
request and commercial use allowed. The cost is a ~3 s first request after idle.

**Update after the POCs (2026-12-08):** the owner will charge for BrewDeck, which rules out Vercel
Hobby. The POC shows the app works on Workers with one small change (build-time legal texts), but
needs **Workers Paid ($5/month)** for CPU. The options for the web are **Cloud Run ($0, POC 2)**, **Workers Paid ($5 USD/month)** and **Vercel
Pro ($20 USD/month per member)**. **Recommended: Cloud Run for the web**, next to the API, with
the domain and proxied DNS (free CDN) on Cloudflare; Workers Paid stays the fallback if traffic
outgrows the free tier or cold starts become a problem. The database stays on Neon.

**Domain set up (2026-12-08):** `brewdeck.com.mx` with DNS on Cloudflare; `staging.brewdeck.com.mx`
is a Cloud Run domain mapping to `brewdeck-web-staging` (certificate by Google Trust Services,
~51 min to issue). All pages, the `/api/*` proxy (401/400 pass-through) and headers checked over
HTTPS; the API's `CORS_ALLOWED_ORIGINS` and `BREWDECK_MAIL_FRONTEND_BASE_URL` now point at it.
Steps: [staging runbook §15](../../development/staging-deployment.md).

## 16. Decision

- **Decision:** web on Cloud Run, domain `brewdeck.com.mx` with DNS on Cloudflare; Workers Paid as
  the fallback.
- **Date:** 2026-12-08
- **Owner:** Juan (product owner)
- **Status:** Accepted — [ADR-024](../../decisions/ADR-024-web-on-cloud-run-and-domain.md)

## 17. Next Steps

1. Owner picks the domain name and TLD; check the live price on domains.cloudflare.com and buy.
2. Add the domain to the Vercel project (DNS-only record) and set it as the staging web URL;
   update [staging-deployment.md](../../development/staging-deployment.md).
3. Optionally run the §11 POC on a branch and record results in §12.
4. Use the domain to start `PROD-03` (domain-based sender, SPF/DKIM).
5. If the web moves to Workers, write an ADR that amends ADR-017.

## 18. ADR Candidate

- **ADR needed:** Yes, but only if the web moves off Vercel or the API off Cloud Run. Buying the
  domain alone can be a note in ADR-017 and the runbook.
- **Suggested title:** "ADR-0xx: Web hosting on Cloudflare Workers and domain on Cloudflare".
- **Reason:** changes the deployment architecture described in ADR-017.

## 19. Open Questions

- **OQ-001:** ~~Which domain?~~ Owner chose **`brewdeck.com`** (2026-12-08), with subdomains for
  non-production environments. TODO: confirm availability before buying. Fallback if taken:
  `brewdeck.com.mx` (owner reports it is free). It fits a Mexico-first product (the Spanish privacy
  notice prevails, LEGAL-01). Cloudflare's TLD policy page lists `.com.mx` (NIC México), but a
  2025 community thread says `.mx` is not supported: check the dashboard. If Cloudflare cannot
  register it, buy it from a NIC México registrar and point its nameservers to Cloudflare's free
  DNS; subdomains and Workers routes work the same.
- **OQ-002:** ~~Will BrewDeck charge money?~~ Yes (owner, 2026-12-08). Vercel Hobby is
  non-commercial, so the web needs Vercel Pro or another host; this triggered the §11 POC.
- **OQ-003:** Does the owner still want AWS practice, and if so, in a separate sandbox account?
- **OQ-004:** Subdomain map. Owner proposed `dev`, `test` and `uat`. The API already knows
  `local`, `dev`, `test`, `staging` and `prod` (`EnvironmentResolver`); there is no `uat`.
  Proposal (pending owner confirmation):

  | Host | Spring profile | Deploys from | Purpose | AI |
  |---|---|---|---|---|
  | — (laptop) | `local` | working tree | Development | On (Ollama, ADR-016) |
  | `dev.brewdeck.com` | `dev` | `develop`, every merge | Integration; flags on for testing | Off until a hosted LLM is chosen (Claude API costs money; Ollama needs a large VM) |
  | — (CI only) | `test` | pull requests | Automated tests (Testcontainers, Playwright); no public host | Off (mocked) |
  | `staging.brewdeck.com` (= UAT) | `staging` | `master`, each release | Prod-like acceptance before release | Same as prod will be |
  | `brewdeck.com` | `prod` | release tag | Production | TBD |

  Staging and UAT are the same role here; a separate `uat` would need a new environment in
  `EnvironmentResolver`, flag seed rows in a Flyway migration and an `application-uat.yml`.
  Each extra hosted environment shares the same Cloud Run free tier (per billing account) and
  needs its own Neon branch or project; check Neon Free's branch/project limits.

## 20. Assumptions

- **Assumption-001:** Page SSR CPU time on Workers is unknown until measured.
- **Assumption-002:** JVM startup on fractional vCPU scales roughly like the earlier 0.1 vCPU
  measurement.
- **Assumption-003:** The owner's AWS account (if any) was created after 2025-07-15, so the
  6-month Free plan rules apply.
- **Assumption-004:** Secondary-source prices (`.com` $11.17, Amplify allowances) match the live
  pricing pages.

## Sources

Checked 2026-12-08.

- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits)
- [Cloudflare Workers pricing](https://developers.cloudflare.com/workers/platform/pricing/)
- [Cloudflare changelog: increased Worker size limit (2026-09-04)](https://developers.cloudflare.com/changelog/post/2026-09-04-increased-worker-size-limit/)
- [Cloudflare Containers pricing](https://developers.cloudflare.com/containers/pricing/)
- [Cloudflare Containers limits and instance types](https://developers.cloudflare.com/containers/platform-details/limits)
- [Cloudflare Containers FAQ](https://developers.cloudflare.com/containers/faq/)
- [Next.js on Workers with OpenNext (Cloudflare docs)](https://developers.cloudflare.com/workers/framework-guides/web-apps/opennext/)
- [OpenNext Cloudflare adapter](https://opennext.js.org/cloudflare)
- [Vercel: Next.js on Vercel vs Cloudflare](https://vercel.com/kb/guide/next-js-on-vercel-vs-cloudflare)
- [Cloudflare blog: Vinext](https://blog.cloudflare.com/vinext-nextjs-on-vite/)
- [Cloudflare Registrar](https://www.cloudflare.com/products/registrar/) ·
  [Registrar docs](https://developers.cloudflare.com/registrar) ·
  [.dev domains](https://www.cloudflare.com/en-gb/application-services/products/registrar/buy-dev-domains/)
- [Domain renewal price comparison (.com after 2026-11-01)](https://leanopstech.com/blog/domain-renewal-price-comparison/)
- [AWS Amplify pricing](https://aws.amazon.com/amplify/pricing/)
- [Amplify support for Next.js](https://docs.aws.amazon.com/amplify/latest/userguide/ssr-amplify-support.html) ·
  [SSR supported features](https://docs.aws.amazon.com/amplify/latest/userguide/ssr-supported-features.html)
- [adapter-nextjs 1.7.0 adds Next.js 16 (Classmethod)](https://dev.classmethod.jp/articles/aws-amplify-adapter-nextjs-v1-7-0-next-js-16/)
- [Next.js on AWS 2026 (AWS Japan, Zenn)](https://zenn.dev/aws_japan/articles/nextjs-on-aws-2026)
- [AWS Free Tier: $200 credits and 6-month free plan](https://aws.amazon.com/about-aws/whats-new/2025/07/aws-free-tier-credits-month-free-plan) ·
  [AWS Free Tier terms](https://aws.amazon.com/free/terms)
- [Amplify vs Vercel pricing for Next.js (DEV)](https://dev.to/u11d/aws-amplify-vs-vercel-complete-pricing-comparison-for-nextjs-applications-1a48)
