import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";
import { base64url, clip, dsmText, fromBase64url } from "../src/codec.js";

const ORIGIN = "https://relay.example.invalid";
const FID = "cJ8kxample-InstallId_22";
const FCM_SEND = "https://fcm.googleapis.com/v1/projects/nasdeck-test/messages:send";
const OAUTH = "https://oauth2.googleapis.com/token";

// A service account key made for the test, so the relay's RS256 JWT can be checked.
const keys = await crypto.subtle.generateKey(
  { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
  true,
  ["sign", "verify"],
);
const pkcs8 = Buffer.from(await crypto.subtle.exportKey("pkcs8", keys.privateKey)).toString("base64");
const pem = `-----BEGIN PRIVATE KEY-----\n${pkcs8.match(/.{1,64}/g).join("\n")}\n-----END PRIVATE KEY-----\n`;

const env = {
  PUSH_SECRET: "a-test-secret-only-for-these-tests-forty-eight-b",
  FCM_SERVICE_ACCOUNT: JSON.stringify({
    project_id: "nasdeck-test",
    client_email: "relay@nasdeck-test.iam.gserviceaccount.com",
    private_key_id: "k1",
    private_key: pem,
  }),
};

let sent;
let fcmStatus;

beforeEach(() => {
  sent = [];
  fcmStatus = 200;
  globalThis.fetch = async (url, init) => {
    if (url === OAUTH) {
      const [header, claims, signature] = init.body.get("assertion").split(".");
      const signed = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", keys.publicKey, fromBase64url(signature), new TextEncoder().encode(`${header}.${claims}`));
      assert.ok(signed, "the JWT is signed with the service account's key");
      const body = JSON.parse(new TextDecoder().decode(fromBase64url(claims)));
      assert.equal(body.scope, "https://www.googleapis.com/auth/firebase.messaging");
      assert.equal(body.aud, OAUTH);
      assert.equal(init.body.get("grant_type"), "urn:ietf:params:oauth:grant-type:jwt-bearer");
      return Response.json({ access_token: "access-1", expires_in: 3600 });
    }
    if (url === FCM_SEND) {
      assert.equal(init.headers.Authorization, "Bearer access-1");
      sent.push(JSON.parse(init.body).message);
      return new Response("{}", { status: fcmStatus });
    }
    throw new Error(`Unexpected fetch of ${url}`);
  };
});

function post(path, body, environment = env) {
  const payload = typeof body === "string" ? body : JSON.stringify(body);
  return worker.fetch(new Request(ORIGIN + path, { method: "POST", body: payload, headers: { "Content-Type": "application/json" } }), environment);
}

async function addressPath() {
  assert.equal((await post("/register", { fid: FID })).status, 202);
  return new URL(sent.at(-1).data.address).pathname;
}

test("register sends the signed address to the FID, not in its answer", async () => {
  const answer = await post("/register", { fid: FID });
  assert.equal(answer.status, 202);
  assert.equal(await answer.text(), "");
  assert.equal(sent.length, 1);
  assert.equal(sent[0].fid, FID);
  assert.equal(sent[0].token, undefined, "token is deprecated in FCM v1: fid only");
  assert.equal(sent[0].android.priority, "HIGH");
  const url = new URL(sent[0].data.address);
  assert.equal(url.origin, ORIGIN);
  const [, payload] = url.pathname.match(/^\/push\/([A-Za-z0-9_-]+)\.[A-Za-z0-9_-]+$/);
  assert.equal(new TextDecoder().decode(fromBase64url(payload)), FID);
});

test("DSM's notification reaches the phone of the address", async () => {
  const path = await addressPath();
  const answer = await post(path, { text: "Volume 1 on NAS has entered degraded mode." });
  assert.equal(answer.status, 204);
  assert.deepEqual(sent.at(-1), { fid: FID, data: { text: "Volume 1 on NAS has entered degraded mode." }, android: { priority: "HIGH" } });
});

test("addresses the relay did not sign are refused", async () => {
  const path = await addressPath();
  const signature = path.split(".")[1];
  assert.equal((await post(path.replace(/\.[A-Za-z0-9_-]+$/, ".AAAA"), { text: "spam" })).status, 403);
  assert.equal((await post(`/push/${base64url(new TextEncoder().encode("another-installation"))}.${signature}`, { text: "spam" })).status, 403);
  assert.equal(sent.length, 1, "only the address went out");
});

test("a phone Firebase no longer knows answers 410, so DSM shows the webhook failing", async () => {
  const path = await addressPath();
  fcmStatus = 404;
  assert.equal((await post(path, { text: "Test" })).status, 410);
});

test("text DSM did not escape for JSON still goes through", () => {
  assert.equal(dsmText('{"text": "Backup "Daily" failed\nat 02:00"}'), 'Backup "Daily" failed\nat 02:00');
  assert.equal(dsmText('{"text": "Escaped \\"right\\""}'), 'Escaped "right"');
  assert.equal(dsmText('{"text": "  "}'), "");
  assert.equal(dsmText("{}"), "");
});

test("long texts are cut on whole characters, within FCM's size", () => {
  const cut = clip("é".repeat(2000), 3000);
  assert.ok(new TextEncoder().encode(cut).length <= 3000);
  assert.ok(cut.endsWith("…"));
  assert.equal(clip("short", 3000), "short");
});

test("the relay takes POST only, and says when it is not set up", async () => {
  assert.equal((await worker.fetch(new Request(`${ORIGIN}/register`), env)).status, 405);
  assert.equal((await post("/register", { fid: FID }, {})).status, 503);
  assert.equal((await post("/elsewhere", {})).status, 404);
});
