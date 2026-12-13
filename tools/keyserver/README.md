# Utho voice key server

A Cloudflare Worker that holds the Gemini and Sarvam keys, so they are never inside the app. Used only by
the DEV voice test (You > Testing & diagnostics > Voice engines). Off until you add accounts.

1. `npm i -g wrangler` and `wrangler login`
2. In this folder: `wrangler init --from-dash` is not needed; create `wrangler.toml`:

       name = "utho-voice"
       main = "worker.js"
       compatibility_date = "2026-12-01"

3. `wrangler secret put APP_TOKEN`, `wrangler secret put GEMINI_API_KEY`, `wrangler secret put SARVAM_API_KEY`
4. `wrangler deploy` prints the address (https://utho-voice.<you>.workers.dev).
5. In the app, type that address and the same APP_TOKEN in Voice engines.
