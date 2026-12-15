# Environment Variables

Configuration is via environment variables with safe local defaults. **No secrets are committed** — commit `.env.example`, never `.env`.

## Backend

General settings live in the root `.env.example`; auth, mail, and hardening settings in `brewdeck-api/.env.example`. Defaults come from `application.yaml`, and `application-prod.yml` overrides where noted.

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `SPRING_PROFILES_ACTIVE` | `local` | Active Spring profile |
| `SERVER_PORT` | `8080` | HTTP port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | Comma-separated origins allowed to call `/api/**` from a browser. Only `Authorization` and `Content-Type` request headers are accepted; no credentials/cookies |
| `AI_ENABLED` | `false` (`true` in the `local` profile) | Toggles AI recipe suggestions/improve |
| `AI_PROVIDER` | `claude` (`ollama` in the `local` profile) | `ollama` = free local model (ADR-016), `claude` = paid API (ADR-006) |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Ollama server; keep it on a private network, never public |
| `OLLAMA_MODEL` | `qwen3:8b` | Model Ollama serves (see the local LLM spike) |
| `OLLAMA_TIMEOUT_SECONDS` | `90` | Read timeout per AI call; local models take 15–25 s |
| `ANTHROPIC_API_KEY` | *(blank)* | Anthropic key; required only when `AI_PROVIDER=claude` and `AI_ENABLED=true` |
| `BREWDECK_JWT_SECRET` | dev-only placeholder; **required in `staging`/`prod`** | HMAC key for access tokens (≥ 32 bytes). Startup fails if the dev placeholder is used under any profile other than `local` or `test` |
| `AUTH_TOKEN_TTL` | `PT15M` | Access-token lifetime (ISO-8601) |
| `AUTH_REFRESH_TTL` | `P7D` | Refresh-token lifetime (ISO-8601); also the refresh cookie's `Max-Age` |
| `AUTH_COOKIE_SECURE` | `true` (`false` in the `local` profile) | `Secure` flag of the `brewdeck_refresh` cookie ([ADR-013](../decisions/ADR-013-refresh-token-cookie.md)); only disable for plain-HTTP local development |
| `BREWDECK_MAIL_ENABLED` | `false` | `true` sends real emails over SMTP (`SPRING_MAIL_*` below); `false` only logs the links. **Must be `true` in `staging`/`prod`**: startup fails otherwise, because the logged links are live reset and verification tokens |
| `BREWDECK_MAIL_FRONTEND_BASE_URL` | `http://localhost:3000` | Base URL for links in emails |
| `BREWDECK_MAIL_FROM` | `BrewDeck <no-reply@brewdeck.local>` | Sender address (must be allowed by your provider) |
| `SPRING_MAIL_HOST` | *(unset)* | SMTP host; **required** when `BREWDECK_MAIL_ENABLED=true` (startup fails without it) |
| `SPRING_MAIL_PORT` | `25` | SMTP port (usually `587` with STARTTLS, `1025` for local Mailpit) |
| `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` | *(unset)* | SMTP credentials (secret: set in the environment, never commit) |
| `SPRING_MAIL_SMTP_AUTH` | `false` | `true` for any real provider |
| `TURNSTILE_SITE_KEY` | *(blank)* | Cloudflare Turnstile site key (public; served by `GET /api/auth/captcha`). Used only while the `auth-turnstile` flag is on (ADR-025) |
| `TURNSTILE_SECRET_KEY` | *(blank)* | Turnstile secret key (secret: Secret Manager in hosted environments). With the flag on and either key blank, the protected endpoints fail closed with 503 |
| `TURNSTILE_ALLOWED_HOSTNAMES` | *(blank)* | Comma-separated hostnames a token may come from (for example `dev.brewdeck.com.mx`); blank skips the check, as with Cloudflare's test keys locally |
| `SPRING_MAIL_SMTP_STARTTLS` | `false` | `true` for port 587 providers |
| `BREWDECK_ADMIN_EMAIL` | *(blank)* | Existing account with a verified email promoted to `ADMIN` at startup; unverified accounts are skipped with a warning ([ADR-009](../decisions/ADR-009-role-based-authorization.md)) |
| `RATE_LIMIT_ENABLED` | `true` | Auth endpoint rate limiting ([ADR-011](../decisions/ADR-011-in-memory-auth-rate-limiting.md)); keep on outside automated tests |
| `MANAGEMENT_SERVER_PORT` | `8081` | Port of the actuator (health, info, Prometheus metrics). Keep it different from `PORT`/`SERVER_PORT`: Cloud Run only routes the main port, which keeps `/actuator/prometheus` private. The public health check is `/health` on the main port ([ADR-023](../decisions/ADR-023-application-metrics.md)) |
| `OTLP_METRICS_ENABLED` | `false` | Push metrics over OTLP every `OTLP_METRICS_STEP` (Grafana Cloud on staging, [metrics.md](metrics.md#export-to-grafana-cloud)). When `true`, startup fails unless the two variables below are set |
| `OTLP_METRICS_URL` | *(blank)* | OTLP metrics endpoint, ending in `/v1/metrics`, e.g. `https://otlp-gateway-prod-us-east-0.grafana.net/otlp/v1/metrics` |
| `OTLP_METRICS_AUTHORIZATION` | *(blank)* | **Secret.** `Authorization` header value: `Basic ` + base64 of `instanceId:token`. From Secret Manager on staging (`brewdeck-otlp-authorization`); never in a file |
| `OTLP_METRICS_STEP` | `1m` | How often metrics are pushed |
| `BREWDECK_RETENTION_RUN_ONCE` | `false` | `true` only in the retention Cloud Run Job: run the purge once, then exit non-zero if anything failed ([ADR-021](../decisions/ADR-021-retention-purge.md)). Never set it on the service |
| `BREWDECK_LEGACY_TIMEZONE` | `UTC` | Zone that pre-V21 timestamps were written in; used **once** by migration V21 to convert them to `TIMESTAMPTZ`. Set `America/Mexico_City` for a CST developer DB, or local rows shift 6 h |
| `FORWARD_HEADERS_STRATEGY` | `none` | `native` only if a load balancer in front of the Next proxy overwrites `X-Forwarded-For`; per-IP rate limits then use the real client IP. Leave `none` when Next is exposed directly, otherwise clients could spoof their IP ([ADR-013](../decisions/ADR-013-refresh-token-cookie.md)) |
| `API_DOCS_ENABLED` | `false` in `prod` and `staging` | Serve `/v3/api-docs` and Swagger UI in production; enable only temporarily |

Database connection (from the README / Spring config; Docker Compose provides matching defaults):

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/brewdeck` | JDBC URL |
| `DB_USER` | `brewdeck` | Database user |
| `DB_PASSWORD` | `brewdeck` | Database password |

### Email providers

Any SMTP provider works; nothing is provider-specific in code. Examples:

| Provider | Host | Port | Auth / STARTTLS | Username / password |
|---|---|---|---|---|
| **Local (Mailpit, `docker compose up mailpit`)** | `localhost` | `1025` | `false` / `false` | none; open http://localhost:8025 to read mail |
| Gmail | `smtp.gmail.com` | `587` | `true` / `true` | your address / a Google **app password** (needs 2FA) |
| Resend | `smtp.resend.com` | `587` | `true` / `true` | `resend` / your API key (needs a verified domain for `BREWDECK_MAIL_FROM`) |

Emails are sent after the database transaction commits, on the request thread, before the response goes out. They are not sent on a background thread because Cloud Run throttles the CPU after the response, which broke the SMTP TLS handshake. A failing SMTP server never fails the request: failures are logged as `Failed to send ... email`. A slow one delays it by at most the `mail.smtp.*timeout` settings (5 s each).

### Hosted `staging` profile

`application-staging.yml` ([ADR-017](../decisions/ADR-017-staging-hosting.md)) requires `DB_URL`, `DB_USER`, `DB_PASSWORD` and `BREWDECK_JWT_SECRET` (no defaults) plus `BREWDECK_MAIL_ENABLED=true` with `SPRING_MAIL_*` (checked by `StartupSafetyCheck`), turns API docs off, and resolves feature flags to their `staging` rows. It also reads:

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `PORT` | *(unset)* | Port injected by container platforms such as Cloud Run; wins over `SERVER_PORT` |
| `DB_POOL_MAX_SIZE` | `5` | HikariCP maximum pool size. Minimum idle is `0`, so a serverless Postgres (Neon) can scale to zero |

For Neon, use the **direct** endpoint (no `-pooler` in the host) so Flyway works: `jdbc:postgresql://<host>/<db>?sslmode=require`.

## Docker Compose (`docker-compose.yml`)

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `POSTGRES_DB` | `brewdeck` | Database name |
| `POSTGRES_USER` | `brewdeck` | Database user |
| `POSTGRES_PASSWORD` | `brewdeck` | Database password |

The `mailpit` service (SMTP on `1025`, web UI on `8025`) catches local emails.

## Frontend (`brewdeck-web/.env.example`)

| Variable | Default | Purpose |
| -------- | ------- | ------- |
| `NEXT_PUBLIC_API_BASE_URL` | *(empty)* | Leave empty: the browser calls its own origin and Next proxies `/api/*` ([ADR-013](../decisions/ADR-013-refresh-token-cookie.md)). Another origin breaks the `SameSite=Strict` refresh cookie |
| `API_PROXY_TARGET` | `http://localhost:8080` | Where the Next **server** proxies `/api/*` (server-side only) |
| `ALLOW_INDEXING` | *(unset)* | `true` lets search engines index the site. Otherwise `robots.txt` disallows everything and every response carries `noindex, nofollow` (meta tag and `X-Robots-Tag`). Leave unset outside a public production site |

## Rules

- Keep `.env.example` files in sync with the code; never commit real secrets.
- CI never calls a model: the tests stub the AI adapters. Outside `local`, AI stays off by default (`AI_ENABLED=false`, and the `brew-recipe-ai-assistant` flag is off).

> `Assumption`: `DB_URL`/`DB_USER`/`DB_PASSWORD` are documented in the README but not present in the root `.env.example`; confirm the exact Spring property bindings if you change defaults.
