/** What the relay reads and writes: DSM's webhook body, and base64url. Shared with the tests. */

const encoder = new TextEncoder();
// An FCM data message carries 4 KB at most; DSM's notifications are a few lines.
const MAX_TEXT_BYTES = 3000;
// DSM swaps @@TEXT@@ for the notification and may not escape it for JSON.
const LOOSE_BODY = /^\s*\{\s*"text"\s*:\s*"([\s\S]*)"\s*\}\s*$/;

/** The notification's text from DSM's body: JSON when DSM escaped it, else what stands between the quotes. */
export function dsmText(body) {
  const parsed = parseJson(body);
  const value = parsed === undefined ? (body.match(LOOSE_BODY)?.[1] ?? body) : typeof parsed?.text === "string" ? parsed.text : "";
  const trimmed = value.trim();
  return trimmed ? clip(trimmed, MAX_TEXT_BYTES) : "";
}

/** [value] cut to [maxBytes] of UTF-8, whole characters only, with an ellipsis when cut. */
export function clip(value, maxBytes) {
  if (encoder.encode(value).length <= maxBytes) return value;
  let out = "";
  let size = 0;
  for (const char of value) {
    const length = encoder.encode(char).length;
    if (size + length > maxBytes - 3) break;
    out += char;
    size += length;
  }
  return `${out}…`;
}

export function base64url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function fromBase64url(value) {
  const base64 = value.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((value.length + 3) % 4);
  return Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
}

function parseJson(body) {
  try {
    return JSON.parse(body);
  } catch {
    return undefined;
  }
}
