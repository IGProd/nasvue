#!/usr/bin/env python3
"""Builds Nasvue's website (https://nasvue.igprod.net) into web/site/public/, then `cf deploy` serves it.

    uv run --with pillow --with fonttools --with brotli python web/site/build.py [--pictures DIR]
    cd web/site && cf deploy public            # an assets-only Worker (cloudflare.config.ts: name, domain)

Pages: the landing page (src/home.html), the privacy policy (src/privacy.html) and the changelog (changelog.json: add each version given to Google Play there, then build and deploy).
The phone pictures are the app drawn with sample data, as for the Play screenshots (graphics.py tells
which picture test draws each one; --pictures adds a folder such as CI's layout-pictures artifact). Images are
WebP; the favicon, the touch icon and the sharing picture stay PNG/JPEG, as browsers and social sites need.
"""

import argparse
import datetime
import html
import json
import re
import shutil
import sys
from pathlib import Path

from PIL import Image

SITE = Path(__file__).resolve().parent
ROOT = SITE.parents[1]
PUBLIC = SITE / "public"
ASSETS = PUBLIC / "assets"
import graphics  # noqa: E402  (the phone frame, next to this file)

DOMAIN = "https://nasvue.igprod.net"
PLAY = "https://play.google.com/store/apps/details?id=com.igprod.nasdeck"
ICONS = ROOT / "core/designsystem/src/main/res/drawable-nodpi"
FONTS = {
    "inter-regular": "inter_regular", "inter-medium": "inter_medium", "inter-semibold": "inter_semibold",
    "inter-display-bold": "inter_display_bold", "inter-display-extrabold": "inter_display_extrabold",
}
ART_ICONS = ["storage", "files", "photos", "docker", "packages", "security", "tasks", "network", "bell", "crown"]
HERO = ["store-home-dark", "store-home"]  # back, front
SHOTS = [
    ("page-storage", "Storage health", "Pools, volumes and drives"),
    ("photos-timeline-dark", "Photos", "Timeline, albums and people"),
    ("phone-modules", "Every tool", "One list for all of DSM"),
    ("page-pro-trial", "Pro, free for 7 days", "Then one purchase, for life"),
]
PHONE_RATIO = 2673 / 1233  # the phone the pictures are drawn for (411 x 891 dp)

PLAY_BUTTON = (
    f'<a class="btn btn-play" href="{PLAY}"><svg viewBox="0 0 24 24" aria-hidden="true">'
    '<path d="M7 4.5v15l12-7.5z" fill="currentColor"/></svg>Get it on Google Play</a>'
)


def page(path, title, description, body, home=False):
    """One page in the site's layout. [path] is its address, such as "/privacy/"."""
    header = f"""<header class="top on-dark"><div class="wrap">
  <a class="brand" href="/"><img src="/assets/icon-96.webp" alt="" width="36" height="36">Nasvue</a>
  <nav class="nav"><a href="/#features">Features</a><a href="/#pro">Pro</a><a href="/changelog/">Changelog</a><a href="/privacy/">Privacy</a></nav>
  {PLAY_BUTTON.replace('class="btn btn-play"', 'class="btn btn-play btn-small"')}
</div></header>"""
    data = ""
    if home:
        data = '<script type="application/ld+json">' + json.dumps({
            "@context": "https://schema.org", "@type": "SoftwareApplication", "name": "Nasvue",
            "operatingSystem": "Android", "applicationCategory": "UtilitiesApplication",
            "description": description, "url": DOMAIN + "/", "downloadUrl": PLAY,
            "publisher": {"@type": "Organization", "name": "IGProd", "url": "https://igprod.net"},
            "offers": {"@type": "Offer", "price": "0", "priceCurrency": "USD"},
        }) + "</script>"
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(title)}</title>
<meta name="description" content="{html.escape(description)}">
<link rel="canonical" href="{DOMAIN}{path}">
<meta name="theme-color" content="#0b0f1e">
<link rel="icon" href="/favicon.png" type="image/png">
<link rel="apple-touch-icon" href="/apple-touch-icon.png">
<link rel="stylesheet" href="/assets/style.css">
<link rel="preload" href="/assets/fonts/inter-regular.woff2" as="font" type="font/woff2" crossorigin>
<meta property="og:type" content="website">
<meta property="og:site_name" content="Nasvue">
<meta property="og:title" content="{html.escape(title)}">
<meta property="og:description" content="{html.escape(description)}">
<meta property="og:url" content="{DOMAIN}{path}">
<meta property="og:image" content="{DOMAIN}/assets/og.jpg">
<meta name="twitter:card" content="summary_large_image">
{data}
</head>
<body class="{'' if home else 'page'}">
<a class="skip" href="#main">Skip to content</a>
{header}
<main id="main">
{body}
</main>
<footer><div class="wrap">
  <span>© {datetime.date.today().year} IGProd · <a href="mailto:nasvue@igprod.net">nasvue@igprod.net</a></span>
  <nav><a href="/changelog/">Changelog</a><a href="/privacy/">Privacy policy</a><a href="https://igprod.net">IGProd</a></nav>
  <p class="legal">Nasvue is an independent app. It is not made, sponsored or endorsed by Synology Inc. Synology and DSM are trademarks of Synology Inc.</p>
</div></footer>
</body>
</html>
"""


def phone_image(name, extra):
    """The picture in the phone of the Play screenshots, 600 px wide, as WebP with transparency."""
    picture = graphics.find(name, extra)
    picture = picture.crop((0, 0, picture.width, min(picture.height, round(picture.width * PHONE_RATIO))))
    device, _ = graphics.phone(picture, 574)
    device = device.resize((600, round(device.height * 600 / device.width)), Image.LANCZOS)
    out = ASSETS / "phones" / f"{name}.webp"
    device.save(out, quality=86, method=6)
    return device.size


def images(extra):
    (ASSETS / "phones").mkdir(parents=True, exist_ok=True)
    (ASSETS / "icons").mkdir(parents=True, exist_ok=True)
    sizes = {name: phone_image(name, extra) for name in [*HERO, *(s[0] for s in SHOTS)]}
    for name in ART_ICONS:
        art = Image.open(ICONS / f"sol_ic_{name}.webp").convert("RGBA")
        art.thumbnail((128, 128) if name == "crown" else (104, 104), Image.LANCZOS)
        art.save(ASSETS / "icons" / f"{name}.webp", quality=90, method=6)
    launcher = Image.open(graphics.LAUNCHER).convert("RGB")
    launcher.resize((96, 96), Image.LANCZOS).save(ASSETS / "icon-96.webp", quality=90, method=6)
    launcher.resize((64, 64), Image.LANCZOS).save(PUBLIC / "favicon.png", optimize=True)
    launcher.resize((180, 180), Image.LANCZOS).save(PUBLIC / "apple-touch-icon.png", optimize=True)
    share = graphics.backdrop((1200, 630), graphics.DARK)
    feature = graphics.feature_graphic(graphics.find("store-home-dark", extra)).resize((1200, 586), Image.LANCZOS)
    share.paste(feature, (0, 22))
    share.save(ASSETS / "og.jpg", quality=88)
    return sizes


def fonts():
    from fontTools.ttLib import TTFont

    (ASSETS / "fonts").mkdir(parents=True, exist_ok=True)
    for out, source in FONTS.items():
        font = TTFont(graphics.FONTS / f"{source}.ttf")
        font.flavor = "woff2"
        font.save(ASSETS / "fonts" / f"{out}.woff2")


def home(sizes):
    def img(name, cls, alt):
        w, h = sizes[name]
        return f'<img class="{cls}" src="/assets/phones/{name}.webp" alt="{alt}" width="{w}" height="{h}" loading="{"eager" if cls else "lazy"}">'

    hero = "\n      ".join([img(HERO[0], "back", ""), img(HERO[1], "front", "")])
    shots = "\n      ".join(
        f'<div class="shot"><figure>{img(name, "", html.escape(title))}<figcaption><strong>{html.escape(title)}</strong>'
        f"<span>{html.escape(line)}</span></figcaption></figure></div>"
        for name, title, line in SHOTS
    )
    body = (SITE / "src/home.html").read_text(encoding="utf-8")
    body = body.replace("{{HERO}}", hero).replace("{{SHOTS}}", shots).replace("{{PLAY_BUTTON}}", PLAY_BUTTON)
    return page(
        "/", "Nasvue: your Synology NAS on your phone",
        "Nasvue manages your Synology NAS from your Android phone or tablet: live health, storage, files, photos, "
        "Docker, packages, users, security and alerts. Pro free for 7 days, then one purchase.",
        body, home=True,
    )


def slug(text):
    return re.sub(r"[^a-z0-9]+", "-", html.unescape(text).lower()).strip("-")


def privacy():
    text = (SITE / "src/privacy.html").read_text(encoding="utf-8")
    text = re.sub(r"^\s*<!--.*?-->\s*", "", text, flags=re.S)
    text = re.sub(r"<h2>(.*?)</h2>", lambda m: f'<h2 id="{slug(m.group(1))}">{m.group(1)}</h2>', text)
    body = f'<article class="doc"><h1>Nasvue Privacy Policy</h1>\n{text}</article>'
    return page("/privacy/", "Nasvue Privacy Policy",
                "What the Nasvue Android app does with your data: your NAS sign-in stays on your phone, crash "
                "reports, ads, purchases and instant alerts.", body)


def changelog():
    versions = json.loads((SITE / "changelog.json").read_text(encoding="utf-8"))["versions"]
    items = []
    for v in versions:
        day = datetime.date.fromisoformat(v["date"])
        notes = "".join(f"<li>{html.escape(n)}</li>" for n in v["notes"])
        items.append(
            f'<article class="release" id="v{v["version"]}"><header><h2>Version {html.escape(v["version"])}</h2>'
            f'<time datetime="{day.isoformat()}">{day.strftime("%B")} {day.day}, {day.year}</time>'
            f'<span class="tag">{html.escape(v["track"])}</span></header><ul>{notes}</ul></article>'
        )
    body = ('<div class="doc"><h1>What\'s new in Nasvue</h1><p>Every version of the app, newest first.</p>'
            + "".join(items) + "</div>")
    return page("/changelog/", "Nasvue changelog", "Every version of Nasvue, the Android app for Synology NAS, "
                "and what changed in it.", body), versions[0]["date"]


def admob_publisher():
    """The owner's AdMob publisher id ("pub-…"), from nasdeck.admobAppId in ~/.gradle/gradle.properties (kept out of the
    repository with the other AdMob values); None on a machine without it."""
    properties = Path.home() / ".gradle/gradle.properties"
    if not properties.exists():
        return None
    for line in properties.read_text(encoding="utf-8").splitlines():
        found = re.match(r"\s*nasdeck\.admobAppId\s*=\s*ca-app-(pub-\d+)~", line)
        if found:
            return found.group(1)
    return None


def build(extra):
    if PUBLIC.exists():
        shutil.rmtree(PUBLIC)
    ASSETS.mkdir(parents=True)
    shutil.copy(SITE / "src/style.css", ASSETS / "style.css")
    fonts()
    sizes = images(extra)
    (PUBLIC / "index.html").write_text(home(sizes), encoding="utf-8")
    (PUBLIC / "privacy").mkdir()
    (PUBLIC / "privacy/index.html").write_text(privacy(), encoding="utf-8")
    (PUBLIC / "changelog").mkdir()
    text, latest = changelog()
    (PUBLIC / "changelog/index.html").write_text(text, encoding="utf-8")
    missing = '<div class="doc"><h1>Page not found</h1><p>This page does not exist. <a href="/">Go to Nasvue\'s home page</a>.</p></div>'
    (PUBLIC / "404.html").write_text(page("/404.html", "Page not found · Nasvue", "This page does not exist.", missing), encoding="utf-8")
    (PUBLIC / "robots.txt").write_text(f"User-agent: *\nAllow: /\n\nSitemap: {DOMAIN}/sitemap.xml\n", encoding="utf-8")
    # app-ads.txt (IAB): AdMob and ad buyers read it on the developer website to trust the app's ads. igprod.net has
    # the same line for the owner's other apps.
    publisher = admob_publisher()
    if publisher:
        (PUBLIC / "app-ads.txt").write_text(f"google.com, {publisher}, DIRECT, f08c47fec0942fa0\n", encoding="utf-8")
    else:
        print("app-ads.txt left out: no nasdeck.admobAppId in ~/.gradle/gradle.properties")
    urls = "".join(f"<url><loc>{DOMAIN}{p}</loc><lastmod>{latest}</lastmod></url>" for p in ("/", "/privacy/", "/changelog/"))
    (PUBLIC / "sitemap.xml").write_text(
        f'<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">{urls}</urlset>\n',
        encoding="utf-8")
    (PUBLIC / "_headers").write_text(
        "/*\n"
        "  X-Content-Type-Options: nosniff\n"
        "  Referrer-Policy: strict-origin-when-cross-origin\n"
        "  Permissions-Policy: camera=(), microphone=(), geolocation=()\n"
        "  Strict-Transport-Security: max-age=31536000\n"
        "  Content-Security-Policy: default-src 'self'; img-src 'self' data:; style-src 'self'; font-src 'self'; "
        "script-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'\n"
        "/assets/*\n"
        "  Cache-Control: public, max-age=604800\n",
        encoding="utf-8")
    (PUBLIC / "_redirects").write_text(
        "/privacy-policy /privacy/ 301\n/nasdeck-privacy-policy /privacy/ 301\n/changes /changelog/ 301\n", encoding="utf-8")
    total = sum(f.stat().st_size for f in PUBLIC.rglob("*") if f.is_file())
    print(f"built {sum(1 for f in PUBLIC.rglob('*') if f.is_file())} files, {total // 1024} KB, in {PUBLIC.relative_to(ROOT)}")


def main():
    parser = argparse.ArgumentParser(description="Build Nasvue's website into web/site/public/.")
    parser.add_argument("--pictures", help="another folder of app pictures, such as CI's layout-pictures artifact")
    build(parser.parse_args().pictures)


if __name__ == "__main__":
    main()
