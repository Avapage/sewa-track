// SewaTrack sync backend: Cloudflare Worker + D1.
// Local-first clients merge per record by updatedAt (last write wins),
// tombstones (deleted=true) propagate deletes. The server stores only a
// SHA-256 hash of each workspace sync key, never the key itself.

const KINDS = new Set(["item", "customer", "rental", "expense", "member", "settings", "activity"]);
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
    ]).then(() => env.DB.prepare(
      "ALTER TABLE records ADD COLUMN server_at INTEGER NOT NULL DEFAULT 0"
    ).run().catch(() => {})).then(() => env.DB.batch([
      env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_records_delta ON records (code, server_at)"),
      env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_records_kind ON records (code, kind)"),
    ]).catch(() => {})).catch((err) => {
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
      "X-Content-Type-Options": "nosniff",
      "Referrer-Policy": "no-referrer",
      "Cache-Control": "no-store",
    },
  });
}

function fail(status, error) {
  return json({ ok: false, error }, status);
}

async function readJsonBody(request) {
  const declared = Number(request.headers.get("content-length") || 0);
  if (declared > MAX_BODY_BYTES) return { error: "body too large" };
  let text = "";
  if (request.body) {
    const reader = request.body.getReader();
    const decoder = new TextDecoder();
    let total = 0;
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > MAX_BODY_BYTES) {
        await reader.cancel();
        return { error: "body too large" };
      }
      text += decoder.decode(value, { stream: true });
    }
    text += decoder.decode();
  }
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
  if (timingSafeEqual(hash, row.key_hash)) return { ...row, authKind: "master" };
  // Member tokens issued through short invite codes also authenticate.
  try {
    const token = await env.DB.prepare(
      "SELECT code FROM member_tokens WHERE code = ? AND token_hash = ? AND revoked = 0"
    ).bind(cleanCode, hash).first();
    if (token) return { ...row, authKind: "member", tokenHash: hash };
  } catch (err) { /* table may not exist yet */ }
  try {
    const device = await env.DB.prepare(
      "SELECT role FROM device_tokens WHERE code = ? AND token_hash = ? AND revoked = 0"
    ).bind(cleanCode, hash).first();
    if (device) return { ...row, authKind: device.role === "OWNER" ? "master" : "member", tokenHash: hash, device: true };
  } catch (err) { /* table may not exist yet */ }
  return null;
}

async function ensureDeviceTables(env) {
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS device_tokens (code TEXT, token_hash TEXT, role TEXT, label TEXT, created_at INTEGER, revoked INTEGER DEFAULT 0, PRIMARY KEY (code, token_hash))"
  ).run();
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS recovery_codes (code TEXT, code_hash TEXT, expires_at INTEGER, used INTEGER DEFAULT 0, PRIMARY KEY (code, code_hash))"
  ).run();
}

async function issueDeviceToken(env, code, role, label) {
  await ensureDeviceTables(env);
  const token = randomSyncKey();
  await env.DB.prepare(
    "INSERT INTO device_tokens (code, token_hash, role, label, created_at, revoked) VALUES (?, ?, ?, ?, ?, 0)"
  ).bind(code, await sha256Hex(token), role, typeof label === "string" ? label.slice(0, 64) : "", Date.now()).run();
  return token;
}

async function authenticateOwner(env, code, syncKey) {
  const master = await authenticateMaster(env, code, syncKey);
  if (master) return master;
  const auth = await authenticate(env, code, syncKey);
  return auth && auth.authKind === "master" ? auth : null;
}

async function deviceToken(env, body) {
  const workspace = await authenticateOwner(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  const token = await issueDeviceToken(env, workspace.code, "OWNER", body.label);
  return json({ ok: true, deviceToken: token });
}

async function recoveryCode(env, body) {
  const workspace = await authenticateOwner(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  await ensureDeviceTables(env);
  const code = randomCode() + randomCode();
  await env.DB.prepare(
    "INSERT INTO recovery_codes (code, code_hash, expires_at, used) VALUES (?, ?, ?, 0)"
  ).bind(workspace.code, await sha256Hex(code), Date.now() + 10 * 60 * 1000).run();
  return json({ ok: true, recoveryCode: code, expiresInMinutes: 10 });
}

async function redeemRecovery(env, body) {
  if (typeof body.code !== "string" || typeof body.recoveryCode !== "string") {
    return fail(400, "code and recoveryCode required");
  }
  await ensureDeviceTables(env);
  const clean = body.code.trim().toUpperCase();
  const hash = await sha256Hex(body.recoveryCode.trim().toUpperCase());
  const claim = await env.DB.prepare(
    "UPDATE recovery_codes SET used = 1 WHERE code = ? AND code_hash = ? AND used = 0 AND expires_at > ?"
  ).bind(clean, hash, Date.now()).run();
  if (!claim.meta || claim.meta.changes !== 1) return fail(401, "invalid or expired recovery code");
  const token = await issueDeviceToken(env, clean, "OWNER", body.label);
  return json({ ok: true, deviceToken: token });
}

async function revokeDevice(env, body) {
  const workspace = await authenticateOwner(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  await ensureDeviceTables(env);
  if (typeof body.deviceId !== "string" || !/^[0-9a-f]{16}$/.test(body.deviceId)) {
    return fail(400, "deviceId must be 16 hex characters");
  }
  const res = await env.DB.prepare(
    "UPDATE device_tokens SET revoked = 1 WHERE code = ? AND substr(token_hash, 1, 16) = ? AND revoked = 0"
  ).bind(workspace.code, body.deviceId).run();
  if (!res.meta || res.meta.changes !== 1) return fail(404, "device not found");
  return json({ ok: true });
}

function escHtml(v) {
  return String(v ?? "").replace(/[&<>"']/g, (c) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  }[c]));
}

async function createInvoice(env, body) {
  const workspace = await authenticate(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  const inv = body.invoice;
  if (!inv || typeof inv !== "object" || Array.isArray(inv)) return fail(400, "invoice required");
  const text = JSON.stringify(inv);
  if (new TextEncoder().encode(text).length > 65536) return fail(400, "invoice too large");
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS invoices (id TEXT PRIMARY KEY, code TEXT, data TEXT, created_at INTEGER)"
  ).run();
  const id = randomCode().toLowerCase() + randomCode().toLowerCase();
  await env.DB.prepare(
    "INSERT INTO invoices (id, code, data, created_at) VALUES (?, ?, ?, ?)"
  ).bind(id, workspace.code, text, Date.now()).run();
  return json({ ok: true, id, url: "https://sewatrack.pages.dev/invoice/?id=" + id });
}

async function invoicePage(env, id) {
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS invoices (id TEXT PRIMARY KEY, code TEXT, data TEXT, created_at INTEGER)"
  ).run();
  const row = await env.DB.prepare("SELECT data, created_at FROM invoices WHERE id = ?")
    .bind(id).first();
  if (!row) return new Response("Invoice not found", { status: 404 });
  const inv = JSON.parse(row.data);
  const en = inv.lang === "en";
  const t = en ? {
    invoice: "INVOICE", billedTo: "Billed to", period: "Rental period", item: "Description",
    unit: "Unit price", qty: "Qty", days: "Days", amount: "Amount",
    subtotal: "Subtotal", delivery: "Delivery fee", discount: "Discount",
    late: "Late fee", damage: "Damage fee", total: "Total due", paid: "Amount paid",
    balance: "Balance due", over: "Overpayment / change due",
    status: "Payment status", unpaid: "Outstanding", settled: "Paid in full",
    issued: "Issued", method: "Fulfilment", address: "Delivery / pickup address",
    customerPhone: "Customer WhatsApp", guarantee: "Guarantee held",
    noGuarantee: "No guarantee recorded", deposit: "Deposit held",
    guaranteeReturn: "Returned after the items are back and inspected.",
    dp: "Down payment received", paidAt: "Payment date", payMethod: "Payment method",
    payInfo: "Payment details", contact: "Questions? Contact us",
    ext: "Includes extension", extDays: "extra day(s)",
    link: "Invoice link",
    note: "Issued with SewaTrack Beta. This invoice was issued electronically and is valid without a signature. Please retain this link for your records.",
    print: "Print / save as PDF", thanks: "Thank you for your business."
  } : {
    invoice: "INVOICE", billedTo: "Ditagihkan kepada", period: "Periode sewa", item: "Uraian",
    unit: "Harga satuan", qty: "Jml", days: "Lama", amount: "Jumlah",
    subtotal: "Subtotal", delivery: "Ongkos kirim", discount: "Diskon",
    late: "Denda keterlambatan", damage: "Biaya kerusakan", total: "Total tagihan",
    paid: "Sudah dibayar", balance: "Sisa tagihan", over: "Kelebihan bayar / kembalian",
    status: "Status pembayaran", unpaid: "Belum lunas", settled: "Lunas",
    issued: "Diterbitkan", method: "Metode pengiriman", address: "Alamat antar / ambil",
    customerPhone: "WhatsApp pelanggan", guarantee: "Jaminan diterima",
    noGuarantee: "Tidak ada jaminan tercatat", deposit: "Deposit dipegang",
    guaranteeReturn: "Dikembalikan setelah barang kembali dan diperiksa.",
    dp: "DP diterima", paidAt: "Tanggal pembayaran", payMethod: "Metode bayar",
    payInfo: "Info pembayaran", contact: "Ada pertanyaan? Hubungi kami",
    ext: "Termasuk perpanjangan", extDays: "hari tambahan",
    link: "Tautan invoice",
    note: "Diterbitkan dengan SewaTrack Beta. Invoice ini diterbitkan secara elektronik dan sah tanpa tanda tangan. Mohon simpan tautan ini sebagai bukti transaksi.",
    print: "Cetak / simpan PDF", thanks: "Terima kasih atas kepercayaan Anda."
  };
  const rp = (n) => "Rp" + Number(n || 0).toLocaleString(en ? "en-US" : "id-ID");
  const fmtDay = (ms) => new Date(ms).toLocaleDateString(en ? "en-GB" : "id-ID",
    { day: "numeric", month: "long", year: "numeric" });
  const issued = fmtDay(row.created_at);
  const lines = (inv.lines || []).map((l) => {
    const comp = l.composition ? `<div class="sub">${escHtml(l.composition)}</div>` : "";
    const unit = l.unitPrice ? rp(l.unitPrice) + (en ? "/day" : "/hari") : "-";
    const days = l.days ? escHtml(l.days) + (en ? " d" : " hari") : "-";
    const detail = [escHtml(l.qty), unit !== "-" ? unit : "", days !== "-" ? days : ""]
      .filter(Boolean).join(" \u00d7 ");
    return `<tr><td class="name">${escHtml(l.name)}${comp}<div class="m-detail">${detail}</div></td>` +
      `<td class="r unit">${unit}</td><td class="c qty">${escHtml(l.qty)}</td>` +
      `<td class="c days">${days}</td><td class="r amt">${rp(l.amount)}</td></tr>`;
  }).join("");
  const sisa = Number(inv.total || 0) - Number(inv.paid || 0);
  const exts = (inv.extensions || []).map((e) =>
    `<div class="sub">${t.ext}: ${escHtml(e.addedDays)} ${t.extDays} (${rp(e.addedCost)})</div>`).join("");
  const payNames = { CASH: en ? "Cash" : "Tunai", TRANSFER: "Transfer", QRIS: "QRIS", OTHER: en ? "Other" : "Lainnya" };
  const payMeta = [
    inv.dpPaid && inv.dpAmount && !(sisa <= 0 && Number(inv.dpAmount) >= Number(inv.total || 0)) ? `<tr><td>${t.dp}</td><td class="r">${rp(inv.dpAmount)}</td></tr>` : "",
    inv.paidAt ? `<tr><td>${t.paidAt}</td><td class="r">${escHtml(fmtDay(inv.paidAt))}</td></tr>` : "",
    inv.paymentMethod ? `<tr><td>${t.payMethod}</td><td class="r">${escHtml(payNames[inv.paymentMethod] || inv.paymentMethod)}</td></tr>` : ""
  ].filter(Boolean).join("");
  const payRows = payMeta
    ? `<tr><td colspan="2" style="border-bottom:0;padding:2px 4px"><div style="border-top:1px solid #999;margin-top:4px"></div></td></tr>` + payMeta
    : "";
  const guaranteeText = inv.guarantee
    ? escHtml(inv.guarantee) + (inv.guaranteeNote ? " - " + escHtml(inv.guaranteeNote) : "") +
      (inv.deposit ? `<br>${t.deposit}: ${rp(inv.deposit)}` : "") + `<div class="sub">${t.guaranteeReturn}</div>`
    : t.noGuarantee;
  const contact = [
    inv.businessPhone ? `WhatsApp: ${escHtml(inv.businessPhone)}` : "",
    inv.businessAddress ? escHtml(inv.businessAddress) : ""
  ].filter(Boolean).join("<br>");
  const url = "https://sewatrack.pages.dev/invoice/?id=" + id;
  const logo = typeof inv.logo === "string" && /^[A-Za-z0-9+/=]+$/.test(inv.logo) && inv.logo.length <= 30000
    ? `<img src="data:image/jpeg;base64,${inv.logo}" alt="" style="width:52px;height:52px;object-fit:cover;border-radius:50%;float:left;margin-right:14px">` : "";
  const html = `<!doctype html><html lang="${en ? "en" : "id"}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>${t.invoice} ${escHtml(inv.code || "")} ${escHtml(inv.business || "")}</title>
<style>body{font-family:Georgia,'Times New Roman',serif;background:#ece7db;color:#111;margin:0;padding:28px 16px}
.sheet{max-width:760px;margin:auto;background:#fff;padding:40px 48px;box-shadow:0 2px 18px rgba(0,0,0,.12)}
.head{display:flex;justify-content:space-between;align-items:flex-start;border-bottom:3px double #111;padding-bottom:18px}
.biz{font-size:24px;font-weight:700;letter-spacing:.02em}.inv{font-size:30px;letter-spacing:.18em;font-weight:700}
.meta{margin-top:16px;display:flex;justify-content:space-between;gap:24px;font-size:14px;line-height:1.6}
.label{font-size:11px;letter-spacing:.14em;text-transform:uppercase;color:#555}
.sub{font-size:12px;color:#555;margin-top:2px}
table{width:100%;border-collapse:collapse;margin:18px 0 6px;font-size:14px;table-layout:fixed}
th{text-align:left;border-top:1px solid #111;border-bottom:1px solid #111;padding:8px 4px;font-size:11px;letter-spacing:.12em;text-transform:uppercase}
td{padding:8px 10px;border-bottom:1px solid #ddd}th{padding:8px 10px}td,th{font-variant-numeric:tabular-nums}.r{text-align:right}.c{text-align:center}th.r{padding-right:calc(10px - .12em)}th.c{padding-left:calc(10px + .12em)}
.totals{margin-left:auto;width:340px;font-size:14px}.totals td{border-bottom:1px solid #eee}
.grand td{border-top:2px solid #111;border-bottom:3px double #111;font-weight:700;font-size:16px}
.section{margin-top:18px;font-size:14px;line-height:1.55}.cols{display:flex;gap:36px}.cols>div{flex:1}
.stamp{display:inline-block;white-space:nowrap;text-align:center;width:fit-content;box-sizing:border-box;border:2px solid ${sisa > 0 ? "#9a6a1c" : "#245c43"};color:${sisa > 0 ? "#9a6a1c" : "#245c43"};padding:4px 16px;letter-spacing:.16em;font-weight:700;transform:rotate(-2deg)}
.m-detail{display:none}
.note{margin-top:22px;font-size:12px;color:#555;line-height:1.55;border-top:1px solid #ddd;padding-top:12px}.note .url{word-break:break-all}
button{margin-top:22px;background:#111;color:#fff;border:0;padding:12px 22px;font-size:14px;cursor:pointer;font-family:inherit}
@media(max-width:640px){body{padding:16px 10px}.sheet{padding:28px 20px}
.head{flex-direction:column;gap:16px}.head>div:last-child{text-align:left!important}.inv{font-size:26px}
.meta{flex-direction:column;gap:14px}.meta>div:last-child{text-align:left!important}
.totals{width:100%}
table.items{font-size:14px;margin-top:14px}
table.items colgroup,table.items tr.head-row{display:none}
table.items,table.items tbody{display:block}
table.items tr{display:flex;align-items:flex-start;gap:16px;padding:12px 0;border-bottom:1px solid #ddd}
table.items td{border-bottom:0;padding:0}
table.items td.name{flex:1 1 auto;min-width:0;font-weight:700}
table.items td.name .sub{font-weight:400;line-height:1.5;margin-top:4px}
table.items td.unit,table.items td.qty,table.items td.days{display:none}
table.items td.amt{flex:0 0 auto;font-weight:700;white-space:nowrap}
.m-detail{display:block;font-size:12px;color:#555;font-weight:400;margin-top:6px}
.cols{flex-direction:column;gap:18px}
.stamp{font-size:13px;padding:4px 12px;letter-spacing:.12em}}
@page{size:A4;margin:11mm}@media print{button{display:none}body{background:#fff;padding:0}.sheet{box-shadow:none;max-width:none;padding:0}}</style></head>
<body><div class="sheet">
<div class="head"><div>${logo}<div class="biz">${escHtml(inv.business || "")}</div>
${contact ? `<div class="sub">${contact}</div>` : ""}</div>
<div style="text-align:right;flex:0 0 auto"><div class="inv">${t.invoice}</div>
<div>${escHtml(inv.code || "")}</div>
<div class="label" style="margin-top:8px">${t.issued}</div><div style="white-space:nowrap">${escHtml(issued)}</div></div></div>
<div class="meta"><div><div class="label">${t.billedTo}</div><strong>${escHtml(inv.customer || "")}</strong>
${inv.customerPhone ? `<div class="sub">${t.customerPhone}: ${escHtml(inv.customerPhone)}</div>` : ""}
${inv.address ? `<div class="sub">${t.address}: ${escHtml(inv.address)}</div>` : ""}</div>
<div style="text-align:right"><div class="label">${t.period}</div>${escHtml(inv.period || "")}
${inv.method ? `<div class="label" style="margin-top:10px">${t.method}</div>${escHtml(inv.method)}` : ""}</div></div>
<table class="items"><colgroup><col style="width:33%"><col style="width:23%"><col style="width:10%"><col style="width:12%"><col style="width:22%"></colgroup><tr class="head-row"><th>${t.item}</th><th class="r">${t.unit}</th><th class="c">${t.qty}</th><th class="c">${t.days}</th><th class="r">${t.amount}</th></tr>${lines}</table>
${exts}
<table class="totals">
<tr><td>${t.subtotal}</td><td class="r">${rp(inv.subtotal)}</td></tr>
${inv.ongkos ? `<tr><td>${t.delivery}</td><td class="r">${rp(inv.ongkos)}</td></tr>` : ""}
${inv.discount ? `<tr><td>${t.discount}</td><td class="r">-${rp(inv.discount)}</td></tr>` : ""}
${inv.lateFee ? `<tr><td>${t.late}</td><td class="r">${rp(inv.lateFee)}</td></tr>` : ""}
${inv.damageFee ? `<tr><td>${t.damage}</td><td class="r">${rp(inv.damageFee)}</td></tr>` : ""}
<tr class="grand"><td>${t.total}</td><td class="r">${rp(inv.total)}</td></tr>
<tr><td>${t.paid}</td><td class="r">${rp(inv.paid)}</td></tr>
${sisa < 0
  ? `<tr><td><strong>${t.over}</strong></td><td class="r"><strong>${rp(-sisa)}</strong></td></tr>`
  : `<tr><td>${t.balance}</td><td class="r">${rp(Math.max(0, sisa))}</td></tr>`}
${payRows}</table>
<div class="section cols"><div><span class="label">${t.status}</span><br><br>
<span class="stamp">${sisa > 0 ? t.unpaid.toUpperCase() : t.settled.toUpperCase()}</span>
${inv.paymentInfo ? `<div style="margin-top:14px"><span class="label">${t.payInfo}</span><br>${escHtml(inv.paymentInfo)}</div>` : ""}</div>
<div><span class="label">${t.guarantee}</span><br>${guaranteeText}</div></div>
<div class="note">${t.note}<br>${t.link}: <span class="url">${escHtml(url)}</span><br>${t.thanks}</div>
<button onclick="window.print()">${t.print}</button>
</div></body></html>`;
  return new Response(html, { headers: {
    "Content-Type": "text/html; charset=utf-8",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "Cache-Control": "no-store",
    "Content-Security-Policy": "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:"
  }});
}

async function listDevices(env, body) {
  const workspace = await authenticateOwner(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  await ensureDeviceTables(env);
  const { results } = await env.DB.prepare(
    "SELECT substr(token_hash, 1, 16) AS id, role, label, created_at, revoked FROM device_tokens WHERE code = ? ORDER BY created_at DESC"
  ).bind(workspace.code).all();
  return json({ ok: true, devices: results });
}

// Master key only: invite creation and key rotation are owner actions.
// A member token must never mint invites or lock the owner out.
async function authenticateMaster(env, code, syncKey) {
  if (typeof code !== "string" || typeof syncKey !== "string") return null;
  const cleanCode = code.trim().toUpperCase();
  if (!/^[A-Z2-9]{8}$/.test(cleanCode)) return null;
  if (syncKey.length < 16 || syncKey.length > 256) return null;
  const row = await env.DB.prepare(
    "SELECT code, key_hash, business_name FROM workspaces WHERE code = ?"
  ).bind(cleanCode).first();
  if (!row) return null;
  const hash = await sha256Hex(syncKey);
  return timingSafeEqual(hash, row.key_hash) ? row : null;
}

// Brute-force guard for code-guessing endpoints: max 20 attempts per
// IP hash per 10 minutes on join, invite-join, and workspace creation.
async function rateLimited(env, request, bucket) {
  try {
    await env.DB.prepare(
      "CREATE TABLE IF NOT EXISTS rate_limits (" +
        "bucket TEXT NOT NULL, ip_hash TEXT NOT NULL, window_start INTEGER NOT NULL, " +
        "count INTEGER NOT NULL, PRIMARY KEY (bucket, ip_hash, window_start))"
    ).run();
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const ipHash = await sha256Hex(ip);
    const windowStart = Math.floor(Date.now() / 600000) * 600000;
    await env.DB.prepare(
      "INSERT INTO rate_limits (bucket, ip_hash, window_start, count) VALUES (?, ?, ?, 1) " +
      "ON CONFLICT(bucket, ip_hash, window_start) DO UPDATE SET count = count + 1"
    ).bind(bucket, ipHash, windowStart).run();
    const row = await env.DB.prepare(
      "SELECT count FROM rate_limits WHERE bucket = ? AND ip_hash = ? AND window_start = ?"
    ).bind(bucket, ipHash, windowStart).first();
    return row && row.count > 20;
  } catch (err) {
    return true; // fail closed on auth endpoints
  }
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
  if (!KINDS.has(rec.kind)) return "kind must be one of item|customer|rental|expense|member|settings|activity";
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
  if (!workspace) {
    try {
      const revoked = await env.DB.prepare(
        "SELECT 1 AS x FROM device_tokens WHERE code = ? AND token_hash = ? AND revoked = 1"
      ).bind(String(body.code || "").trim().toUpperCase(), await sha256Hex(String(body.syncKey || ""))).first();
      if (revoked) return fail(403, "device_revoked");
    } catch (err) { /* table may not exist yet */ }
    return fail(401, "invalid code or syncKey");
  }
  if (!Array.isArray(body.records)) return fail(400, "records must be an array");
  if (body.records.length > MAX_RECORDS_PER_CALL) {
    return fail(400, "at most 2000 records per call");
  }
  for (const rec of body.records) {
    const problem = validateRecord(rec);
    if (problem) return fail(400, problem);
  }

  // A member token is an employee phone, not the owner. It may operate
  // rentals, customers and expenses, but it must never rewrite the shared
  // settings (owner PIN hash lives there), the item catalogue, other
  // members, or its own role and active flag. Unauthorized records are
  // dropped, not rejected, because every client pushes its full local
  // state on each sync and rejecting would break employee sync entirely.
  let incoming = body.records.map((rec) => ({
    ...rec,
    updatedAt: Math.min(rec.updatedAt, Date.now() + 5 * 60 * 1000),
  }));
  if (workspace.authKind === "member") {
    await ensureInviteTables(env);
    const tokenRow = await env.DB.prepare(
      "SELECT member_id FROM member_tokens WHERE code = ? AND token_hash = ? AND revoked = 0"
    ).bind(workspace.code, workspace.tokenHash).first();
    let boundId = tokenRow && tokenRow.member_id ? tokenRow.member_id : null;
    const claimed = typeof body.memberId === "string" && body.memberId.length >= 1 &&
      body.memberId.length <= 128 ? body.memberId : null;
    const memberRow = async (id) => env.DB.prepare(
      "SELECT deleted, data FROM records WHERE code = ? AND kind = 'member' AND id = ?"
    ).bind(workspace.code, id).first();
    if (!boundId && claimed) {
      const existing = await memberRow(claimed);
      let existingRole = null;
      if (existing) {
        try { existingRole = JSON.parse(existing.data).role; } catch { existingRole = null; }
      }
      // A fresh employee token may only claim a brand-new identity,
      // never an existing member record, owner or employee.
      if (!existing) {
        const claim = await env.DB.prepare(
          "UPDATE member_tokens SET member_id = ? WHERE code = ? AND token_hash = ? AND member_id IS NULL"
        ).bind(claimed, workspace.code, workspace.tokenHash).run();
        if (claim.meta && claim.meta.changes === 1) boundId = claimed;
      }
    }
    let boundExisting = null;
    if (boundId) {
      const row = await memberRow(boundId);
      if (row) {
        let data = {};
        try { data = JSON.parse(row.data); } catch { data = {}; }
        boundExisting = { deleted: row.deleted === 1, data };
      }
    }
    const promotedOwner = !!(boundExisting && !boundExisting.deleted &&
      boundExisting.data.role === "OWNER" && boundExisting.data.active !== false);
    if (boundExisting && (boundExisting.deleted || boundExisting.data.active === false)) {
      return fail(403, "member deactivated");
    }
    workspace.promotedOwner = promotedOwner;
    incoming = [];
    for (const rec of body.records) {
      if ((rec.kind === "settings" || rec.kind === "item" || rec.kind === "activity") && !promotedOwner) continue;
      if ((rec.kind === "customer" || rec.kind === "expense") && rec.deleted && !promotedOwner) continue;
      if (rec.kind === "rental" && rec.deleted && !promotedOwner) continue;
      if (rec.kind === "member") {
        if (!boundId || rec.id !== boundId) continue;
        // Role, active and deleted are owner-controlled. The employee
        // phone may refresh its own name, phone and last seen only.
        const keepDeleted = boundExisting ? boundExisting.deleted : false;
        incoming.push({
          ...rec,
          deleted: keepDeleted,
          data: {
            ...rec.data,
            id: boundId,
            role: boundExisting && boundExisting.data.role ? boundExisting.data.role : "EMPLOYEE",
            active: boundExisting ? boundExisting.data.active !== false : true,
            deleted: keepDeleted,
          },
        });
        continue;
      }
      incoming.push(rec);
    }
  }

  if (incoming.length > 0) {
    const upsert = env.DB.prepare(
      "INSERT INTO records (code, kind, id, updated_at, deleted, data, server_at) " +
        "VALUES (?, ?, ?, ?, ?, ?, ?) " +
        "ON CONFLICT (code, kind, id) DO UPDATE SET " +
        "updated_at = excluded.updated_at, deleted = excluded.deleted, " +
        "data = excluded.data, server_at = excluded.server_at " +
        "WHERE excluded.updated_at > records.updated_at"
    );
    await env.DB.batch(
      incoming.map((rec) =>
        upsert.bind(
          workspace.code,
          rec.kind,
          rec.id,
          rec.updatedAt,
          rec.deleted ? 1 : 0,
          JSON.stringify(rec.data),
          Date.now()
        )
      )
    );

    // Keep the workspace display name in step with the newest settings record.
    if (incoming.some((r) => r.kind === "settings")) {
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

  // Delta pull: clients send their cursor, only newer records return.
  // One millisecond of overlap is harmless, merge is idempotent.
  await env.DB.prepare(
    "UPDATE records SET server_at = updated_at WHERE code = ? AND server_at = 0"
  ).bind(workspace.code).run();
  const since = typeof body.since === "number" && body.since > 0 ? body.since - 1 : 0;
  // Prune tombstones older than 90 days so history cannot grow forever.
  await env.DB.prepare(
    "DELETE FROM records WHERE code = ? AND deleted = 1 AND server_at > 0 AND server_at < ?"
  ).bind(workspace.code, Date.now() - 90 * 24 * 3600 * 1000).run();
  const { results } = await env.DB.prepare(
    "SELECT kind, id, updated_at, deleted, data, server_at FROM records " +
    "WHERE code = ? AND server_at > ? ORDER BY server_at LIMIT 5000"
  ).bind(workspace.code, since).all();
  const visible = workspace.authKind === "member" && !workspace.promotedOwner
    ? results.filter((row) => row.kind !== "activity")
    : results;
  const records = visible.map((row) => {
    const data = JSON.parse(row.data);
    if (workspace.authKind === "member" && !workspace.promotedOwner && row.kind === "settings") {
      delete data.ownerPinHash;
    }
    return {
    kind: row.kind,
    id: row.id,
    updatedAt: row.updated_at,
      deleted: row.deleted === 1,
      data,
    };
  });
  const hasMore = results.length >= 5000;
  const cursor = hasMore ? results[results.length - 1].server_at : Date.now() - 5000;
  return json({ records, serverTime: Date.now(), cursor, hasMore });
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
  const current = await env.APP_KV.get("app:latest", "json");
  if (current && versionCode < current.versionCode) {
    return fail(409, "version rollback refused");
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

async function ensureInviteTables(env) {
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS invites (invite_hash TEXT PRIMARY KEY, code TEXT, token_hash TEXT, expires_at INTEGER, used INTEGER DEFAULT 0)"
  ).run();
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS member_tokens (token_hash TEXT PRIMARY KEY, code TEXT, created_at INTEGER, revoked INTEGER DEFAULT 0)"
  ).run();
  try {
    await env.DB.prepare("ALTER TABLE member_tokens ADD COLUMN member_id TEXT").run();
  } catch (err) { /* column already exists */ }
}

async function createInvite(env, body) {
  const workspace = await authenticateMaster(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  await ensureInviteTables(env);
  const invite = randomCode();
  const token = randomSyncKey();
  await env.DB.prepare(
    "INSERT INTO invites (invite_hash, code, token_hash, expires_at, used) VALUES (?, ?, ?, ?, 0)"
  ).bind(await sha256Hex(invite), workspace.code, await sha256Hex(token),
    Date.now() + 24 * 3600 * 1000).run();
  // The token itself is only revealed to the joining phone, once.
  await env.DB.prepare(
    "INSERT INTO member_tokens (token_hash, code, created_at, revoked) VALUES (?, ?, ?, 0)"
  ).bind(await sha256Hex(token), workspace.code, Date.now()).run();
  // Stash the token encrypted-at-rest is overkill here; store it in the
  // invite row payload column via a second table keyed by invite hash.
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS invite_tokens (invite_hash TEXT PRIMARY KEY, token TEXT)"
  ).run();
  await env.DB.prepare(
    "INSERT INTO invite_tokens (invite_hash, token) VALUES (?, ?)"
  ).bind(await sha256Hex(invite), await encryptWith(invite, token)).run();
  return json({ ok: true, invite, expiresInHours: 24 });
}

async function joinInvite(env, body) {
  const invite = typeof body.invite === "string" ? body.invite.trim().toUpperCase() : "";
  if (!/^[A-Z2-9]{8}$/.test(invite)) return fail(400, "invalid invite code");
  await ensureInviteTables(env);
  const inviteHash = await sha256Hex(invite);
  const row = await env.DB.prepare(
    "SELECT code, expires_at, used FROM invites WHERE invite_hash = ?"
  ).bind(inviteHash).first();
  if (!row || row.used || row.expires_at < Date.now()) {
    return fail(401, "invite expired or already used");
  }
  const tokenRow = await env.DB.prepare(
    "SELECT token FROM invite_tokens WHERE invite_hash = ?"
  ).bind(inviteHash).first();
  if (!tokenRow) return fail(401, "invite expired or already used");
  const claim = await env.DB.prepare(
    "UPDATE invites SET used = 1 WHERE invite_hash = ? AND used = 0 AND expires_at > ?"
  ).bind(inviteHash, Date.now()).run();
  if (!claim.meta || claim.meta.changes !== 1) {
    return fail(401, "invite expired or already used");
  }
  await env.DB.prepare("DELETE FROM invite_tokens WHERE invite_hash = ?").bind(inviteHash).run();
  const workspace = await env.DB.prepare(
    "SELECT business_name FROM workspaces WHERE code = ?"
  ).bind(row.code).first();
  return json({
    ok: true, code: row.code, syncKey: tokenRow.token.includes(".") ? await decryptWith(invite, tokenRow.token) : tokenRow.token,
    businessName: workspace ? workspace.business_name : ""
  });
}


// ---- Email accounts -------------------------------------------------------
// The workspace sync key is stored encrypted with a key derived from the
// account password (and separately from a one-time recovery code), so the
// server never holds it in plaintext and sign-in can hand it back.

function b64(bytes) {
  return btoa(String.fromCharCode(...new Uint8Array(bytes)));
}
function unb64(text) {
  return Uint8Array.from(atob(text), (c) => c.charCodeAt(0));
}

async function deriveKey(secret, salt, iterations = 100000) {
  const material = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(secret), "PBKDF2", false, ["deriveKey"]
  );
  return crypto.subtle.deriveKey(
    { name: "PBKDF2", salt, iterations, hash: "SHA-256" },
    material, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]
  );
}

async function encryptWith(secret, plaintext) {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const key = await deriveKey(secret, salt, 100000);
  const cipher = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv }, key, new TextEncoder().encode(plaintext)
  );
  return ["v2", b64(salt), b64(iv), b64(cipher)].join(".");
}

async function decryptWith(secret, packed) {
  const parts = packed.split(".");
  const v2 = parts[0] === "v2";
  const [salt, iv, cipher] = (v2 ? parts.slice(1) : parts).map(unb64);
  const key = await deriveKey(secret, salt, v2 ? 100000 : 100000);
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv }, key, cipher);
  return new TextDecoder().decode(plain);
}

async function ensureUsers(env) {
  await env.DB.prepare(
    "CREATE TABLE IF NOT EXISTS users (email TEXT PRIMARY KEY, code TEXT, pass_hash TEXT, key_enc TEXT, recovery_hash TEXT, recovery_enc TEXT, created_at INTEGER)"
  ).run();
}

function validEmail(email) {
  return typeof email === "string" && /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim());
}

async function signup(env, body) {
  const email = validEmail(body.email) ? body.email.trim().toLowerCase() : "";
  const password = typeof body.password === "string" ? body.password : "";
  const businessName = typeof body.businessName === "string" ? body.businessName.trim() : "";
  if (!email) return fail(400, "email tidak valid");
  if (password.length < 8) return fail(400, "password minimal 8 karakter");
  if (!businessName) return fail(400, "nama usaha wajib diisi");
  await ensureUsers(env);
  const existing = await env.DB.prepare("SELECT email FROM users WHERE email = ?").bind(email).first();
  if (existing) return fail(409, "email sudah terdaftar, silakan sign in");
  const created = await createWorkspace(env, { businessName });
  const data = await created.clone().json();
  if (!data.code) return created;
  const recovery = randomCode() + "-" + randomCode();
  await env.DB.prepare(
    "INSERT INTO users (email, code, pass_hash, key_enc, recovery_hash, recovery_enc, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)"
  ).bind(
    email, data.code, "",
    await encryptWith(password, data.syncKey),
    await sha256Hex("rc:" + recovery),
    await encryptWith(recovery, data.syncKey),
    Date.now()
  ).run();
  return json({ ok: true, code: data.code, syncKey: data.syncKey, businessName, recovery }, 201);
}

async function signin(env, body) {
  const email = validEmail(body.email) ? body.email.trim().toLowerCase() : "";
  const password = typeof body.password === "string" ? body.password : "";
  if (!email || !password) return fail(400, "email dan password wajib diisi");
  await ensureUsers(env);
  const user = await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email).first();
  if (!user) return fail(401, "email atau password salah");
  let syncKey;
  try {
    syncKey = await decryptWith(password, user.key_enc);
  } catch {
    return fail(401, "email atau password salah");
  }
  if (user.pass_hash) {
    await env.DB.prepare("UPDATE users SET pass_hash = ? WHERE email = ?")
      .bind("", email).run().catch(() => {});
  }
  const workspace = await env.DB.prepare(
    "SELECT business_name FROM workspaces WHERE code = ?"
  ).bind(user.code).first();
  return json({
    ok: true, code: user.code, syncKey,
    businessName: workspace ? workspace.business_name : ""
  });
}

// Link an existing workspace (phone already authenticated) to an email.
async function linkEmail(env, body) {
  // Master key only: a member token must not overwrite the email account
  // that recovers the workspace, or downgrade it to an employee token.
  const workspace = await authenticateMaster(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  const email = validEmail(body.email) ? body.email.trim().toLowerCase() : "";
  const password = typeof body.password === "string" ? body.password : "";
  if (!email) return fail(400, "email tidak valid");
  if (password.length < 8) return fail(400, "password minimal 8 karakter");
  await ensureUsers(env);
  const existing = await env.DB.prepare("SELECT code FROM users WHERE email = ?").bind(email).first();
  if (existing && existing.code !== workspace.code) {
    return fail(409, "email sudah terhubung ke usaha lain");
  }
  const recovery = randomCode() + "-" + randomCode();
  await env.DB.prepare(
    "INSERT INTO users (email, code, pass_hash, key_enc, recovery_hash, recovery_enc, created_at) VALUES (?, ?, ?, ?, ?, ?, ?) " +
    "ON CONFLICT(email) DO UPDATE SET pass_hash = excluded.pass_hash, key_enc = excluded.key_enc, recovery_hash = excluded.recovery_hash, recovery_enc = excluded.recovery_enc"
  ).bind(
    email, workspace.code, "",
    await encryptWith(password, body.syncKey),
    await sha256Hex("rc:" + recovery),
    await encryptWith(recovery, body.syncKey),
    Date.now()
  ).run();
  return json({ ok: true, recovery });
}

// Delete a workspace and every record in it. Master key only.
async function deleteWorkspace(env, body) {
  const workspace = await authenticateMaster(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  if (body.confirm !== "HAPUS") return fail(400, "confirm must be HAPUS");
  await env.DB.prepare(
    "DELETE FROM invite_tokens WHERE invite_hash IN (SELECT invite_hash FROM invites WHERE code = ?)"
  ).bind(workspace.code).run().catch(() => {});
  for (const table of ["records", "member_tokens", "invites", "users", "wa_jobs"]) {
    await env.DB.prepare(`DELETE FROM ${table} WHERE code = ?`)
      .bind(workspace.code).run().catch(() => {});
  }
  await env.DB.prepare("DELETE FROM workspaces WHERE code = ?")
    .bind(workspace.code).run();
  return json({ ok: true, deleted: workspace.code });
}

async function recover(env, body) {
  const email = validEmail(body.email) ? body.email.trim().toLowerCase() : "";
  const recovery = typeof body.recovery === "string" ? body.recovery.trim().toUpperCase() : "";
  const password = typeof body.password === "string" ? body.password : "";
  if (!email || !recovery) return fail(400, "email dan kode pemulihan wajib diisi");
  if (password.length < 8) return fail(400, "password baru minimal 8 karakter");
  await ensureUsers(env);
  const user = await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email).first();
  if (!user || !timingSafeEqual(await sha256Hex("rc:" + recovery), user.recovery_hash)) {
    return fail(401, "email atau kode pemulihan salah");
  }
  const syncKey = await decryptWith(recovery, user.recovery_enc);
  const newRecovery = randomCode() + "-" + randomCode();
  await env.DB.prepare(
    "UPDATE users SET pass_hash = ?, key_enc = ?, recovery_hash = ?, recovery_enc = ? WHERE email = ?"
  ).bind(
    "",
    await encryptWith(password, syncKey),
    await sha256Hex("rc:" + newRecovery),
    await encryptWith(newRecovery, syncKey),
    email
  ).run();
  const workspace = await env.DB.prepare(
    "SELECT business_name FROM workspaces WHERE code = ?"
  ).bind(user.code).first();
  return json({
    ok: true, code: user.code, syncKey, recovery: newRecovery,
    businessName: workspace ? workspace.business_name : ""
  });
}

async function rotate(env, body) {
  const workspace = await authenticateMaster(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  const syncKey = randomSyncKey();
  await env.DB.prepare("UPDATE workspaces SET key_hash = ? WHERE code = ?")
    .bind(await sha256Hex(syncKey), workspace.code).run();
  await ensureInviteTables(env);
  await env.DB.prepare("UPDATE member_tokens SET revoked = 1 WHERE code = ?")
    .bind(workspace.code).run().catch(() => {});
  await env.DB.prepare("UPDATE invites SET used = 1 WHERE code = ?")
    .bind(workspace.code).run().catch(() => {});
  await env.DB.prepare("DELETE FROM users WHERE code = ?")
    .bind(workspace.code).run().catch(() => {});
  await env.DB.prepare("UPDATE device_tokens SET revoked = 1 WHERE code = ?")
    .bind(workspace.code).run().catch(() => {});
  await env.DB.prepare("UPDATE recovery_codes SET used = 1 WHERE code = ?")
    .bind(workspace.code).run().catch(() => {});
  return json({ ok: true, syncKey });
}

async function join(env, body) {
  const workspace = await authenticate(env, body.code, body.syncKey);
  if (!workspace) return fail(401, "invalid code or syncKey");
  return json({ ok: true, businessName: workspace.business_name });
}



export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (request.method === "OPTIONS") return json({ ok: true });
      if (url.pathname.startsWith("/auth-callback") && request.method === "GET") {
        // Browsers often block a direct https to custom-scheme redirect.
        // This page hands the token fragment to the app with a user tap.
        const html = `<!doctype html><html lang="id"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>SewaTrack</title></head>
<body style="font-family:sans-serif;background:#f6f1e7;color:#1d2a24;text-align:center;padding:48px 24px">
<h1>Login berhasil</h1>
<p>Ketuk tombol di bawah untuk kembali ke aplikasi SewaTrack.</p>
<p><a id="open" href="#" style="display:inline-block;background:#1f5c46;color:#fff;
padding:16px 28px;border-radius:14px;text-decoration:none;font-weight:700">
Buka SewaTrack</a></p>
<script>
var target = "sewatrack://auth-callback" + window.location.search + window.location.hash;
document.getElementById("open").href = target;
var params = new URLSearchParams(window.location.hash.slice(1));
var query = new URLSearchParams(window.location.search);
var handoff = query.get("handoff") || window.location.pathname.split("/").pop();
var token = params.get("access_token");
function go(){ window.location.href = target; }
if (handoff && token) {
  fetch("/auth-handoff", {
    method: "POST", keepalive: true,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ handoff: handoff, token: token })
  }).then(function(){ setTimeout(go, 400); })
    .catch(function(){ setTimeout(go, 400); });
} else {
  setTimeout(go, 900);
}
</script></body></html>`;
        return new Response(html, {
          headers: {
            "Content-Type": "text/html; charset=utf-8",
            "X-Content-Type-Options": "nosniff",
            "Referrer-Policy": "no-referrer",
            "Cache-Control": "no-store",
            "Content-Security-Policy": "default-src 'none'; script-src 'unsafe-inline'",
          }
        });
      }
      if (url.pathname.startsWith("/i/") && request.method === "GET") {
        return invoicePage(env, url.pathname.slice(3).toLowerCase());
      }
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
      const routes = {
        "/v1/workspaces": createWorkspace,
        "/v1/sync": sync,
        "/v1/join": join,
        "/v1/rotate": rotate,
        "/v1/invite": createInvite,
        "/v1/invite-join": joinInvite,
        "/v1/recover": recover,
        "/v1/delete-workspace": deleteWorkspace,
        "/v1/device-token": deviceToken,
        "/v1/recovery-code": recoveryCode,
        "/v1/redeem-recovery": redeemRecovery,
        "/v1/revoke-device": revokeDevice,
        "/v1/devices": listDevices,
        "/v1/invoice": createInvoice,
      };
      const handler = routes[url.pathname];
      if (!handler) return fail(404, "not found");
      if (request.method !== "POST") return fail(405, "method not allowed");
      await ensureSchema(env);
      if (["/v1/workspaces", "/v1/join", "/v1/invite-join", "/v1/recover", "/v1/rotate", "/v1/delete-workspace", "/v1/redeem-recovery"]
          .includes(url.pathname) &&
          await rateLimited(env, request, url.pathname)) {
        return fail(429, "too many attempts, try again later");
      }
      const { value, error } = await readJsonBody(request);
      if (error) return fail(400, error);
      return await handler(env, value, request);
    } catch (err) {
      console.error("sewa-track-sync error", err);
      return fail(500, "internal error");
    }
  },
};
