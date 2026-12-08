import { defineCloudflareConfig } from '@opennextjs/cloudflare';

// Cloudflare Workers POC: defaults only (no incremental cache; BrewDeck pages are dynamic).
export default defineCloudflareConfig();
