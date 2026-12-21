# SewaTrack sync backend

Cloudflare Worker `sewa-track-sync` backed by the D1 database `sewa-track`.
Live base URL: https://sewa-track-sync.taatpribadi600.workers.dev

The app is local-first. Each business gets a workspace identified by an
8-character join code plus a secret sync key generated on the first phone.
Employees join with a short one-time invite code that issues a member
token. Member tokens can sync rentals, customers, and expenses, but cannot
overwrite shared settings or the owner PIN hash, change roles, delete items
or rentals, mint invites, rotate the key, or link a recovery email. Those
are master-key only, enforced on the server and tested live. Code-guessing
endpoints are rate limited per IP. Records merge per record by
`updatedAt` (last write wins), and deletes travel as tombstones
(`deleted: true`). The server stores only the SHA-256 hash of the sync key.

## API contract

All bodies are JSON. Errors look like `{ "ok": false, "error": "..." }`.

### GET /health

Returns `200 { "ok": true, "service": "sewa-track-sync" }`.

### POST /v1/workspaces

Request: `{ "businessName": "Nama Usaha" }` (1 to 120 characters).

Returns `201 { "code": "ABCD2345", "syncKey": "<64 hex chars>" }`.
The code uses an unambiguous alphabet (no I, L, O, 0, 1). The sync key is
shown only here; the server keeps just its hash, so a lost key cannot be
recovered and the workspace would have to be recreated.

### POST /v1/join

Request: `{ "code": "...", "syncKey": "..." }`.

Returns `200 { "ok": true, "businessName": "..." }`, or `401` when the code
or key is wrong. Used by a second phone to verify credentials before its
first sync. The business name follows the newest synced `settings` record.

### POST /v1/sync

Request:

```json
{
  "code": "ABCD2345",
  "syncKey": "...",
  "records": [
    { "kind": "item", "id": "item-1", "updatedAt": 1797341188814,
      "deleted": false, "data": { "name": "Tenda 4x6" } }
  ]
}
```

- `kind` is one of `item`, `customer`, `rental`, `settings`.
- `id` is a client-generated string, 1 to 128 characters.
- `updatedAt` is epoch millis, a non-negative integer.
- `data` is an arbitrary JSON object, at most 64 KiB per record.
- At most 2000 records per call, 8 MiB body. Send `records: []` to pull only.

Each record is upserted only when its `updatedAt` is strictly greater than
the stored one, so a stale phone can never overwrite newer data. The
response is the full workspace state after the merge:

```json
{ "records": [ ...every record, tombstones included... ], "serverTime": 1797341188814 }
```

Wrong code or key returns `401`; malformed input returns `400`.

## Storage

D1 tables, created lazily by the worker on first use:

- `workspaces(code TEXT PRIMARY KEY, key_hash TEXT, business_name TEXT, created_at INTEGER)`
- `records(code TEXT, kind TEXT, id TEXT, updated_at INTEGER, deleted INTEGER, data TEXT, PRIMARY KEY(code, kind, id))`

## Redeploy

From the repo root, with the Cloudflare connector credential available:

```bash
python3 server/deploy.py
```

That uploads `server/worker.js` as the `sewa-track-sync` Worker with the D1
binding `DB` (database `sewa-track`,
configured in deploy.py), enables the workers.dev subdomain, and
prints the live URL. Note that a fresh upload can take a few seconds to
propagate on workers.dev; a brief `error code: 1042` right after deploy is
propagation, not a broken worker.

## Limits and notes

- Sync returns the whole workspace every time. Fine at rental-business scale
  (thousands of records); add a `since` cursor if a workspace ever grows
  past that.
- There is no rate limiting or per-user account system by design: possession
  of code plus sync key is the credential. Treat the pair like a password.
- CORS headers are permissive; the native app does not need them.
