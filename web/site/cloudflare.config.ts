// Nasvue's website: an assets-only Worker (web/site/public/, built by web/site/build.py), deployed with `cf deploy public`.
// Static asset requests are free and do not count against the Workers request limits.
import { defineConfig } from "cf/config";

export default defineConfig({
  worker: {
    name: "nasdeck-site",
    compatibilityDate: "2026-12-01",
    assets: { htmlHandling: "auto-trailing-slash", notFoundHandling: "404-page" },
    // nasdeck.igprod.net, the address before the rename (7 Dec 2026), keeps serving the site: links already given
    // (Play Console's privacy policy URL) still work.
    domains: ["nasvue.igprod.net", "nasdeck.igprod.net"],
    workersDev: false,
  },
});
