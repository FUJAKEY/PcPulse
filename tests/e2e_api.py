#!/usr/bin/env python3
"""End-to-end smoke test of the PcPulse agent API. Usage: e2e_api.py <config dir of a running dev agent>"""
import json, ssl, sys, time, urllib.request, urllib.error, http.cookiejar, base64, hashlib, threading
from urllib.parse import urlparse, parse_qs

cfg = json.load(open(sys.argv[1] + "/instance.json"))
base_ui = f"http://127.0.0.1:{cfg['port']}"
jar = http.cookiejar.CookieJar()
ui = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
ui.open(f"{base_ui}/?k={cfg['key']}").read()

def uj(path, data=None):
    req = urllib.request.Request(base_ui + path, data=json.dumps(data).encode() if data is not None else None,
                                 method="POST" if data is not None else "GET", headers={"Content-Type": "application/json"})
    return json.load(ui.open(req))

def ok(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: ok.failed = True
ok.failed = False

state = uj("/ui/state")
payload = state["pairing"]["payload"]
q = parse_qs(urlparse(payload).query)
code, port, fp = q["c"][0], int(q["p"][0]), q["f"][0]
host = "127.0.0.1"
ctx = ssl.create_default_context(); ctx.check_hostname = False; ctx.verify_mode = ssl.CERT_NONE

def api(path, data=None, token=None, method=None, raw=False):
    req = urllib.request.Request(f"https://{host}:{port}{path}", data=json.dumps(data).encode() if data is not None else None,
                                 method=method or ("POST" if data is not None else "GET"),
                                 headers={"Content-Type": "application/json", **({"Authorization": "Bearer " + token} if token else {})})
    try:
        r = urllib.request.urlopen(req, context=ctx, timeout=90)
        b = r.read()
        return (b if raw else json.loads(b)), r.status
    except urllib.error.HTTPError as e:
        return json.loads(e.read() or b"{}"), e.code

der = ssl.PEM_cert_to_DER_cert(ssl.get_server_certificate((host, port)))
ok(base64.urlsafe_b64encode(hashlib.sha256(der).digest()).decode().rstrip("=") == fp, "TLS fingerprint in QR matches served certificate")
ok(api("/api/hello")[0]["app"] == "PcPulse", "hello")
ok(api("/api/info")[1] == 401, "api requires token")
ok(api("/api/pair", {"code": "WRONG", "deviceId": "abcdefgh12345678", "deviceName": "T"})[0].get("error") == "code_invalid", "wrong code rejected")

# --- pairing with PC-side approval
res = {}
t = threading.Thread(target=lambda: res.update(r=api("/api/pair", {"code": code, "deviceId": "dev-test-0001-aaaa", "deviceName": "Pixel Test", "model": "Pixel 9"})))
t.start()
aid = None
for _ in range(30):
    time.sleep(0.2)
    ap = uj("/ui/state")["approvals"]
    if ap: aid = ap[0]["id"]; break
ok(aid is not None, "approval request visible on PC")
uj(f"/ui/approval/{aid}", {"allow": True})
t.join()
body, status = res["r"]
ok(status == 200 and body.get("token"), "paired after approval")
token = body["token"]
ok(api("/api/pair", {"code": code, "deviceId": "dev-test-0002-bbbb", "deviceName": "Again"})[0].get("error") in ("code_invalid", "code_expired"), "code is single-use")

# deny flow with fresh code
code2 = parse_qs(urlparse(uj("/ui/state")["pairing"]["payload"]).query)["c"][0]
res2 = {}
t = threading.Thread(target=lambda: res2.update(r=api("/api/pair", {"code": code2, "deviceId": "dev-test-0003-cccc", "deviceName": "Evil"})))
t.start()
for _ in range(30):
    time.sleep(0.2)
    ap = uj("/ui/state")["approvals"]
    if ap: uj(f"/ui/approval/{ap[0]['id']}", {"allow": False}); break
t.join()
ok(res2["r"][1] == 403 and res2["r"][0]["error"] == "denied", "denied device rejected")

info, st = api("/api/info", token=token)
ok(st == 200 and info["hw"].get("cpu"), "hardware info")
mons = info["hw"].get("monitors", [])
ok(len(mons) >= 1 and mons[0].get("native", {}).get("w"), f"monitor EDID decoded: {mons[0]['name'] if mons else None}")
state_, st = api("/api/state", token=token)
m = state_["metrics"]
ok(st == 200 and "cpu" in m and m["ram"]["totalMB"] > 0, f"metrics snapshot (cpu {m['cpu']['load']}%, ram {m['ram']['pct']}%)")
ok(len(m["gpus"]) >= 1, "gpu present")
h, _ = api("/api/history", token=token)
ok(len(h["cpu"]) >= 1, "history")

# websocket via raw handshake (no deps): check upgrade works
import socket
s = socket.create_connection((host, port), timeout=5)
s = ctx.wrap_socket(s, server_hostname=host)
key = base64.b64encode(b"0123456789abcdef").decode()
s.sendall((f"GET /api/ws HTTP/1.1\r\nHost: {host}:{port}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\nAuthorization: Bearer {token}\r\n\r\n").encode())
resp = s.recv(4096).decode(errors="ignore")
ok("101" in resp.split("\r\n")[0], "websocket upgrade")
# read a frame (hello)
time.sleep(1.2)
data = s.recv(65536)
ok(b'"t":"hello"' in data or b"hello" in data, "ws hello frame")
s.close()

ps, st = api("/api/processes", token=token)
ok(st == 200, "processes endpoint")
# kill protected / unknown
ok(api("/api/process/1/kill", {}, token=token)[1] == 403, "pid 1 protected")
ok(api("/api/power", {"action": "lock"}, token=token)[1] == 200, "power lock")
ok(api("/api/media", {"key": "playpause"}, token=token)[1] == 200, "media key")
png, st = api("/api/screenshot?w=640", token=token, raw=True)
ok(st == 200 and png[:2] == b"\xff\xd8", "screenshot jpeg")
ok(api("/api/clipboard", {"text": "héllo"}, token=token)[1] == 200 and api("/api/clipboard", token=token)[0]["text"] == "héllo", "clipboard roundtrip")
ok(api("/api/run", {"command": "calc"}, token=token)[1] == 403, "run disabled by default")
ok(api("/api/message", {"title": "t", "text": "hi"}, token=token)[1] == 200, "message to PC")

# settings: disable control -> 403
uj("/ui/settings", {"allowControl": False})
ok(api("/api/process/99999/kill", {}, token=token)[1] == 403, "control permission enforced")
uj("/ui/settings", {"allowControl": True})

# devices + revoke
devs = uj("/ui/state")["devices"]
ok(any(d["name"] == "Pixel Test" for d in devs), "device listed in UI")
ok(api("/api/unpair", {}, token=token)[1] == 200, "unpair")
ok(api("/api/info", token=token)[1] == 401, "token invalid after unpair")
print("FAILED" if ok.failed else "ALL PASSED")
sys.exit(1 if ok.failed else 0)
