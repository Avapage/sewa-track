// SewaTrack WhatsApp gateway.
//
// Links to the owner's WhatsApp as a companion device (same mechanism as
// WhatsApp Web) and sends due reminder jobs queued on the sync Worker.
// This is what makes reminder sending truly automatic and free: no paid
// WhatsApp Business API, and the phone can be locked or off.
//
// Secrets: the publish secret is read from ../signing/publish-secret.txt
// (gitignored). The WhatsApp session lives in ./auth (gitignored). Neither
// is ever committed or printed.

const fs = require("fs");
const path = require("path");
const pino = require("pino");
const QRCode = require("qrcode");
const { HttpsProxyAgent } = require("https-proxy-agent");
const {
  default: makeWASocket,
  useMultiFileAuthState,
  DisconnectReason,
  fetchLatestBaileysVersion,
} = require("@whiskeysockets/baileys");

const BASE = "https://sewa-track-sync.taatpribadi600.workers.dev";
const SECRET = fs
  .readFileSync(path.join(__dirname, "..", "signing", "publish-secret.txt"), "utf8")
  .trim();
const QR_PNG = path.join(__dirname, "..", "..", "your_files", "SewaTrack-WA-link-qr.png");
const STATUS_FILE = path.join(__dirname, "status.json");

let sock = null;
let connected = false;
let sending = false;

function writeStatus(extra) {
  try {
    fs.writeFileSync(
      STATUS_FILE,
      JSON.stringify({ connected, at: new Date().toISOString(), ...extra }, null, 2)
    );
  } catch {}
}

function normalizeWa(phone) {
  let digits = String(phone || "").replace(/[^0-9]/g, "");
  if (digits.startsWith("0")) digits = "62" + digits.slice(1);
  return digits;
}

async function api(pathname, options = {}) {
  const res = await fetch(BASE + pathname, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      "X-Publish-Secret": SECRET,
      ...(options.headers || {}),
    },
  });
  if (!res.ok) throw new Error(pathname + " answered " + res.status);
  return res.json();
}

async function pollJobs() {
  if (!connected || !sock || sending) return;
  sending = true;
  try {
    const { jobs } = await api("/v1/wa/due");
    const acked = [];
    for (const job of jobs || []) {
      const jid = normalizeWa(job.owner_wa) + "@s.whatsapp.net";
      await sock.sendMessage(jid, { text: job.text });
      acked.push(job.id);
      console.log("sent reminder job", job.id.slice(0, 8), "due", new Date(job.at_ms).toISOString());
    }
    if (acked.length) {
      await api("/v1/wa/ack", { method: "POST", body: JSON.stringify({ ids: acked }) });
    }
  } catch (err) {
    console.error("poll failed:", err.message);
  } finally {
    sending = false;
  }
}

async function start() {
  const { state, saveCreds } = await useMultiFileAuthState(path.join(__dirname, "auth"));
  const { version } = await fetchLatestBaileysVersion().catch(() => ({ version: undefined }));
  const proxyUrl = process.env.https_proxy || process.env.HTTPS_PROXY;
  sock = makeWASocket({
    version,
    auth: state,
    logger: pino({ level: "silent" }),
    agent: proxyUrl ? new HttpsProxyAgent(proxyUrl) : undefined,
    browser: ["SewaTrack Reminder", "Chrome", "1.0.0"],
    markOnlineOnConnect: false,
  });

  sock.ev.on("creds.update", saveCreds);
  sock.ev.on("connection.update", async (update) => {
    const { connection, lastDisconnect, qr } = update;
    if (qr) {
      connected = false;
      writeStatus({ waitingForScan: true });
      try {
        fs.mkdirSync(path.dirname(QR_PNG), { recursive: true });
        await QRCode.toFile(QR_PNG, qr, { width: 720, margin: 2 });
        console.log("QR written, waiting for scan");
      } catch (err) {
        console.error("QR write failed:", err.message);
      }
    }
    if (connection === "open") {
      connected = true;
      writeStatus({ waitingForScan: false });
      console.log("WhatsApp connected as companion device");
      pollJobs();
    }
    if (connection === "close") {
      connected = false;
      const code = lastDisconnect?.error?.output?.statusCode;
      writeStatus({ waitingForScan: code === DisconnectReason.loggedOut });
      console.log("connection closed, status", code);
      if (code !== DisconnectReason.loggedOut) {
        setTimeout(start, 5000);
      } else {
        console.log("logged out: delete auth/ and restart to link again");
        setTimeout(start, 60000);
      }
    }
  });
}

setInterval(pollJobs, 30000);
writeStatus({ waitingForScan: true });
start().catch((err) => {
  console.error("gateway start failed:", err.message);
  process.exit(1);
});
