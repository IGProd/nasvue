/**
 * Nasvue push relay, a Cloudflare Worker that keeps nothing.
 *
 * 1. The phone sends its Firebase installation ID (FID, how Firebase Cloud Messaging finds a phone): POST /register
 *    {"fid": "..."}. The relay answers 202 and sends the phone its address, <relay>/push/<fid>.<signature>, through
 *    FCM to that FID. Only the phone with that FID gets it, so nobody can make an address for someone else's phone.
 * 2. The phone gives that address to DSM as a custom webhook (Control Panel > Notification > Webhooks).
 * 3. On each notification DSM posts {"text": "..."} to the address. The relay checks the signature
 *    (HMAC-SHA256 with PUSH_SECRET) and sends the text to the phone through FCM.
 *
 * Secrets: PUSH_SECRET and FCM_SERVICE_ACCOUNT (README.md). Binding: LIMITER (wrangler.toml).
 * FIDs and texts are never logged.
 */

import { base64url, dsmText, fromBase64url } from "./codec.js";

const encoder = new TextEncoder();
const decoder = new TextDecoder();
const MAX_BODY = 64 * 1024;
const MAX_FID = 256;
const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const OAUTH_URL = "https://oauth2.googleapis.com/token";
const PUSH_PATH = /^\/push\/([A-Za-z0-9_-]+)\.([A-Za-z0-9_-]+)$/;

export default {
  async fetch(request, env) {
    if (!env.PUSH_SECRET || !env.FCM_SERVICE_ACCOUNT) return text(503, "The relay is not set up");
    if (request.method !== "POST") return new Response("Use POST\n", { status: 405, headers: { Allow: "POST" } });
    const url = new URL(request.url);
    try {
      if (url.pathname === "/register") return await register(request, env, url.origin);
      const address = url.pathname.match(PUSH_PATH);
      if (address) return await push(request, env, address[1], address[2]);
      return text(404, "Not found");
    } catch {
      return text(502, "The relay could not reach Firebase");
    }
  },
};

/** Sends the phone its address through Firebase: the answer itself carries nothing. */
async function register(request, env, origin) {
  const body = parseJson(await readBody(request));
  const fid = typeof body?.fid === "string" ? body.fid.trim() : "";
  if (!fid || fid.length > MAX_FID) return text(400, "No installation ID");
  if (!(await allowed(env, `register:${fid}`))) return text(429, "Too many requests");
  const payload = base64url(encoder.encode(fid));
  const address = `${origin}/push/${payload}.${await sign(env, payload)}`;
  const sent = await send(env, { fid, data: { address }, android: { priority: "HIGH", ttl: "60s" } });
  if (sent.ok) return new Response(null, { status: 202 });
  if (sent.status === 400 || sent.status === 404) return text(400, "Firebase does not know this installation");
  return text(502, "Firebase did not take the message");
}

/** DSM's notification, to the phone of the address. */
async function push(request, env, payload, signature) {
  if (!(await verify(env, payload, signature))) return text(403, "Unknown address");
  if (!(await allowed(env, `push:${signature}`))) return text(429, "Too many requests");
  const message = dsmText(await readBody(request));
  if (!message) return text(400, "No text");
  const fid = decoder.decode(fromBase64url(payload));
  const sent = await send(env, { fid, data: { text: message }, android: { priority: "HIGH" } });
  if (sent.ok) return new Response(null, { status: 204 });
  // The app was removed or unregistered, or the phone has a new FID: this address leads nowhere now.
  if (sent.status === 404) return text(410, "This phone no longer takes pushes");
  return text(502, "Firebase did not take the message");
}

async function send(env, message) {
  const account = JSON.parse(env.FCM_SERVICE_ACCOUNT);
  return fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${await accessToken(account)}`, "Content-Type": "application/json" },
    body: JSON.stringify({ message }),
  });
}

// An access token lasts an hour; each Worker instance keeps its own.
let cached = { email: "", token: "", until: 0 };

/** OAuth 2.0 access token for FCM, from the service account's key (JWT bearer grant, RS256). */
async function accessToken(account) {
  const now = Math.floor(Date.now() / 1000);
  if (cached.email === account.client_email && cached.until > now + 60) return cached.token;
  const header = base64url(encoder.encode(JSON.stringify({ alg: "RS256", typ: "JWT", kid: account.private_key_id })));
  const claims = base64url(
    encoder.encode(JSON.stringify({ iss: account.client_email, scope: FCM_SCOPE, aud: OAUTH_URL, iat: now, exp: now + 3600 })),
  );
  const key = await crypto.subtle.importKey("pkcs8", pemBytes(account.private_key), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const signature = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, encoder.encode(`${header}.${claims}`)));
  const answer = await fetch(OAUTH_URL, {
    method: "POST",
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${header}.${claims}.${base64url(signature)}` }),
  });
  if (!answer.ok) throw new Error(`Google OAuth answered ${answer.status}`);
  const { access_token: token, expires_in: lifetime } = await answer.json();
  cached = { email: account.client_email, token, until: now + Number(lifetime || 0) };
  return token;
}

async function hmacKey(env) {
  return crypto.subtle.importKey("raw", encoder.encode(env.PUSH_SECRET), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
}

async function sign(env, payload) {
  return base64url(new Uint8Array(await crypto.subtle.sign("HMAC", await hmacKey(env), encoder.encode(payload))));
}

/** Constant time, by WebCrypto. */
async function verify(env, payload, signature) {
  let bytes;
  try {
    bytes = fromBase64url(signature);
  } catch {
    return false;
  }
  return crypto.subtle.verify("HMAC", await hmacKey(env), bytes, encoder.encode(payload));
}

async function allowed(env, key) {
  if (!env.LIMITER) return true;
  const { success } = await env.LIMITER.limit({ key });
  return success;
}

async function readBody(request) {
  if (Number(request.headers.get("Content-Length") ?? 0) > MAX_BODY) return "";
  const body = await request.text();
  return body.length > MAX_BODY ? "" : body;
}

function parseJson(body) {
  try {
    return JSON.parse(body);
  } catch {
    return undefined;
  }
}

function pemBytes(pem) {
  const body = pem.replace(/-----(BEGIN|END) PRIVATE KEY-----/g, "").replace(/\s+/g, "");
  return Uint8Array.from(atob(body), (c) => c.charCodeAt(0));
}

function text(status, message) {
  return new Response(`${message}\n`, { status, headers: { "Content-Type": "text/plain; charset=utf-8" } });
}
