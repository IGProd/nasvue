# Nasvue push relay

Nasvue 0.3 and 0.4.0 had Instant alerts (Settings > Phone alerts > Instant alerts, Pro), which went through this
Cloudflare Worker. Version 0.4.1 removed the feature, so the current app no longer uses the relay. The code stays
here for anyone who wants to bring the feature back in their own build. It keeps no data:

1. The phone sends its Firebase installation ID (FID) to `POST /register`. Since firebase-messaging 25.1, FCM finds
   a phone by its FID; registration tokens are deprecated. The relay answers 202 and sends the phone its address,
   `<relay>/push/<fid>.<HMAC>`, through FCM. Only the phone with that FID receives it, so nobody can make an address
   for another phone.
2. The app adds that address to DSM as a custom webhook (Control Panel > Notification > Webhooks, POST, JSON
   `{"text": "@@TEXT@@"}`, DSM's default rules for critical events) and has DSM send a test.
3. On each notification DSM posts to the address. The relay checks the HMAC (`PUSH_SECRET`) and sends the text
   to the phone as an FCM data message (`fid` target, high priority). The app shows it on the "NAS problems" channel.

If the address answers 410, FCM no longer knows the FID: the app was removed or unregistered, or the phone has a new
FID. The app moved the webhook to the new address by itself (`NasPushService.onRegistered`).

The relay never logs an FID or a text. FCM's `AndroidConfigV2` (the `android_v2` field) is a preview as of
December 2026, so the relay uses the stable `android.priority: "HIGH"`. Move to `android_v2` when it is GA.

## Test

```bash
node --test
```

The test runs on Node 24 with no packages. It uses its own RSA key and a fake `fetch`.

## Deploy your own

You need a Firebase project for your build of the app and a Cloudflare account. Replace `<project>` and
`<account>` with your own.

1. Turn on the FCM API and make a service account that can only send messages:

   ```bash
   gcloud services enable fcm.googleapis.com --project <project>
   gcloud iam service-accounts create nasvue-push --project <project> --display-name "Nasvue push relay"
   gcloud projects add-iam-policy-binding <project> --member "serviceAccount:nasvue-push@<project>.iam.gserviceaccount.com" --role roles/firebasecloudmessaging.admin
   gcloud iam service-accounts keys create push-key.json --iam-account nasvue-push@<project>.iam.gserviceaccount.com
   ```

   Keep `push-key.json` out of the repository.

2. Sign in to Cloudflare and store the two secrets:

   ```bash
   cd web/push-worker
   npx wrangler login
   openssl rand -base64 48 | npx wrangler secret put PUSH_SECRET
   npx wrangler secret put FCM_SERVICE_ACCOUNT < push-key.json
   ```

3. Deploy. Wrangler prints the relay's address, `https://nasdeck-push.<account>.workers.dev`:

   ```bash
   npx wrangler deploy
   ```

The app side (the Instant alerts switch, `NasPush`, Firebase Cloud Messaging) was removed in 0.4.1. To use the
relay you have to add it back to your build, with your own `app/google-services.json`.

A new `PUSH_SECRET` voids every address. Each phone then needs Instant alerts turned off and on again.
