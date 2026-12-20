# Nasvue privacy policy

Last updated: December 13, 2026

This policy explains what data the Nasvue Android app ("Nasvue", "the app") handles, where it goes and the choices
you have. Nasvue is made by IGProd ([igprod.net](https://igprod.net)). For any privacy question or request, write to
[nasvue@igprod.net](mailto:nasvue@igprod.net) or use the [contact form](https://igprod.net/contact).

## In short

- Nasvue talks to your NAS directly. Your NAS address, DSM account and password go only to your NAS, and they stay on your phone, encrypted.
- IGProd runs no server for the app, and the app sends nothing to IGProd.
- The app has no ads, no analytics and no crash-reporting service. Purchases and updates go through Google Play.

## Your NAS sign-in

When you add a NAS, the app keeps on your phone its address and port, your DSM account name, your password and the
device token DSM gives for two-step verification. The password and the token are encrypted with a key in your phone's
Android Keystore, and that key never leaves the phone. Android backups and transfers to a new phone leave this sign-in
out. The app sends these details only to your NAS, at the address you gave, to sign in. If you trust a self-signed
certificate, the app keeps its fingerprint so it can recognize your NAS next time.

## Your NAS data

What the app shows (storage, files, packages, containers, logs, users, settings and notifications) is read from your
NAS when you open a screen, and each change you make is sent to your NAS. Files you download are saved on your phone;
files you upload go from your phone to your NAS. None of it goes to IGProd.

On your phone, the app also keeps your settings, a history of the actions you took in it (the Activity screen) and the
last values shown by the widget and the Quick Settings tile. For apps Nasvue has no screen for, it opens DSM's own
page from your NAS in a window inside the app.

## Finding your NAS

"Find my NAS" looks for NAS devices on the network your phone is connected to. This search stays on your local
network.

## Photo backup (Nasvue Pro)

Photo backup is off until you turn it on. Then the app reads the photos of your phone's camera folder, and its videos
if you choose, and copies the new ones to the folder you pick on your NAS, about every 6 hours and when you ask. They go
straight from your phone to your NAS, over your own connection to it; none of them goes to IGProd or anyone else. The
app keeps on your phone only which photos it has already copied. Turning Photo backup off stops it; what is on your NAS
stays there.

## Phone alerts (Nasvue Pro)

When you turn on Phone alerts, your phone reads your NAS about every 15 minutes and shows new DSM notifications and
storage problems as phone notifications. Only your phone and your NAS take part.

## Crash reports

The app sends no crash reports. If you allowed your phone to share usage and diagnostics data with Google, Android
may send crash information to Google Play, which shows us crash summaries in Google Play Console. You choose this in
your phone's settings, not in the app.

## Earlier versions

Versions before 0.4.1 had ads on the free plan (Google AdMob), sent crash reports to Firebase Crashlytics (Google)
and offered Instant alerts (Nasvue Pro), which passed DSM's notification text through a small relay IGProd ran on
Cloudflare Workers. Version 0.4.1 removed all three. If you had turned Instant alerts on, the app removes their webhook
from your NAS the next time it reaches it.

## Purchases

Nasvue Pro is a one-time purchase through Google Play. Google handles the payment, and IGProd never sees your card
details. The app keeps the purchase on your phone to unlock Pro and checks it with Google Play. When a newer version
of Nasvue is on Google Play, the app asks Google Play to install it. Google Play's billing library, which Google
provides for in-app purchases, sends Google technical logs about its own work; Google handles them under its own
privacy policy, and they hold nothing from your NAS.

## What you share

Health reports and log exports are made on your phone and go only where you send them with Android's share
menu.

## Permissions

- Internet and network state: to reach your NAS.
- Local network: to find and reach a NAS on your network.
- Notifications: transfers and Phone alerts.
- Foreground service and wake lock: so uploads and downloads go on while you use other apps.
- Photos and videos: Photo backup only, asked when you turn it on.
- Google Play billing: Nasvue Pro.

## Keeping and deleting data

What the app keeps is on your phone. Removing a NAS from the app deletes its sign-in, and uninstalling the app
deletes the rest. IGProd keeps nothing about you, so there is nothing to delete on our side; for any question, write
to [nasvue@igprod.net](mailto:nasvue@igprod.net).

## Children

Nasvue is made for people who run a NAS. It is not directed at children under 13.

## Security

Nasvue connects to your NAS over HTTPS unless you turn it off, checks the NAS certificate, and asks you before it
trusts a self-signed one. Your sign-in is encrypted on your phone, as described above.

## Changes to this policy

When the app changes what it does with data, we update this page and the date at the top.

Nasvue is an independent app. It is not made, sponsored or endorsed by Synology Inc. Synology and DSM are
trademarks of Synology Inc.
