# JARVIS secure API backend

This Cloudflare Worker keeps the AI provider credential off the Android device. The `/chat` endpoint forwards conversations to OpenAI using a server-side secret. `/search` returns DuckDuckGo Instant Answer results. Requests use HTTPS and are rate-limited per client IP (20 requests per minute).

## Deploy

1. Install Node.js and Wrangler on a computer or a cloud development environment, then sign in with `npx wrangler login` from this directory.
2. Add the provider key as a Cloudflare secret; never add it to Git or the app:

   ```sh
   npx wrangler secret put OPENAI_API_KEY
   ```

3. Optionally set a model: `npx wrangler secret` is for secrets; set `OPENAI_MODEL` as a Worker variable in the Cloudflare dashboard (default `gpt-4o-mini`).
4. Deploy with `npx wrangler deploy`.
5. In JARVIS, tap the gear and save the deployed HTTPS Worker URL (for example `https://jarvis-assistant-api.<account>.workers.dev`).

Without a deployed backend URL, phone commands, local history, and speech still work; AI and web search need the backend. The default search provider is DuckDuckGo Instant Answer API, which may return no results for queries without an instant answer. The Worker has no account identity system; its IP rate limit controls basic abuse but is not a substitute for per-user authentication for a public production service.
