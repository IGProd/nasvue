# Web pieces

These are the two Cloudflare Workers that went with Nasvue. Neither is needed to build or use the Android app. They
are kept here for anyone who wants to run their own copy, under the same license as the rest of the repository
(Apache 2.0 with the Commons Clause: you can use and change them, but not sell them).

| Folder | What it is |
|---|---|
| [`site/`](site/) | The app's website: a landing page, the privacy policy and the changelog. `build.py` writes static files into `site/public/`, which deploy as an assets-only Worker (`cloudflare.config.ts`). |
| [`push-worker/`](push-worker/) | The relay behind Instant alerts in Nasvue 0.3 and 0.4.0. Version 0.4.1 removed the feature, so the current app does not use it. Its README explains how it worked and how to deploy your own. |

Before you deploy either one, change the names and domains in `site/cloudflare.config.ts` and
`push-worker/wrangler.toml` to your own. The site's text names IGProd and Nasvue's Google Play listing; replace them
too if you publish the site yourself.
