# ADR-026: Production environment at brewdeck.com.mx

## Status
Accepted (2026-12-10). Implemented 2026-12-15: release `v1.0.0` is live at `brewdeck.com.mx`, closed
(registration off). Amended 2026-12-15: mail is on in prod through Gmail until PROD-03 (see below). Builds on
[ADR-017](ADR-017-staging-hosting.md) (API on Cloud Run, Neon) and
[ADR-024](ADR-024-web-on-cloud-run-and-domain.md) (web on Cloud Run, the domain). Backlog PROD-02.

## Date
2026-12-10

## Context
- dev (`develop`) and staging/UAT (`master`) run on Cloud Run and Neon in the Google Cloud project
  `brewdeck-staging-52833`. Each merge deploys its environment automatically.
- BrewDeck will charge users. Production needs its own API, web and database, at the apex
  `brewdeck.com.mx`.
- Not ready for the public yet:
  - The privacy notice still has `[Pending]` items for legal review (LEGAL-01, flag `legal-terms`).
  - Email goes through a Gmail app password; production needs a sender on the domain (PROD-03).
  - There is no backup plan beyond Neon's restore window (PROD-04).
- Target cost stays near $0 per month, plus the domain.

## Decision

The owner chose these on 2026-12-10:

- **Separate Google Cloud project** (`brewdeck-prod-<suffix>`) on the same billing account.
  - Production secrets, IAM and logs are isolated from dev and staging. Access to staging grants
    nothing in production.
  - The Cloud Run free tier is per billing account, so a second project adds no cost; prod, staging
    and dev share it.
  - Its own Artifact Registry repository, deployer service account, runtime service accounts
    (`brewdeck-api-prod-runtime` with secret access only; `brewdeck-web-prod-runtime` with no
    roles) and **Workload Identity pool** `github-prod`.
- **Separate Neon project** `brewdeck-prod` (PostgreSQL 16, AWS `us-east-2`, next to `us-central1`),
  direct host with `sslmode=require`, like staging and dev.
- **Deploys only from a release tag, with approval.**
  - Publishing a GitHub Release whose tag (`vX.Y.Z`, SemVer) points to a commit on `master` starts
    `deploy-prod.yml`.
  - The workflow's GitHub environment `production` needs the owner's approval, and only allows
    `v*` tags.
  - The `github-prod` pool accepts only tokens for this repository with a `refs/tags/v*` ref and the
    `production` environment. Branch merges, Dependabot and the staging/dev workflows cannot
    deploy production.
  - The API job runs first; the web job waits for it (`needs:`). This closes OPS-09 for
    production.
  - Images are built from the tag, not copied from staging: the commit is the one staging already
    runs, and the web image needs the production API URL at build time (ADR-024).
  - Same candidate pattern as staging: a revision with no traffic, health checks, then traffic.
- **Domain:**
  - `brewdeck.com.mx` (apex) is the canonical address: Cloud Run domain mapping, A/AAAA records in
    Cloudflare, **DNS only** (same certificate reason as ADR-024).
  - `www.brewdeck.com.mx` redirects (301) to the apex with a Cloudflare Redirect Rule. Its record is
    proxied and points nowhere (`AAAA 100::`), so Google never needs to reach it.
- **Spring profile `prod`** gets the hosted settings staging has today (Cloud Run `PORT`, small
  Hikari pool that lets Neon scale to zero). Feature flags read their `prod` rows, which are off.
- **Closed launch.** Production is deployed and tested but not announced:
  - New flag `auth-registration` (RELEASE): on in local, dev, test and staging; **off in prod**.
    While off, `POST /api/auth/register` answers 404 and the web hides sign-up.
  - The owner's own account is created by turning the flag on briefly, or by SQL.
  - **Email through Gmail** while closed (amended 2026-12-15). The plan was mail off until PROD-03,
    but the `StartupSafetyCheck` refuses `brewdeck.mail.enabled=false` under the `prod` profile
    (otherwise reset and verification links would be logged), and the first deploy failed on it.
    Prod uses the same Gmail app password as staging (secret `brewdeck-mail-password`, copied into
    the prod project). PROD-03 replaces it with a domain sender before opening.
  - Turnstile on in prod from the start (the widget gets the `brewdeck.com.mx` hostname).
- **Scaling:** `min-instances=0`, `max-instances=1` for both services, like staging. Cold starts are
  accepted while closed; revisit before go-live.
- **Metrics export (OBS-01):** off in prod until the owner sets up Grafana Cloud.

### Go-live checklist (opening registration)
1. PROD-03: domain sender with SPF/DKIM replaces Gmail; `auth-require-email-verification` decided.
2. LEGAL-01: texts approved by a lawyer; `legal-terms` on in prod.
3. PROD-04: backup and restore drill.
4. OPS-05: the Google Cloud billing account is a full account (the free trial ends around
   2027-01-03 and would stop every project).
5. Scaling and cold starts reviewed.
6. `auth-registration` on in prod.

## Rollout
1. This ADR.
2. API: `prod` profile parity, flag `auth-registration` (migration, service check, tests, docs).
3. Web: hide sign-up while the flag is off.
4. Owner: Neon project `brewdeck-prod`; the database password goes to Secret Manager from the
   clipboard. Turnstile widget gets the `brewdeck.com.mx` hostname.
5. Infrastructure: the project, APIs, registry, secrets, accounts, WIF pool, GitHub environment;
   first API and web deploy; domain mapping, DNS and the `www` redirect.
6. `deploy-prod.yml` and the runbook; first release tag.

## Consequences
- **Positive:**
  - Production cannot be changed by a merge, a dependency update or the staging/dev pipelines.
  - Each release is a tag: easy to see what runs in production and to redeploy an older tag.
  - Still $0 hosting within the shared free tier.
- **Negative:**
  - One more project to look after (APIs, IAM, budget alert).
  - Prod, staging and dev share the Cloud Run free tier (180,000 vCPU-s per month).
  - Cold starts in production (about 3–4 s web, longer for the API) while `min-instances=0`.
  - A small monthly cost for Artifact Registry storage and Secret Manager versions above the free
    allowances (cents).
- **Security:**
  - The production deployer can act only as the two production runtime accounts.
  - Production secrets live only in the production project.
  - The `run.app` URLs stay public (PROD-01).

## Alternatives Considered
- **Same project as staging:** less setup, but anyone with staging access could read production
  secrets and data. Rejected by the owner.
- **Deploy prod on every merge to `master`:** no window to test in staging first. Rejected.
- **Manual `workflow_dispatch` deploys:** works, but a tag records exactly what was released.
- **Open at once with Gmail as the sender:** deliverability and sending limits, and legal texts are
  not approved. Rejected.
- **Cloudflare proxy (CDN) in front of the apex:** still breaks Google's certificate renewal
  (ADR-024). Revisit with a certificate strategy that survives renewal.
