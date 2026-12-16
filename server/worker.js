// SewaTrack sync backend: Cloudflare Worker + D1.
// Local-first clients merge per record by updatedAt (last write wins),
// tombstones (deleted=true) propagate deletes. The server stores only a
// SHA-256 hash of each workspace sync key, never the key itself.

const KINDS = new Set(["item", "customer", "rental", "settings"]);
const MAX_RECORDS_PER_CALL = 2000;
const MAX_DATA_BYTES = 64 * 1024; // per record
const MAX_BODY_BYTES = 8 * 1024 * 1024;
// Unambiguous alphabet: no I, L, O, 0, 1.
const CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

let schemaReady = null;
function ensureSchema(env) {
  if (!schemaReady) {
    schemaReady = env.DB.batch([
      env.DB.prepare(
        "CREATE TABLE IF NOT EXISTS workspaces (" +
          "code TEXT PRIMARY KEY, key_hash TEXT NOT NULL, " +
          "business_name TEXT NOT NULL, created_at INTEGER NOT NULL)"
      ),
      env.DB.prepare(
        "CREATE TABLE IF NOT EXISTS wa_jobs (" +
          "id TEXT PRIMARY KEY, code TEXT NOT NULL, owner_wa TEXT NOT NULL, " +
          "at_ms INTEGER NOT NULL, text TEXT NOT NULL, sent_at INTEGER NOT NULL DEFAULT 0)"
      ),
      env.DB.prepare(
        "CREATE TABLE IF NOT EXISTS records (" +
          "code TEXT NOT NULL, kind TEXT NOT NULL, id TEXT NOT NULL, " +
          "updated_at INTEGER NOT NULL, deleted INTEGER NOT NULL, " +
          "data TEXT NOT NULL, PRIMARY KEY (code, kind, id))"
      ),
    ]).catch((err) => {
      schemaReady = null; // allow retry on a later request
      throw err;
    });
  }
  return schemaReady;
}

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
    },
  });
}

function fail(status, error) {
  return json({ ok: false, error }, status);
}

async function readJsonBody(request) {
  const text = await request.text();
  if (text.length > MAX_BODY_BYTES) return { error: "body too large" };
  try {
    const parsed = JSON.parse(text);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return { error: "body must be a JSON object" };
    }
    return { value: parsed };
  } catch {
    return { error: "invalid JSON" };
  }
}

function randomCode() {
  const out = [];
  const buf = new Uint8Array(32);
  while (out.length < 8) {
    crypto.getRandomValues(buf);
    for (const b of buf) {
      // Rejection sampling: 248 = 31 * 8, keeps distribution uniform.
      if (b < 248 && out.length < 8) out.push(CODE_ALPHABET[b % CODE_ALPHABET.length]);
    }
  }
  return out.join("");
}

function randomSyncKey() {
  const buf = new Uint8Array(32);
  crypto.getRandomValues(buf);
  return [...buf].map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function timingSafeEqual(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

// Returns the workspace row when code + syncKey check out, else null.
async function authenticate(env, code, syncKey) {
  if (typeof code !== "string" || typeof syncKey !== "string") return null;
  const cleanCode = code.trim().toUpperCase();
  if (!/^[A-Z2-9]{8}$/.test(cleanCode)) return null;
  if (syncKey.length < 16 || syncKey.length > 256) return null;
  const row = await env.DB.prepare(
    "SELECT code, key_hash, business_name FROM workspaces WHERE code = ?"
  ).bind(cleanCode).first();
  if (!row) return null;
  const hash = await sha256Hex(syncKey);
  if (!timingSafeEqual(hash, row.key_hash)) return null;
  return row;
}

async function createWorkspace(env, body) {
  const businessName = typeof body.businessName === "string" ? body.businessName.trim() : "";
  if (!businessName || businessName.length > 120) {
    return fail(400, "businessName must be a string of 1 to 120 characters");
  }
  const syncKey = randomSyncKey();
  const keyHash = await sha256Hex(syncKey);
  // Retry on the rare code collision.
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = randomCode();
    try {
      await env.DB.prepare(
        "INSERT INTO workspaces (code, key_hash, business_name, created_at) VALUES (?, ?, ?, ?)"
      ).bind(code, keyHash, businessName, Date.now()).run();
      return json({ code, syncKey }, 201);
    } catch (err) {
      if (!String(err && err.message).includes("UNIQUE")) throw err;
    }
  }
  return fail(500, "could not allocate a workspace code");
}

function validateRecord(rec) {
  if (!rec || typeof rec !== "object" || Array.isArray(rec)) return "record must be an object";
  if (!KINDS.has(rec.kind)) return "kind must be one of item|customer|rental|settings";
  if (typeof rec.id !== "string" || rec.id.length < 1 || rec.id.length > 128) {
    return "id must be a string of 1 to 128 characters";
  }
  if (!Number.isInteger(rec.updatedAt) || rec.updatedAt < 0) {
    return "updatedAt must be a non-negative integer (epoch millis)";
  }
  if (typeof rec.deleted !== "boolean") return "deleted must be a boolean";
  if (!rec.data || typeof rec.data !== "object" || Array.isArray(rec.data)) {
    return "data must be a JSON object";
  }
  const dataText = JSON.stringify(rec.data);
  if (new TextEncoder().encode(dataText).length > MAX_DATA_BYTES) {
    return "data exceeds 64 KiB per record";
  }
  return null;
}

async function sync(env, body) {
  const workspace = await authenticate(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  if (!Array.isArray(body.records)) return fail(400, "records must be an array");
  if (body.records.length > MAX_RECORDS_PER_CALL) {
    return fail(400, "at most 2000 records per call");
  }
  for (const rec of body.records) {
    const problem = validateRecord(rec);
    if (problem) return fail(400, problem);
  }

  if (body.records.length > 0) {
    const upsert = env.DB.prepare(
      "INSERT INTO records (code, kind, id, updated_at, deleted, data) VALUES (?, ?, ?, ?, ?, ?) " +
        "ON CONFLICT (code, kind, id) DO UPDATE SET " +
        "updated_at = excluded.updated_at, deleted = excluded.deleted, data = excluded.data " +
        "WHERE excluded.updated_at > records.updated_at"
    );
    await env.DB.batch(
      body.records.map((rec) =>
        upsert.bind(
          workspace.code,
          rec.kind,
          rec.id,
          rec.updatedAt,
          rec.deleted ? 1 : 0,
          JSON.stringify(rec.data)
        )
      )
    );

    // Keep the workspace display name in step with the newest settings record.
    if (body.records.some((r) => r.kind === "settings")) {
      const settings = await env.DB.prepare(
        "SELECT data FROM records WHERE code = ? AND kind = 'settings' " +
          "ORDER BY updated_at DESC LIMIT 1"
      ).bind(workspace.code).first();
      if (settings) {
        try {
          const name = JSON.parse(settings.data).businessName;
          if (typeof name === "string" && name.trim() && name.trim().length <= 120) {
            await env.DB.prepare("UPDATE workspaces SET business_name = ? WHERE code = ?")
              .bind(name.trim(), workspace.code).run();
          }
        } catch {
          // Settings data is client-owned; a bad shape never blocks sync.
        }
      }
    }
  }

  const { results } = await env.DB.prepare(
    "SELECT kind, id, updated_at, deleted, data FROM records WHERE code = ?"
  ).bind(workspace.code).all();
  const records = results.map((row) => ({
    kind: row.kind,
    id: row.id,
    updatedAt: row.updated_at,
    deleted: row.deleted === 1,
    data: JSON.parse(row.data),
  }));
  return json({ records, serverTime: Date.now() });
}

// ---- In-app update distribution ----
// The APK lives in KV so installed apps can update in place without a
// GitHub login. Publishing requires the PUBLISH_SECRET worker secret,
// which only CI and the owner hold. Same signing key plus a higher
// versionCode means Android updates over the old install, data intact.

async function appLatest(env) {
  const meta = await env.APP_KV.get("app:latest", "json");
  if (!meta) return fail(404, "no release published yet");
  return json({ ok: true, ...meta, apkUrl: "/v1/app/apk" });
}

async function appApk(env) {
  const apk = await env.APP_KV.get("app:apk", "arrayBuffer");
  if (!apk) return fail(404, "no release published yet");
  return new Response(apk, {
    headers: {
      "Content-Type": "application/vnd.android.package-archive",
      "Content-Disposition": 'attachment; filename="SewaTrack.apk"',
      "Content-Length": String(apk.byteLength),
      "Cache-Control": "no-store",
    },
  });
}

async function appPublish(request, env, url) {
  const provided = request.headers.get("X-Publish-Secret") || "";
  if (!env.PUBLISH_SECRET) return fail(503, "publishing not configured");
  const [a, b] = await Promise.all([sha256Hex(provided), sha256Hex(env.PUBLISH_SECRET)]);
  if (!timingSafeEqual(a, b)) return fail(401, "invalid publish secret");
  const versionCode = parseInt(url.searchParams.get("versionCode") || "", 10);
  const versionName = (url.searchParams.get("versionName") || "").slice(0, 32);
  const notes = (url.searchParams.get("notes") || "").slice(0, 500);
  if (!Number.isInteger(versionCode) || versionCode < 1 || !versionName) {
    return fail(400, "versionCode and versionName are required");
  }
  const apk = await request.arrayBuffer();
  if (apk.byteLength < 100000 || apk.byteLength > 30 * 1024 * 1024) {
    return fail(400, "apk size out of range");
  }
  const digest = await crypto.subtle.digest("SHA-256", apk);
  const sha256 = [...new Uint8Array(digest)].map((x) => x.toString(16).padStart(2, "0")).join("");
  const meta = {
    versionCode, versionName, notes,
    size: apk.byteLength, sha256, publishedAt: Date.now(),
  };
  await env.APP_KV.put("app:apk", apk);
  await env.APP_KV.put("app:latest", JSON.stringify(meta));
  return json({ ok: true, ...meta });
}

async function join(env, body) {
  const workspace = await authenticate(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  return json({ ok: true, businessName: workspace.business_name });
}


async function waSchedule(env, body) {
  const workspace = await authenticate(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  const ownerWa = String(body.ownerWa || "").replace(/[^0-9]/g, "");
  const jobs = Array.isArray(body.jobs) ? body.jobs.slice(0, 200) : [];
  const now = Date.now();
  // Replace this workspace's unsent future jobs with the fresh plan.
  await env.DB.prepare(
    "DELETE FROM wa_jobs WHERE code = ? AND sent_at = 0 AND at_ms > ?"
  ).bind(workspace.code, now - 60000).run();
  let inserted = 0;
  for (const job of jobs) {
    const atMs = Number(job.atMs);
    const text = String(job.text || "").slice(0, 2000);
    if (!Number.isFinite(atMs) || atMs <= now || !text || ownerWa.length < 9) continue;
    const id = await sha256Hex(workspace.code + "|" + atMs + "|" + text);
    await env.DB.prepare(
      "INSERT OR IGNORE INTO wa_jobs (id, code, owner_wa, at_ms, text) VALUES (?, ?, ?, ?, ?)"
    ).bind(id, workspace.code, ownerWa, Math.floor(atMs), text).run();
    inserted++;
  }
  return json({ ok: true, scheduled: inserted });
}

async function waTest(env, body) {
  const workspace = await authenticate(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  const ownerWa = String(body.ownerWa || "").replace(/[^0-9]/g, "");
  if (ownerWa.length < 9) return fail(400, "ownerWa required");
  const text = String(body.text || "Tes reminder SewaTrack").slice(0, 2000);
  const id = await sha256Hex(workspace.code + "|test|" + Date.now() + "|" + text);
  await env.DB.prepare(
    "INSERT INTO wa_jobs (id, code, owner_wa, at_ms, text) VALUES (?, ?, ?, ?, ?)"
  ).bind(id, workspace.code, ownerWa, Date.now(), text).run();
  return json({ ok: true, queued: true });
}

async function gatewayAuthorized(request, env) {
  const provided = request.headers.get("X-Publish-Secret") || "";
  if (!env.PUBLISH_SECRET) return false;
  const [a, b] = await Promise.all([sha256Hex(provided), sha256Hex(env.PUBLISH_SECRET)]);
  return timingSafeEqual(a, b);
}

async function waDue(request, env) {
  if (!(await gatewayAuthorized(request, env))) return fail(401, "invalid publish secret");
  await ensureSchema(env);
  const now = Date.now();
  // Jobs older than 12 hours are stale; expire them instead of flooding.
  await env.DB.prepare(
    "UPDATE wa_jobs SET sent_at = -1 WHERE sent_at = 0 AND at_ms < ?"
  ).bind(now - 12 * 3600 * 1000).run();
  const { results } = await env.DB.prepare(
    "SELECT id, owner_wa, at_ms, text FROM wa_jobs WHERE sent_at = 0 AND at_ms <= ? ORDER BY at_ms ASC LIMIT 20"
  ).bind(now).all();
  return json({ ok: true, jobs: results });
}

async function waAck(env, body, request) {
  if (!(await gatewayAuthorized(request, env))) return fail(401, "invalid publish secret");
  const ids = Array.isArray(body.ids) ? body.ids.slice(0, 50) : [];
  for (const id of ids) {
    await env.DB.prepare("UPDATE wa_jobs SET sent_at = ? WHERE id = ?")
      .bind(Date.now(), String(id)).run();
  }
  return json({ ok: true, acked: ids.length });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (request.method === "OPTIONS") return json({ ok: true });
      if (url.pathname === "/health") {
        if (request.method !== "GET") return fail(405, "method not allowed");
        return json({ ok: true, service: "sewa-track-sync" });
      }
      if (url.pathname === "/v1/app/latest" && request.method === "GET") {
        return await appLatest(env);
      }
      if (url.pathname === "/v1/app/apk" && request.method === "GET") {
        return await appApk(env);
      }
      if (url.pathname === "/v1/app/publish" && request.method === "POST") {
        return await appPublish(request, env, url);
      }
      if (url.pathname === "/v1/wa/due" && request.method === "GET") {
        return await waDue(request, env);
      }
      const routes = {
        "/v1/workspaces": createWorkspace,
        "/v1/sync": sync,
        "/v1/join": join,
        "/v1/wa/schedule": waSchedule,
        "/v1/wa/test": waTest,
        "/v1/wa/ack": waAck,
      };
      const handler = routes[url.pathname];
      if (!handler) return fail(404, "not found");
      if (request.method !== "POST") return fail(405, "method not allowed");
      await ensureSchema(env);
      const { value, error } = await readJsonBody(request);
      if (error) return fail(400, error);
      return await handler(env, value, request);
    } catch (err) {
      console.error("sewa-track-sync error", err);
      return fail(500, "internal error");
    }
  },
};
