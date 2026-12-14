const http = require("node:http");
const path = require("node:path");
const express = require("express");
const cors = require("cors");
const { WebSocketServer } = require("ws");

const PORT = Number(process.env.PORT || 8080);
const ADMIN_TOKEN = process.env.NEGM_ADMIN_SECRET || "";
const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "ai-studio-android-negmconn-01176e6c-3d5e-4c9a-b520-994a9bdc2834";

// Optional Firebase Admin initialization when GOOGLE_APPLICATION_CREDENTIALS or service account is set
let firestore = null;
let firebaseAuth = null;
try {
  const admin = require("firebase-admin");
  if (process.env.GOOGLE_APPLICATION_CREDENTIALS || process.env.FIREBASE_CONFIG) {
    admin.initializeApp();
    firestore = admin.firestore();
    firestore.settings({ databaseId: DATABASE_ID });
    firebaseAuth = admin.auth();
  }
} catch (err) {
  console.warn("[Backend] firebase-admin running in standalone signaling mode:", err.message);
}

const app = express();
app.use(cors());
app.use(express.json({ limit: "1mb" }));

// Sliding-window Rate Limiter
const rateWindowMs = 60_000;
const maxRequestsPerWindow = 120;
const ipHits = new Map();

function rateLimiter(req, res, next) {
  const ip = req.ip || req.socket.remoteAddress || "unknown";
  const now = Date.now();
  const entry = ipHits.get(ip) || { count: 0, resetAt: now + rateWindowMs };
  if (now > entry.resetAt) {
    entry.count = 0;
    entry.resetAt = now + rateWindowMs;
  }
  entry.count += 1;
  ipHits.set(ip, entry);
  if (entry.count > maxRequestsPerWindow) {
    return res.status(429).json({ error: "Rate limit exceeded. Try again shortly." });
  }
  next();
}

app.use(rateLimiter);

// System state & telemetry
const errorLog = [];
const auditLogs = [];
const systemConfig = {
  aiProvider: "firebase_ai_logic",
  fallbackModel: "gemini-3.5-flash-lite",
  rateLimitPerMinute: maxRequestsPerWindow,
  callScreeningThreshold: 5,
  stunServers: ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"],
  turnServerUrl: process.env.NEGM_TURN_URL || ""
};

// Error monitoring middleware helper
function recordError(source, error) {
  errorLog.unshift({
    id: `err_${Date.now()}`,
    source,
    message: error?.message || String(error),
    timestamp: new Date().toISOString()
  });
  if (errorLog.length > 100) errorLog.pop();
}

// Strict Admin RBAC Guard
async function requireAdmin(req, res, next) {
  const authHeader = req.headers.authorization || "";
  const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!token) {
    return res.status(401).json({ error: "Admin authentication required." });
  }

  if (ADMIN_TOKEN && token === ADMIN_TOKEN) {
    req.adminActor = "env-admin";
    return next();
  }

  if (firebaseAuth && firestore) {
    try {
      const decoded = await firebaseAuth.verifyIdToken(token);
      const adminDoc = await firestore.collection("admins").doc(decoded.uid).get();
      if (adminDoc.exists || (decoded.email_verified && decoded.email === "nwemo8373@gmail.com")) {
        req.adminActor = decoded.email || decoded.uid;
        return next();
      }
    } catch (err) {
      recordError("requireAdmin", err);
    }
  }
  return res.status(403).json({ error: "Forbidden: Admin privileges required." });
}

// Public Health & WebRTC ICE Config
app.get("/health", (_req, res) => {
  res.json({
    status: "ok",
    service: "NEGM CONNECT Signaling & Admin API",
    uptimeSeconds: Math.round(process.uptime()),
    activePeers: activePeers.size,
    firestoreConnected: Boolean(firestore),
    timestamp: new Date().toISOString()
  });
});

app.get("/api/voip/ice-config", (_req, res) => {
  const iceServers = systemConfig.stunServers.map((url) => ({ urls: url }));
  if (systemConfig.turnServerUrl) {
    iceServers.push({
      urls: systemConfig.turnServerUrl,
      username: process.env.NEGM_TURN_USERNAME || "",
      credential: process.env.NEGM_TURN_CREDENTIAL || ""
    });
  }
  res.json({ iceServers });
});

// Protected Admin APIs
app.get("/api/admin/overview", requireAdmin, async (_req, res) => {
  try {
    let usersCount = 0;
    let reportsCount = 0;
    let directoryCount = 0;
    if (firestore) {
      const [uSnap, rSnap, dSnap] = await Promise.all([
        firestore.collection("users").count().get(),
        firestore.collection("spam_reports").count().get(),
        firestore.collection("caller_directory").count().get()
      ]);
      usersCount = uSnap.data().count;
      reportsCount = rSnap.data().count;
      directoryCount = dSnap.data().count;
    }
    res.json({
      stats: {
        usersCount,
        reportsCount,
        directoryCount,
        activeWsPeers: activePeers.size,
        recentErrors: errorLog.length
      },
      systemConfig,
      recentErrors: errorLog.slice(0, 15),
      auditLogs: auditLogs.slice(0, 30)
    });
  } catch (err) {
    recordError("admin_overview", err);
    res.status(500).json({ error: "Failed to load admin overview" });
  }
});

app.get("/api/admin/reports", requireAdmin, async (_req, res) => {
  if (!firestore) return res.json({ reports: [] });
  try {
    const snap = await firestore.collection("spam_reports").orderBy("createdAt", "desc").limit(50).get();
    res.json({ reports: snap.docs.map((d) => ({ id: d.id, ...d.data() })) });
  } catch (err) {
    recordError("admin_reports", err);
    res.status(500).json({ error: "Unable to query reports" });
  }
});

app.post("/api/admin/caller-directory", requireAdmin, async (req, res) => {
  const { normalizedNumber, verifiedName, category, trustScore, verified } = req.body || {};
  if (!normalizedNumber || !verifiedName) {
    return res.status(400).json({ error: "normalizedNumber and verifiedName are required" });
  }
  auditLogs.unshift({
    id: `aud_${Date.now()}`,
    actor: req.adminActor,
    action: "UPSERT_CALLER_DIRECTORY",
    target: normalizedNumber,
    timestamp: new Date().toISOString()
  });
  if (firestore) {
    const admin = require("firebase-admin");
    await firestore.collection("caller_directory").doc(normalizedNumber).set({
      normalizedNumber,
      verifiedName,
      category: category || "BUSINESS",
      trustScore: Number(trustScore ?? 85),
      spamReportCount: 0,
      verified: Boolean(verified),
      sourceLabel: "Admin Verified Registry",
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    }, { merge: true });
  }
  res.json({ ok: true });
});

app.patch("/api/admin/system-config", requireAdmin, (req, res) => {
  const { aiProvider, callScreeningThreshold, turnServerUrl } = req.body || {};
  if (aiProvider) systemConfig.aiProvider = String(aiProvider);
  if (typeof callScreeningThreshold === "number") {
    systemConfig.callScreeningThreshold = callScreeningThreshold;
  }
  if (typeof turnServerUrl === "string") {
    systemConfig.turnServerUrl = turnServerUrl.trim();
  }
  auditLogs.unshift({
    id: `aud_${Date.now()}`,
    actor: req.adminActor,
    action: "UPDATE_SYSTEM_CONFIG",
    target: JSON.stringify(systemConfig),
    timestamp: new Date().toISOString()
  });
  res.json({ ok: true, systemConfig });
});

app.post("/api/admin/notifications", requireAdmin, (req, res) => {
  const { title, body } = req.body || {};
  if (!title || !body) return res.status(400).json({ error: "title and body required" });
  auditLogs.unshift({
    id: `aud_${Date.now()}`,
    actor: req.adminActor,
    action: "BROADCAST_NOTIFICATION",
    target: title,
    timestamp: new Date().toISOString()
  });
  for (const ws of activePeers.values()) {
    if (ws.readyState === 1) {
      ws.send(JSON.stringify({ type: "system_notice", title, body }));
    }
  }
  res.json({ ok: true, deliveredToPeers: activePeers.size });
});

// Serve Admin Web Dashboard static files
app.use("/admin", express.static(path.join(__dirname, "..", "admin-dashboard")));

const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: "/ws" });
const activePeers = new Map();

wss.on("connection", (ws) => {
  let peerUid = null;
  ws.on("message", (raw) => {
    try {
      const msg = JSON.parse(raw.toString());
      if (msg.type === "register" && msg.userId) {
        peerUid = String(msg.userId);
        activePeers.set(peerUid, ws);
        ws.send(JSON.stringify({ type: "registered", userId: peerUid }));
        return;
      }
      if (msg.targetUserId && activePeers.has(msg.targetUserId)) {
        const target = activePeers.get(msg.targetUserId);
        if (target && target.readyState === 1) {
          target.send(JSON.stringify({ ...msg, from: peerUid }));
        }
      }
    } catch (err) {
      recordError("ws_message", err);
    }
  });
  ws.on("close", () => {
    if (peerUid) activePeers.delete(peerUid);
  });
});

if (require.main === module) {
  server.listen(PORT, () => {
    console.log(`NEGM CONNECT Backend & Signaling listening on port ${PORT}`);
  });
}

module.exports = { app, server };
