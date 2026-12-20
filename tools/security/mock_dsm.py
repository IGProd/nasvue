#!/usr/bin/env python3
"""A fake Synology DSM for Nasvue's security self-assessment: no real NAS, no real account.

    python3 tools/security/mock_dsm.py --cert a.pem --key a.key        # HTTPS on port 5001
    python3 tools/security/mock_dsm.py --http --port 5000               # plain HTTP
    python3 tools/security/mock_dsm.py --cert a.pem --key a.key --redirect https://example.invalid/

It answers the few web APIs Nasvue's sign-in uses (SYNO.API.Info, SYNO.API.Auth, SYNO.Core.System and its health
and utilization), File Station's list and upload (one shared folder; an upload keeps the file's name and size, never
its bytes), and SYNO.Core.Terminal, which sends the app's SSH terminal to --ssh-port. It refuses the rest as DSM does
for an API it lacks (code 102). It accepts one synthetic account, below, and nothing else. Every request goes to --log
as one JSON line that names what came and where (query, body or headers), never a value, so a test can check that the
password travels only in the body and the session only where it should. A TLS handshake the client gives up is logged
too.

The phone reaches it through `adb reverse tcp:5001 tcp:5001`: in the app, sign in to 127.0.0.1 port 5001. Swap
--cert for another certificate to check that the app refuses a certificate it did not trust before. For the terminal,
an SSH server for the same account listens on --ssh-port (22022), with `adb reverse tcp:22022 tcp:22022`.
"""

import argparse
import json
import re
import secrets
import ssl
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qsl, urlsplit

# Synthetic test account: it exists only here.
ACCOUNT = "audit-user"
PASSWORD = "Synthetic-Only-7Qx2-NotReal"

APIS = {
    "SYNO.API.Info": {"path": "query.cgi", "minVersion": 1, "maxVersion": 1},
    "SYNO.API.Auth": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 7},
    "SYNO.Core.System": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 3},
    "SYNO.Core.System.SystemHealth": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 1},
    "SYNO.Core.System.Utilization": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 1},
    "SYNO.FileStation.List": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 2},
    "SYNO.FileStation.Upload": {"path": "entry.cgi", "minVersion": 2, "maxVersion": 3},
    "SYNO.Core.Terminal": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 3},
    "SYNO.Entry.Request": {"path": "entry.cgi", "minVersion": 1, "maxVersion": 1},
}
SESSIONS = {}  # sid -> synotoken
SHARE = "/audit-share"
FILES = {}  # path -> (size, time) of what was uploaded: names and sizes only, the bytes are dropped
SSH_PORT = [22022]  # set by --ssh-port


def entry(path, size, mtime):
    return {"isdir": False, "name": path.rsplit("/", 1)[1], "path": path,
            "additional": {"size": size, "time": {"mtime": int(mtime)}}}


def answer(params, headers):
    api, method = params.get("api", ""), params.get("method", "")
    if api == "SYNO.API.Info":
        return {"success": True, "data": APIS}
    if api == "SYNO.API.Auth" and method == "login":
        if params.get("account") == ACCOUNT and params.get("passwd") == PASSWORD:
            sid, token = secrets.token_urlsafe(24), secrets.token_urlsafe(12)
            SESSIONS[sid] = token
            return {"success": True, "data": {"sid": sid, "synotoken": token}}
        return {"success": False, "error": {"code": 400}}
    if api == "SYNO.API.Auth" and method == "logout":
        SESSIONS.pop(params.get("_sid", ""), None)
        return {"success": True}
    sid = params.get("_sid", "")
    if sid not in SESSIONS:
        return {"success": False, "error": {"code": 119}}
    if headers.get("X-SYNO-TOKEN") != SESSIONS[sid]:
        return {"success": False, "error": {"code": 105}}
    if api == "SYNO.Entry.Request" and method == "request":
        # Several calls in one request, answered in order with the session of the request that carries them.
        results = []
        for call in json.loads(params.get("compound", "[]")):
            one = answer({**{k: str(v) for k, v in call.items()}, "_sid": sid}, headers)
            results.append({"api": call.get("api"), "method": call.get("method"), "version": call.get("version"), **one})
        return {"success": True, "data": {"has_fail": not all(r["success"] for r in results), "result": results}}
    if api == "SYNO.Core.System" and method == "info":
        return {"success": True, "data": {"model": "DS-MOCK", "firmware_ver": "DSM 7.2.2-72806", "up_time": "1:00:00",
                                          "sys_temp": 40, "ram_size": 2048}}
    if api == "SYNO.Core.System.SystemHealth":
        return {"success": True, "data": {"hostname": "mock-nas", "rule": {"type": "safe"}}}
    if api == "SYNO.Core.System.Utilization":
        return {"success": True, "data": {"cpu": {"user_load": 3, "system_load": 2, "other_load": 0},
                                          "memory": {"real_usage": 20}, "time": int(time.time())}}
    if api == "SYNO.FileStation.List" and method == "list_share":
        share = {"isdir": True, "name": SHARE[1:], "path": SHARE,
                 "additional": {"volume_status": {"freespace": 10 ** 11, "totalspace": 2 * 10 ** 11}}}
        return {"success": True, "data": {"shares": [share], "offset": 0, "total": 1}}
    if api == "SYNO.FileStation.List" and method == "list":
        folder = params.get("folder_path", "")
        files = [entry(p, size, at) for p, (size, at) in sorted(FILES.items()) if p.rsplit("/", 1)[0] == folder]
        return {"success": True, "data": {"files": files, "offset": 0, "total": len(files)}}
    if api == "SYNO.FileStation.List" and method == "getinfo":
        paths = json.loads(params.get("path", "[]")) if params.get("path", "").startswith("[") else [params.get("path")]
        found = [entry(p, *FILES[p]) if p in FILES else {"code": 408, "path": p} for p in paths]
        return {"success": True, "data": {"files": found}}
    if api == "SYNO.FileStation.Upload" and method == "upload":
        path = params.get("path", "") + "/" + params.get("_filename", "")
        if path in FILES and params.get("overwrite") != "true":
            return {"success": False, "error": {"code": 414}}
        FILES[path] = (int(params.get("_filesize", 0)), time.time())
        return {"success": True, "data": {}}
    if api == "SYNO.Core.Terminal" and method == "get":
        return {"success": True, "data": {"enable_ssh": True, "ssh_port": SSH_PORT[0], "enable_telnet": False}}
    return {"success": False, "error": {"code": 102}}


def multipart(raw, content_type):
    """The text fields of a multipart body, and its files as (field, file name, size)."""
    boundary = content_type.split("boundary=", 1)[1].strip().strip('"').encode()
    fields, files = {}, []
    for part in raw.split(b"--" + boundary):
        if part.startswith(b"--"):
            break
        part = part[2:] if part.startswith(b"\r\n") else part
        part = part[:-2] if part.endswith(b"\r\n") else part
        head, _, content = part.partition(b"\r\n\r\n")
        disposition = head.decode("utf-8", "replace")
        name, filename = re.search(r'name="([^"]*)"', disposition), re.search(r'filename="([^"]*)"', disposition)
        if not name:
            continue
        if filename:
            files.append((name.group(1), filename.group(1), len(content)))
        else:
            fields[name.group(1)] = content.decode("utf-8", "replace")
    return fields, files


class Handler(BaseHTTPRequestHandler):
    server_version = "nginx"
    sys_version = ""

    def log_message(self, *args):
        pass

    def handle_one(self):
        url = urlsplit(self.path)
        query = dict(parse_qsl(url.query, keep_blank_values=True))
        raw = self.read_body()
        content_type = self.headers.get("Content-Type", "")
        files = []
        if content_type.startswith("multipart/form-data"):
            body, files = multipart(raw, content_type)
        else:
            body = dict(parse_qsl(raw.decode("utf-8", "replace"), keep_blank_values=True))
        cookie = self.headers.get("Cookie", "")
        secret = PASSWORD.encode()
        record = {
            "time": round(time.time(), 3), "method": self.command, "path": url.path,
            "query_keys": sorted(query), "body_keys": sorted(body) + [f[0] for f in files],
            "password_in_query": "passwd" in query, "password_in_body": "passwd" in body,
            "password_in_address_or_headers": secret in self.path.encode() or secret in str(self.headers).encode(),
            "password_text_in_body": secret in raw,
            "sid_in_query": "_sid" in query, "sid_in_body": "_sid" in body,
            "session_cookie": cookie.startswith("id="), "synotoken_header": "X-SYNO-TOKEN" in self.headers,
            "user_agent": self.headers.get("User-Agent", ""),
        }
        if files:
            record["files"] = [{"field": f, "name": n, "bytes": size} for f, n, size in files]
            body["_filename"], body["_filesize"] = files[0][1], str(files[0][2])
        if self.server.redirect:
            record["answer"] = "redirect"
            self.send_response(302)
            self.send_header("Location", self.server.redirect)
            self.send_header("Content-Length", "0")
            self.end_headers()
        else:
            params = {**query, **body}
            result = answer(params, self.headers)
            record["api"], record["method_name"] = params.get("api", ""), params.get("method", "")
            record["success"] = result.get("success")
            text = json.dumps(result).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(text)))
            self.end_headers()
            self.wfile.write(text)
        with open(self.server.log, "a", encoding="utf-8") as out:
            out.write(json.dumps(record) + "\n")

    def read_body(self):
        if self.headers.get("Transfer-Encoding", "").lower() == "chunked":
            data = bytearray()
            while True:
                size = int(self.rfile.readline().split(b";")[0].strip() or b"0", 16)
                if size == 0:
                    self.rfile.readline()
                    return bytes(data)
                data += self.rfile.read(size)
                self.rfile.readline()
        length = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(length) if length else b""

    do_GET = do_POST = handle_one


class Server(ThreadingHTTPServer):
    def get_request(self):
        try:
            return super().get_request()
        except ssl.SSLError as error:
            # The client gave up the handshake: a certificate it did not trust, before any request.
            with open(self.log, "a", encoding="utf-8") as out:
                out.write(json.dumps({"time": round(time.time(), 3), "tls_refused": error.reason or str(error)}) + "\n")
            raise


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--port", type=int, default=5001)
    parser.add_argument("--http", action="store_true", help="plain HTTP instead of HTTPS")
    parser.add_argument("--cert", help="PEM certificate (HTTPS)")
    parser.add_argument("--key", help="PEM private key (HTTPS)")
    parser.add_argument("--redirect", help="answer every request with a 302 to this address")
    parser.add_argument("--log", default="mock_dsm.jsonl")
    parser.add_argument("--ssh-port", type=int, default=22022, help="SSH port SYNO.Core.Terminal gives")
    args = parser.parse_args()
    SSH_PORT[0] = args.ssh_port
    server = Server(("0.0.0.0", args.port), Handler)
    server.redirect, server.log = args.redirect, args.log
    if not args.http:
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        context.minimum_version = ssl.TLSVersion.TLSv1_2
        context.load_cert_chain(args.cert, args.key)
        server.socket = context.wrap_socket(server.socket, server_side=True)
    print(f"mock DSM on {'http' if args.http else 'https'}://0.0.0.0:{args.port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
