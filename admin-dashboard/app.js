let apiBase = "http://localhost:8080";
let adminToken = "";

const el = (id) => document.getElementById(id);

async function apiFetch(path, options = {}) {
  const res = await fetch(`${apiBase}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${adminToken}`,
      ...(options.headers || {}),
    },
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

async function loadOverview() {
  const data = await apiFetch("/api/admin/overview");
  el("kpiUsers").textContent = data.stats.usersCount;
  el("kpiReports").textContent = data.stats.reportsCount;
  el("kpiDir").textContent = data.stats.directoryCount;
  el("kpiPeers").textContent = data.stats.activeWsPeers;
  el("aiProviderSelect").value = data.systemConfig.aiProvider;
  el("screenThreshold").value = data.systemConfig.callScreeningThreshold;
  el("turnInput").value = data.systemConfig.turnServerUrl || "";
  el("errorLogBox").textContent = data.recentErrors.length
    ? JSON.stringify(data.recentErrors, null, 2)
    : "No runtime errors.";
  el("auditLogBox").textContent = data.auditLogs.length
    ? JSON.stringify(data.auditLogs, null, 2)
    : "No audit records yet.";

  const repData = await apiFetch("/api/admin/reports");
  el("reportsList").innerHTML = repData.reports.length
    ? repData.reports.map((r) => `<div class="card"><strong>${r.normalizedNumber}</strong> — ${r.category} (${r.notes || ""})</div>`).join("")
    : "<p>No spam reports in queue.</p>";
}

el("connectBtn").addEventListener("click", async () => {
  apiBase = el("backendUrl").value.trim().replace(/\/$/, "");
  adminToken = el("adminToken").value.trim();
  el("loginError").textContent = "";
  try {
    await loadOverview();
    el("loginGate").classList.add("hidden");
    el("dashboard").classList.remove("hidden");
  } catch (err) {
    el("loginError").textContent = err.message;
  }
});

el("logoutBtn").addEventListener("click", () => {
  adminToken = "";
  el("dashboard").classList.add("hidden");
  el("loginGate").classList.remove("hidden");
});

el("langToggleBtn").addEventListener("click", () => {
  const html = document.documentElement;
  const isRtl = html.dir === "rtl";
  html.dir = isRtl ? "ltr" : "rtl";
  html.lang = isRtl ? "en" : "ar";
});

document.querySelectorAll(".nav-btn").forEach((btn) => {
  btn.addEventListener("click", () => {
    document.querySelectorAll(".nav-btn").forEach((b) => b.classList.remove("active"));
    document.querySelectorAll(".tab-panel").forEach((p) => p.classList.remove("active"));
    btn.classList.add("active");
    el(`tab-${btn.dataset.tab}`).classList.add("active");
  });
});

el("saveDirBtn").addEventListener("click", async () => {
  await apiFetch("/api/admin/caller-directory", {
    method: "POST",
    body: JSON.stringify({
      normalizedNumber: el("dirNumber").value.trim(),
      verifiedName: el("dirName").value.trim(),
      category: el("dirCategory").value,
      trustScore: Number(el("dirScore").value),
      verified: true,
    }),
  });
  await loadOverview();
});

el("saveConfigBtn").addEventListener("click", async () => {
  await apiFetch("/api/admin/system-config", {
    method: "PATCH",
    body: JSON.stringify({
      aiProvider: el("aiProviderSelect").value,
      callScreeningThreshold: Number(el("screenThreshold").value),
      turnServerUrl: el("turnInput").value.trim(),
    }),
  });
  await loadOverview();
});

el("sendNoticeBtn").addEventListener("click", async () => {
  await apiFetch("/api/admin/notifications", {
    method: "POST",
    body: JSON.stringify({
      title: el("noticeTitle").value.trim(),
      body: el("noticeBody").value.trim(),
    }),
  });
  await loadOverview();
});
