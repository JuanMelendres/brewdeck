# syntax=docker/dockerfile:1
# BrewDeck web image for Cloud Run (POC, see docs/product/spikes/cloudflare-amplify-hosting-spike.md).
# next.config.ts rewrites() is evaluated at build time, so the API origin is a build argument.
#
#   docker build --platform linux/amd64 \
#     --build-arg API_PROXY_TARGET=https://<api-host> -t brewdeck-web brewdeck-web
#   docker run --rm -p 8080:8080 brewdeck-web

FROM node:24-slim AS build
WORKDIR /app
RUN corepack enable

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN --mount=type=cache,target=/root/.local/share/pnpm/store \
    pnpm install --frozen-lockfile

COPY . .
ARG API_PROXY_TARGET
ENV API_PROXY_TARGET=${API_PROXY_TARGET} \
    NEXT_OUTPUT=standalone \
    NEXT_TELEMETRY_DISABLED=1
RUN test -n "$API_PROXY_TARGET" && pnpm build

FROM node:24-slim
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    HOSTNAME=0.0.0.0 \
    PORT=8080

COPY --from=build --chown=node:node /app/.next/standalone ./
COPY --from=build --chown=node:node /app/.next/static ./.next/static
COPY --from=build --chown=node:node /app/public ./public

USER node
EXPOSE 8080
CMD ["node", "server.js"]
