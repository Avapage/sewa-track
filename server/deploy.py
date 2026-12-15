#!/usr/bin/env python3
"""Deploy the sewa-track-sync Worker to Cloudflare and enable workers.dev.

Uses the custom.cloudflare-api surrogate credential; this script never sees
the token value. Run: python3 server/deploy.py
"""
import json
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

sys.path.insert(0, "/opt/muse/skills/custom-connector-setup/bin")
from dynamic_credentials import add_surrogate_to_request, read_json_response

ACCOUNT_ID = "838e17f5cb75e798c543c5bc178b1080"
WORKER_NAME = "sewa-track-sync"
D1_DATABASE_ID = "7f2a36c7-4766-418b-bf55-47f43ce9eca3"
D1_DATABASE_NAME = "sewa-track"
API_BASE = "https://api.cloudflare.com/client/v4"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        raise RuntimeError("redirect refused, verify the endpoint")


def call(method, path, data=None, content_type=None):
    headers = {"Accept": "application/json"}
    if content_type:
        headers["Content-Type"] = content_type
    req = urllib.request.Request(API_BASE + path, method=method, data=data, headers=headers)
    add_surrogate_to_request(req, "custom.cloudflare-api",
                             allowed_hosts=["api.cloudflare.com"])
    try:
        with urllib.request.build_opener(NoRedirect()).open(req, timeout=120) as resp:
            return read_json_response(resp)
    except urllib.error.HTTPError as err:
        body = err.read().decode("utf-8", "replace")
        raise SystemExit(f"Cloudflare API {method} {path} failed: HTTP {err.code}\n{body}")


def multipart_body(metadata, worker_source):
    boundary = "sewatrack" + uuid.uuid4().hex
    parts = []

    def part(name, filename, content_type, payload):
        head = f"--{boundary}\r\nContent-Disposition: form-data; name=\"{name}\""
        if filename:
            head += f"; filename=\"{filename}\""
        head += f"\r\nContent-Type: {content_type}\r\n\r\n"
        parts.append(head.encode() + payload + b"\r\n")

    part("metadata", None, "application/json", json.dumps(metadata).encode())
    part("worker.js", "worker.js", "application/javascript+module", worker_source)
    parts.append(f"--{boundary}--\r\n".encode())
    return b"".join(parts), f"multipart/form-data; boundary={boundary}"


def main():
    worker_source = (Path(__file__).parent / "worker.js").read_bytes()
    if chr(0x2014).encode() in worker_source:
        raise SystemExit("worker.js contains an em dash, refusing to deploy")
    metadata = {
        "main_module": "worker.js",
        "compatibility_date": "2025-06-01",
        "bindings": [
            {
                "type": "d1",
                "name": "DB",
                "database_id": D1_DATABASE_ID,
                "database_name": D1_DATABASE_NAME,
            },
            {
                "type": "kv_namespace",
                "name": "APP_KV",
                "namespace_id": "20c54fe1fc2d498da546eaaf3cffae5f",
            },
        ],
        "keep_bindings": ["secret_text"],
    }
    body, content_type = multipart_body(metadata, worker_source)
    result = call(
        "PUT",
        f"/accounts/{ACCOUNT_ID}/workers/scripts/{WORKER_NAME}",
        data=body,
        content_type=content_type,
    )
    if not result.get("success"):
        raise SystemExit(f"upload failed: {json.dumps(result)[:1000]}")
    print(f"uploaded worker {WORKER_NAME}")

    result = call(
        "POST",
        f"/accounts/{ACCOUNT_ID}/workers/scripts/{WORKER_NAME}/subdomain",
        data=json.dumps({"enabled": True}).encode(),
        content_type="application/json",
    )
    if not result.get("success"):
        raise SystemExit(f"enabling workers.dev failed: {json.dumps(result)[:1000]}")
    print("workers.dev subdomain enabled")

    result = call("GET", f"/accounts/{ACCOUNT_ID}/workers/subdomain")
    subdomain = result["result"]["subdomain"]
    print(f"live: https://{WORKER_NAME}.{subdomain}.workers.dev")


if __name__ == "__main__":
    main()
