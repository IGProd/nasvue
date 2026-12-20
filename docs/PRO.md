# Free and Pro

Nasvue on Google Play is free, with one paid upgrade: Nasvue Pro, a one-time purchase that lasts for life. There is
no subscription and, since 0.4.1, no ads on either plan.

## Free and Pro

The free plan has to be useful on its own. Anything that keeps a NAS safe, or gets its owner out of trouble, stays
free.

Free:

- One NAS. The demo NAS does not count, so someone who tried the demo first can still add their own NAS for free.
- Home: live CPU, memory and network, storage health, notifications.
- Files: browse, upload, download, share links, copy and move, search, folder size, ZIP and extract.
- Packages: install, update, start and stop. DSM updates.
- Security Advisor results and scan, the Auto Block list and "Unblock", the locked accounts and "Unlock".
- Users and shared folders: list, create, edit, delete. Snapshots, encrypted folders, password rules, sign-in
  settings.
- Tasks: list and "Run now". Logs: read.
- The SSH terminal, the text editor (open, colours, search), the tablet layout and text sizes.

Pro (on the free plan, a tap opens the Pro page; in a sheet, the action shows a crown first, see `ProGate`):

- A second saved NAS, and switching between saved NAS.
- Docker beyond start and stop: delete containers and images, projects, log filters, image updates and imports,
  container settings.
- Share permissions and quotas of users and groups.
- Log search and log export (CSV).
- Task Scheduler: new tasks and changes.
- The firewall editor, the Auto Block rule and allow list, account protection rules.
- Certificates: Let's Encrypt, renew, default, delete, which service uses which certificate.
- Phone alerts, the power schedule, Wake-on-LAN, the Quick Settings tile, the home-screen widget, health reports.
- Saving in the text editor.

## Free trial

Every Pro feature works for 7 days after the install. Google Play gives free trials to subscriptions only, so the app
keeps the trial itself (`core/pro`, `TRIAL_DAYS`): it counts from the install time Android records, so clearing the
app's data does not restart it. A clock set back before the install ends it.

## Billing

`core/pro` (`ProStore`) uses Google Play Billing with one one-time product, `nasdeck_pro_lifetime`. The purchase
belongs to the Google Play account that paid, and Play restores it on any phone signed in to that account. The app
keeps the purchase as Play signed it and checks that signature at each start.

## Debug and release builds

Debug builds open every Pro feature, so they can be tested on a phone.

Release builds check two things before Pro unlocks: the APK must be signed with the publisher's key, and each
purchase must carry Google Play's signature. These checks need two values from the publisher, kept in
`~/.gradle/gradle.properties` on the build machine and never in the repository:

```properties
nasdeck.playLicenseKey=MIIBIjANBgkq...
nasdeck.signingSha256=AB:CD:EF:...
```

- `playLicenseKey`: Play Console > Monetize with Play > Monetization setup > Licensing, the Base64 RSA public key.
- `signingSha256`: Play Console > Test and release > App integrity > App signing, the SHA-256 fingerprint of the app
  signing key.

`bundleRelease` and `assembleRelease` stop when one of them is missing, so a release never ships without its checks.
Other release tasks (lint, tests) only print a warning.

These checks raise the bar against cracked copies; a patched APK can still skip them. Nasvue has no server, so
purchases are not verified by one.
