This is a [Next.js](https://nextjs.org) project bootstrapped with [`create-next-app`](https://nextjs.org/docs/app/api-reference/cli/create-next-app).

This project uses **pnpm** (pinned via the `packageManager` field in `package.json`). Enable it with `corepack enable` if you don't have pnpm installed.

## Getting Started

Install dependencies, then run the development server:

```bash
pnpm install
pnpm dev
```

Open [http://localhost:3000](http://localhost:3000) with your browser to see the result.

You can start editing the page by modifying `app/page.tsx`. The page auto-updates as you edit the file.

This project uses [`next/font`](https://nextjs.org/docs/app/building-your-application/optimizing/fonts) to automatically optimize and load [Geist](https://vercel.com/font), a new font family for Vercel.

## Learn More

To learn more about Next.js, take a look at the following resources:

- [Next.js Documentation](https://nextjs.org/docs) - learn about Next.js features and API.
- [Learn Next.js](https://nextjs.org/learn) - an interactive Next.js tutorial.

You can check out [the Next.js GitHub repository](https://github.com/vercel/next.js) - your feedback and contributions are welcome!

## Deploy

Staging runs on Google Cloud Run at https://staging.brewdeck.com.mx, deployed by
`.github/workflows/deploy-web-staging.yml` from `brewdeck-web/Dockerfile`. See
[ADR-024](../docs/decisions/ADR-024-web-on-cloud-run-and-domain.md) and the
[staging runbook](../docs/development/staging-deployment.md), section 15.
