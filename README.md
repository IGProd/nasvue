# Nasvue

Nasvue is an Android app for people who run a Synology NAS. It shows how your NAS is doing and lets you manage it
from your phone: storage, files, photos, Docker, packages, users, security and more.

The app talks to your NAS directly. There is no Nasvue server in between, and since version 0.4.1 the app has no ads,
no analytics and no crash reporting. The code is public so you can check that for yourself.

[Get Nasvue on Google Play](https://play.google.com/store/apps/details?id=com.igprod.nasdeck)

> Nasvue is an independent app. It is not made, sponsored or endorsed by Synology Inc.

<p align="center">
  <img src="docs/screenshots/home.jpg" width="24%" alt="Home: health, CPU, memory, storage and network at a glance">
  <img src="docs/screenshots/storage.jpg" width="24%" alt="Storage health: pools, volumes and drives">
  <img src="docs/screenshots/photos.jpg" width="24%" alt="Photos: timeline, albums and people">
  <img src="docs/screenshots/modules.jpg" width="24%" alt="Modules: every tool in one list">
</p>
<p align="center">
  <img src="docs/screenshots/antivirus.jpg" width="24%" alt="Antivirus scan and quarantine">
  <img src="docs/screenshots/welcome.jpg" width="24%" alt="Welcome screen">
  <img src="docs/screenshots/home-dark.jpg" width="24%" alt="Home in the dark theme">
</p>

The screenshots show the app's demo NAS, which runs on sample data. You can open it from the welcome screen without
owning a NAS.

## What it does

- **Home**: health, CPU, memory, temperature, storage and network traffic, updated live.
- **Storage**: pools, volumes, drives with their SMART status, shared folders, snapshots and encrypted folders.
- **Files**: browse, upload, download, share links, search, copy and move, ZIP and extract, and a text editor.
- **Photos**: your Synology Photos timeline, albums and people in the app's own gallery, plus photo backup from the
  phone.
- **Docker**: containers, images, projects and their logs.
- **Packages and updates**: install, update, start and stop packages; download and install DSM updates.
- **Security**: Security Advisor, firewall, Auto Block, account protection, certificates, sign-in settings and the
  antivirus.
- **Users and groups**: accounts, permissions, quotas and password rules.
- **Tasks and logs**: Task Scheduler, log search and CSV export.
- **Terminal**: SSH to the NAS, with host-key checks.
- **On the phone**: alerts about every 15 minutes, a home-screen widget, a Quick Settings tile and Wake-on-LAN.

Some features are part of Nasvue Pro, a one-time purchase on Google Play with a 7-day free trial.
[docs/PRO.md](docs/PRO.md) lists which ones.

## Privacy and security

- Your DSM password goes only to your NAS. On the phone it is stored encrypted, with a key kept in the Android
  Keystore.
- HTTPS is on by default. A self-signed certificate is shown to you, with its fingerprint, before the app trusts it,
  and after that the app accepts that certificate and no other.
- The app connects to your NAS, to your DNS resolver, and to Google Play for purchases and updates. Google Play's
  billing library also sends Google its own diagnostics. Nothing else.

We wrote a security self-assessment of version 0.4.2:
[PDF](docs/security/nasvue-0.4.2-security-self-assessment.pdf) and [HTML](docs/security/self-assessment-0.4.2.html).
It lists 31 checks and how each one was done: 28 passed, none failed, and 3 were not tested. Two problems found in
0.4.1 are fixed in 0.4.2 and checked on a phone. It is the developer's own review, not an independent audit.

The privacy policy is in [PRIVACY.md](PRIVACY.md).

## Building

You need JDK 21 and the Android SDK with platform `android-37.2` and build-tools `36.0.0`. The Gradle wrapper
downloads Gradle itself.

```bash
./gradlew :app:assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. Debug builds open every Pro feature, so you can try everything.

Unit tests and lint:

```bash
./gradlew testDebugUnitTest :app:lintDebug
```

Pictures of the screens, drawn with sample data and no device (Roborazzi), are made with `-Pscreenshots`. The
commands are listed at the top of [web/site/graphics.py](web/site/graphics.py).

A release build checks the APK's signature and Google Play's purchase signatures before it unlocks Pro. It needs the
publisher's values, which are not in the repository; [docs/PRO.md](docs/PRO.md) explains them.

The code still uses the project's first working name: Kotlin packages are `com.igprod.solaris`, and the application ID
is `com.igprod.nasdeck`, from the app's name before it became Nasvue.

## Project layout

| Path | What is there |
|---|---|
| `app/` | The application: navigation, the side menu and the bottom bar, in-app updates. |
| `core/dsm/` | The DSM web API client: sign-in, two-step verification, certificate trust, every API the screens call, and the demo NAS. |
| `core/model/` | Plain data classes for what the NAS reports. |
| `core/designsystem/` | Theme, colours, fonts and shared Compose components. |
| `core/pro/` | Google Play Billing, the free trial and the Pro gates. |
| `feature/*/` | One module per area: home, onboarding, modules, storage, monitor, services, protection, settings, terminal, photos. |
| `build-logic/` | Gradle convention plugins shared by the modules. |
| `tools/security/mock_dsm.py` | The stand-in DSM server used for the security tests. |
| `web/` | The old website and push relay, both Cloudflare Workers, kept for reference. See [web/README.md](web/README.md). |

## License

Nasvue is released under the Apache License 2.0 with the Commons Clause ([LICENSE](LICENSE)).

You can use Nasvue for whatever you need: change the code, build your own version, and run it at home, at work or in
a local project. You can share the code and your changes with others for free, as long as you include the
[LICENSE](LICENSE) file.

You can't sell it. That covers selling Nasvue or your build of it, and charging for a product or service whose value
comes mainly from Nasvue, paid hosting or support included. If you want to sell something built on Nasvue, write to
[nasvue@igprod.net](mailto:nasvue@igprod.net).

This applies to everything in the repository, including the `web/` folder.

The Inter font is under the SIL Open Font License ([docs/licenses/Inter-OFL.txt](docs/licenses/Inter-OFL.txt)). The
libraries the app uses keep their own licenses.

## Trademarks

Synology, DSM, DiskStation, Synology Photos, File Station and Container Manager are trademarks of Synology Inc.
Android and Google Play are trademarks of Google LLC. Nasvue uses these names only to say what it works with. It is
not affiliated with Synology Inc. or Google LLC.
