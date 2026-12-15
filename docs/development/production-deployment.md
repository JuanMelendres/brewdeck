# Production deployment (brewdeck.com.mx)

Decision: [ADR-026](../decisions/ADR-026-production-environment.md). The patterns (Cloud Run,
Neon, domain mapping, candidate revisions) are the same as staging; see the
[staging runbook](staging-deployment.md) for the background. This page lists what differs and the
production values.

> Never type secrets into a terminal command or a chat. Copy them, then run a script that reads the
> clipboard, stores the value in Secret Manager and clears the clipboard.

## 1. Values

| What | Value |
|---|---|
| Google Cloud project | `brewdeck-prod-37433` (number `696242065216`), billing account shared with staging |
| Region | `us-central1` |
| Local settings | `~/brewdeck-prod/env.sh` (`GCP_PROJECT`, `REGION`), `~/brewdeck-prod/api.env.yaml` |
| Services | `brewdeck-api-prod`, `brewdeck-web-prod` |
| Runtime accounts | `brewdeck-api-prod-runtime` (reads its secrets only), `brewdeck-web-prod-runtime` (no roles) |
| Deployer | `brewdeck-prod-deployer`: `roles/run.developer`, `roles/artifactregistry.writer`, `iam.serviceAccountUser` on the two runtime accounts only |
| Workload Identity | pool `github-prod`, provider `brewdeck`; condition `repository_id == 1226185460`, `ref` starts with `refs/tags/v`, `environment == production` |
| GitHub environment | `production`: owner approval, deployments only from `v*` tags; variables `GCP_PROJECT_ID`, `GCP_REGION`, `GCP_DEPLOY_SERVICE_ACCOUNT`, `GCP_WORKLOAD_IDENTITY_PROVIDER` |
| Registry | Artifact Registry `brewdeck` (keeps the 2 newest images) |
| Secrets | `brewdeck-prod-jwt-secret` (random), `brewdeck-prod-db-password` (Neon), `brewdeck-turnstile-secret` (same widget as dev/staging) |
| Database | Neon project `brewdeck-prod`, PostgreSQL 16, AWS `us-east-2`, database `brewdeck`, role `brewdeck_owner` |

## 2. One-time setup (done 2026-12-10)

```bash
source ~/brewdeck-prod/env.sh
gcloud projects create "$GCP_PROJECT" --name=brewdeck-prod
gcloud billing projects link "$GCP_PROJECT" --billing-account=<BILLING_ACCOUNT>
gcloud services enable run.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com \
  cloudresourcemanager.googleapis.com --project "$GCP_PROJECT"
```

Then, as in staging §4.1, §5.1, §5.2 and the dev section §16: the registry with its cleanup
policy, the JWT secret, the three service accounts, the deployer's roles, the Workload Identity pool
and provider (condition above) and the `workloadIdentityUser` binding for
`principalSet://…/workloadIdentityPools/github-prod/attribute.repository_id/1226185460`.

A new project can answer `IAM_PERMISSION_DENIED` to the owner for a few minutes (Artifact Registry,
Workload Identity pools). Wait and retry.

The `production` environment was created with the GitHub API (required reviewer: the owner;
custom deployment policy: tag `v*`), and its four variables with `gh variable set --env production`.

**Budget alert:** budget `brewdeck-prod` scoped to this project (20 MXN; alerts at 50/90/100 % actual
and 100 % forecasted), created with `gcloud billing budgets create`. The console works too:
Billing → Budgets & alerts, same amounts as staging §3.3.

## 3. Database

1. In Neon, create the project `brewdeck-prod`: PostgreSQL **16**, AWS `us-east-2`, database
   `brewdeck`, role `brewdeck_owner`. Compute 0.25 CU minimum and maximum, scale to zero on.
2. Copy the role's password and run the clipboard script (`save-prod-db-password.zsh`). It stores
   `brewdeck-prod-db-password` and clears the clipboard.
3. Give the API runtime account access:

   ```bash
   gcloud secrets add-iam-policy-binding brewdeck-prod-db-password --project "$GCP_PROJECT" \
     --member="serviceAccount:brewdeck-api-prod-runtime@$GCP_PROJECT.iam.gserviceaccount.com" \
     --role=roles/secretmanager.secretAccessor
   ```

Use the **direct** host (without `-pooler`) and `sslmode=require` in `DB_URL`, as in staging.

4. Mail (Gmail until PROD-03): copy the staging secret `brewdeck-mail-password` into this project
   without printing it (`gcloud secrets versions access latest … | gcloud secrets create
   brewdeck-mail-password --data-file=-`), then grant the API runtime account the same accessor role.

## 4. Services

The workflow only ships images; the services' settings are set once here. Create both with
Google's sample image first, because `--no-traffic` cannot create a service.

`~/brewdeck-prod/api.env.yaml` (no secrets):

```yaml
SPRING_PROFILES_ACTIVE: "prod"
DB_URL: "jdbc:postgresql://<NEON_PROD_DIRECT_HOST>/brewdeck?sslmode=require"
DB_USER: "brewdeck_owner"
CORS_ALLOWED_ORIGINS: "https://brewdeck.com.mx"
BREWDECK_MAIL_FRONTEND_BASE_URL: "https://brewdeck.com.mx"
BREWDECK_MAIL_ENABLED: "true"    # Gmail until PROD-03 (StartupSafetyCheck refuses false in prod)
BREWDECK_MAIL_FROM: "BrewDeck <SENDER_GMAIL_ADDRESS>"
SPRING_MAIL_HOST: "smtp.gmail.com"
SPRING_MAIL_PORT: "587"
SPRING_MAIL_USERNAME: "<SENDER_GMAIL_ADDRESS>"
SPRING_MAIL_SMTP_AUTH: "true"
SPRING_MAIL_SMTP_STARTTLS: "true"
TURNSTILE_SITE_KEY: "<SITE_KEY>"
TURNSTILE_ALLOWED_HOSTNAMES: "brewdeck.com.mx"
```

```bash
source ~/brewdeck-prod/env.sh
gcloud run deploy brewdeck-api-prod --project "$GCP_PROJECT" --region "$REGION" \
  --image=us-docker.pkg.dev/cloudrun/container/hello \
  --service-account="brewdeck-api-prod-runtime@$GCP_PROJECT.iam.gserviceaccount.com" \
  --env-vars-file="$HOME/brewdeck-prod/api.env.yaml" \
  --set-secrets=DB_PASSWORD=brewdeck-prod-db-password:latest,BREWDECK_JWT_SECRET=brewdeck-prod-jwt-secret:latest,TURNSTILE_SECRET_KEY=brewdeck-turnstile-secret:latest,SPRING_MAIL_PASSWORD=brewdeck-mail-password:latest \
  --cpu=1 --memory=1Gi --cpu-boost --min-instances=0 --max-instances=1 \
  --allow-unauthenticated --quiet

gcloud run deploy brewdeck-web-prod --project "$GCP_PROJECT" --region "$REGION" \
  --image=us-docker.pkg.dev/cloudrun/container/hello \
  --service-account="brewdeck-web-prod-runtime@$GCP_PROJECT.iam.gserviceaccount.com" \
  --cpu=1 --memory=512Mi --cpu-boost --min-instances=0 --max-instances=1 \
  --allow-unauthenticated --quiet
```

**CPU throttling (stopgap, 2026-12-15):** `brewdeck-api-prod`, `-staging` and `-dev` run with
`--no-cpu-throttling`. Before PR #434 the API sent email on a background thread after the response,
and Cloud Run's throttled CPU broke the SMTP TLS handshake (`Could not convert socket to TLS`).
Once #434 is deployed everywhere, go back to request-based billing with
`gcloud run services update <service> --cpu-throttling`. Deploys keep whichever setting is active.

## 5. Release

1. Merge the release PR `develop → master` and check staging.
2. GitHub → Releases → **Draft a new release**: new tag `vX.Y.Z` on `master`, notes, **Publish**.
3. Approve the `production` deployment in the workflow run (**Deploy to production**).
4. The workflow checks the tag is SemVer and on `master`, deploys the API (candidate, `/health`,
   traffic), then the web (candidate, `/login`, `/privacy`, `/api` proxy, traffic).

**Roll back:** Actions → Deploy to production → Run workflow, "Use workflow from" = the previous
tag. Migrations are forward-only, so an older API may fail to start after a schema change; see
staging's "Rollback" section.

## 6. Domain

Apex `brewdeck.com.mx` and `www` (ADR-026):

1. Domain mapping for the apex to `brewdeck-web-prod` (REST API, as in staging §15.2). Google
   answers with **A and AAAA records**.
2. In Cloudflare, add those A and AAAA records for `@`, **DNS only**.
3. `www`: a **proxied** `AAAA www → 100::` record and a Redirect Rule "`www.brewdeck.com.mx/*` →
   `https://brewdeck.com.mx/${1}`, 301, keep query string". Google never sees `www`.
4. Wait for the certificate (staging needed about 51 minutes), then check
   `https://brewdeck.com.mx/login`.

Done 2026-12-15: certificate active, `www` answers 301 to the apex.

## 7. Feature flags in production

Flags read their `prod` rows: everything off, including `auth-registration` (closed launch). Turn
`auth-turnstile` on after the first deploy (same SQL as staging, environment `prod`). The owner's
account is created by turning `auth-registration` on, signing up, and turning it off again.

Go-live checklist: [ADR-026](../decisions/ADR-026-production-environment.md#go-live-checklist-opening-registration).
