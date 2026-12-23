#!/usr/bin/env python3
"""Live security regression test for the sync Worker.

Creates a throwaway workspace and proves the authorization invariants:
wrong keys rejected, invites one-time, member tokens cannot mint invites
or rotate the master key, old key dies after rotation, owner tokens list
devices and revoke by ID while employee tokens cannot.

Usage: python3 server/test/security_test.py [base_url]
"""
import hashlib
import json
import subprocess
import sys

BASE = sys.argv[1] if len(sys.argv) > 1 else \
    "https://sewa-track-sync.taatpribadi600.workers.dev"


def post(path, body):
    r = subprocess.run(
        ["curl", "-s", "-w", "\n%{http_code}", "-X", "POST", BASE + path,
         "-H", "Content-Type: application/json", "-d", json.dumps(body)],
        capture_output=True, text=True, timeout=60)
    out, _, code = r.stdout.rpartition("\n")
    try:
        return int(code), json.loads(out or "{}")
    except Exception:
        return int(code or 0), {}


results = []


def check(name, cond, detail=""):
    results.append(bool(cond))
    print(("PASS" if cond else "FAIL"), name, detail)


s, ws = post("/v1/workspaces", {"businessName": "SecurityTest Throwaway"})
check("create workspace", s in (200, 201) and ws.get("code"), str(s))
code, key = ws["code"], ws["syncKey"]
s, _ = post("/v1/sync", {"code": code, "syncKey": "wrong-key", "records": []})
check("wrong sync key rejected", s == 401, str(s))
s, inv = post("/v1/invite", {"code": code, "syncKey": key})
check("owner creates invite", s == 200 and inv.get("invite"), str(s))
s, joined = post("/v1/invite-join", {"invite": inv.get("invite", "")})
check("invite join works once", s == 200 and joined.get("syncKey"), str(s))
member = joined.get("syncKey", "")
s, _ = post("/v1/invite-join", {"invite": inv.get("invite", "")})
check("invite reuse rejected", s != 200, str(s))
s, _ = post("/v1/invite", {"code": code, "syncKey": member})
check("member cannot mint invites", s != 200, str(s))
s, _ = post("/v1/rotate", {"code": code, "syncKey": member})
check("member cannot rotate key", s != 200, str(s))
s, rot = post("/v1/rotate", {"code": code, "syncKey": key})
check("owner rotates key", s == 200 and rot.get("syncKey"), str(s))
s, _ = post("/v1/sync", {"code": code, "syncKey": key, "records": []})
check("old key dead after rotate", s == 401, str(s))

new_key = rot.get("syncKey", "")
s, dt = post("/v1/device-token", {"code": code, "syncKey": new_key, "label": "test-phone"})
check("device token issued", s == 200 and dt.get("deviceToken"), str(s))
device = dt.get("deviceToken", "")
s, _ = post("/v1/sync", {"code": code, "syncKey": device, "records": []})
check("device token syncs", s == 200, str(s))
s, rc = post("/v1/recovery-code", {"code": code, "syncKey": new_key})
s, rd = post("/v1/redeem-recovery", {"code": code, "recoveryCode": rc.get("recoveryCode", ""), "label": "test-phone-2"})
check("recovery code redeems once", s == 200 and rd.get("deviceToken"), str(s))
s, _ = post("/v1/redeem-recovery", {"code": code, "recoveryCode": rc.get("recoveryCode", "")})
check("recovery reuse rejected", s != 200, str(s))
s, _ = post("/v1/device-token", {"code": code, "syncKey": member})
check("member cannot issue device token", s != 200, str(s))
s, rot2 = post("/v1/rotate", {"code": code, "syncKey": new_key})
check("second rotate works", s == 200 and rot2.get("syncKey"), str(s))
s, _ = post("/v1/sync", {"code": code, "syncKey": device, "records": []})
check("rotation kills device tokens", s == 401, str(s))
s, _ = post("/v1/sync", {"code": code, "syncKey": rd.get("deviceToken", ""), "records": []})
check("rotation kills redeemed tokens", s == 401, str(s))

# Owner device list and revoke by ID, on fresh tokens after rotation.
final_key = rot2.get("syncKey", "")
s, dt2 = post("/v1/device-token", {"code": code, "syncKey": final_key,
                                   "label": "owner-phone-a"})
check("owner device token A issued", s == 200 and dt2.get("deviceToken"), str(s))
owner_device = dt2.get("deviceToken", "")
s, dt3 = post("/v1/device-token", {"code": code, "syncKey": final_key,
                                   "label": "owner-phone-b"})
check("owner device token B issued", s == 200 and dt3.get("deviceToken"), str(s))
other_device = dt3.get("deviceToken", "")
s, inv2 = post("/v1/invite", {"code": code, "syncKey": final_key})
s, joined2 = post("/v1/invite-join", {"invite": inv2.get("invite", "")})
check("employee token issued after rotation",
      s == 200 and joined2.get("syncKey"), str(s))
employee = joined2.get("syncKey", "")
s, listing = post("/v1/devices", {"code": code, "syncKey": owner_device})
devices = listing.get("devices", []) if isinstance(listing, dict) else []
by_label = {d.get("label"): d for d in devices if isinstance(d, dict)}
expected_id = hashlib.sha256(other_device.encode()).hexdigest()[:16]
check("owner token can list devices",
      s == 200 and by_label.get("owner-phone-a", {}).get("id")
      and by_label.get("owner-phone-b", {}).get("id") == expected_id, str(s))
s, _ = post("/v1/devices", {"code": code, "syncKey": employee})
check("employee token cannot list devices", s == 401, str(s))
s, _ = post("/v1/revoke-device", {"code": code, "syncKey": employee,
                                  "deviceId": expected_id})
check("employee token cannot revoke device", s == 401, str(s))
s, _ = post("/v1/revoke-device", {"code": code, "syncKey": owner_device,
                                  "deviceId": expected_id})
check("revoke by valid device ID works", s == 200, str(s))
s, _ = post("/v1/sync", {"code": code, "syncKey": other_device, "records": []})
check("revoked device token fails auth", s == 401, str(s))
known_ids = {d.get("id") for d in devices if isinstance(d, dict)}
unknown_id = next(c * 16 for c in "0123456789abcdef" if c * 16 not in known_ids)
s, _ = post("/v1/revoke-device", {"code": code, "syncKey": owner_device,
                                  "deviceId": unknown_id})
check("revoke unknown device ID returns 404", s == 404, str(s))
s, _ = post("/v1/revoke-device", {"code": code, "syncKey": owner_device,
                                  "deviceId": "not-a-device-id"})
check("revoke malformed device ID rejected", s == 400, str(s))

print(f"SUMMARY {sum(results)}/{len(results)} workspace {code}")
sys.exit(0 if all(results) else 1)
