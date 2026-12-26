// Warehouse Fulfillment - debug environment UI. Part of the dev tooling - DO NOT EDIT.
"use strict";

const $ = (id) => document.getElementById(id);
const esc = (v) => String(v ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
const money = (cents) => "$" + (cents / 100).toFixed(2);
const kg = (g) => (g / 1000).toFixed(g % 1000 === 0 ? 0 : 1) + " kg";
const mmss = (s) => { s = Math.max(0, Math.floor(s)); return String(Math.floor(s / 60)).padStart(2, "0") + ":" + String(s % 60).padStart(2, "0"); };
const simTime = (iso) => iso ? iso.replace("T", " ").slice(0, 16) : "—";
const dayShort = (d) => d ? d[0] + d.slice(1, 3).toLowerCase() : "";

const state = { world: null, selectedOrder: null, page: "dashboard", restarts: null, backendState: null, consoleAfter: 0, examAt: null, exam: null };

// ------------------------------------------------------------------ HTTP

async function api(method, path, body) {
  let response;
  try {
    response = await fetch(path, {
      method,
      headers: body ? { "Content-Type": "application/json" } : {},
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch (e) {
    throw { error: "NetworkError", message: "The dev server is not reachable. Is start.cmd still running?" };
  }
  const text = await response.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = { error: "BadResponse", message: text.slice(0, 300) }; }
  if (!response.ok) throw { status: response.status, ...(data || {}) };
  return data;
}

function toast(message, kind = "") {
  const el = document.createElement("div");
  el.className = "toast " + kind;
  el.textContent = message;
  $("toasts").appendChild(el);
  setTimeout(() => el.remove(), kind === "bad" ? 7000 : 4000);
}

function errorBox(err) {
  const title = `${err.status ? "HTTP " + err.status + " · " : ""}${err.error || "Error"}`;
  return `<div class="error-box"><b>${esc(title)}</b><div>${esc(err.message || "")}</div>${err.trace ? `<pre>${esc(err.trace)}</pre>` : ""}</div>`;
}

function showError(err, where) {
  toast(`${err.error || "Error"}: ${err.message || ""}`, "bad");
  if (where) where.innerHTML = errorBox(err);
}

// ------------------------------------------------------------------ navigation

function showPage(page) {
  state.page = page;
  document.querySelectorAll(".page").forEach((p) => p.classList.toggle("active", p.id === "page-" + page));
  document.querySelectorAll(".tabs a").forEach((a) => a.classList.toggle("active", a.dataset.page === page));
  refreshPage();
}

window.addEventListener("hashchange", () => showPage((location.hash || "#dashboard").slice(1)));

async function refreshPage() {
  try {
    if (!state.world) await loadWorld();
    if (state.page === "dashboard") await renderDashboard();
    if (state.page === "order") renderWarehouseMap();
    if (state.page === "orders") await renderOrders();
    if (state.page === "restock") await renderRestock();
    if (state.page === "clock") await renderClock();
    if (state.page === "help") renderHelp();
  } catch (err) {
    if (err.error !== "BackendUnavailable") showError(err);
  }
}

// ------------------------------------------------------------------ world + inventory

async function loadWorld() {
  state.world = await api("GET", "/api/world");
  $("sim-clock").textContent = simTime(state.world.clock);
  $("sim-day").textContent = state.world.clockDay;
  fillOrderForm();
  fillRestockForm();
}

function productName(sku) {
  const p = state.world?.products.find((x) => x.sku === sku);
  return p ? p.name : sku;
}

function inventoryHtml(rows) {
  const byWh = {};
  rows.forEach((r) => (byWh[r.warehouseId] ||= []).push(r));
  return Object.entries(byWh).map(([wh, list]) => {
    const w = state.world.warehouses.find((x) => x.id === wh);
    return `<div class="wh-title">${esc(wh)} · ${esc(w?.name)} <span class="muted small">at (${w?.x}, ${w?.y})</span></div>
      <table><thead><tr><th>SKU</th><th>Product</th><th>Bin</th><th class="num">On hand</th><th class="num">Reserved</th><th class="num">Available</th></tr></thead><tbody>
      ${list.map((r) => `<tr><td class="mono">${esc(r.sku)}</td><td>${esc(productName(r.sku))}</td><td class="mono">${esc(r.bin)}</td>
        <td class="num">${r.onHand}</td><td class="num">${r.reserved}</td><td class="num"><b>${r.available}</b></td></tr>`).join("")}
      </tbody></table>`;
  }).join("");
}

async function renderDashboard() {
  const [inventory, orders, backorders, queue, events] = await Promise.all([
    api("GET", "/api/inventory"), api("GET", "/api/orders"), api("GET", "/api/backorders"), api("GET", "/api/queue"), api("GET", "/api/events"),
  ]);
  $("inventory").innerHTML = inventoryHtml(inventory);
  $("stat-orders").textContent = orders.length;
  const counts = {};
  orders.forEach((o) => (counts[o.status] = (counts[o.status] || 0) + 1));
  $("stat-orders-sub").textContent = Object.entries(counts).map(([s, n]) => `${n} ${s.toLowerCase()}`).join(" · ") || "none yet";
  $("stat-backorders").textContent = backorders.length;
  $("stat-next").textContent = queue.next ? queue.next.id : "—";
  $("stat-next-sub").textContent = queue.next ? `${queue.next.priority} · allocated ${simTime(queue.next.allocatedAt)}` : "nothing allocated";
  $("events").innerHTML = events.map((e) => `<li><span class="when">${esc(simTime(e.simTime))}</span>${esc(e.message)}</li>`).join("") || `<li class="muted">Nothing yet.</li>`;
}

// ------------------------------------------------------------------ place order

const LOCATIONS = [
  ["Near W1", 10, 0], ["Halfway W1–W2", 50, 0], ["Near W2", 90, 0], ["Near W3", 290, 0], ["Far away", 600, 0],
];

function fillOrderForm() {
  $("location-presets").innerHTML = LOCATIONS.map(([n, x, y]) => `<button type="button" class="btn small" data-x="${x}" data-y="${y}">${esc(n)} (${x},${y})</button>`).join("");
  $("location-presets").querySelectorAll("button").forEach((b) => b.onclick = () => { $("cx").value = b.dataset.x; $("cy").value = b.dataset.y; });
  if (!$("lines").children.length) addLine("A", 3);
}

function addLine(sku = "A", qty = 1) {
  const row = document.createElement("div");
  row.className = "line-row";
  row.innerHTML = `<select class="line-sku">${state.world.products.map((p) => `<option value="${esc(p.sku)}"${p.sku === sku ? " selected" : ""}>${esc(p.sku)} · ${esc(p.name)} (${kg(p.weightGrams)})</option>`).join("")}</select>
    <input class="line-qty" type="number" min="1" value="${qty}" style="width:90px">
    <button type="button" class="btn small danger" title="remove">✕</button>`;
  row.querySelector("button").onclick = () => row.remove();
  $("lines").appendChild(row);
}

function renderWarehouseMap() {
  if (!state.world) return;
  $("warehouse-map").innerHTML = `<table><thead><tr><th>Warehouse</th><th>Location</th><th class="num">Distance to customer</th></tr></thead><tbody>
    ${state.world.warehouses.map((w) => {
      const d = Math.abs(w.x - Number($("cx").value)) + Math.abs(w.y - Number($("cy").value));
      return `<tr><td>${esc(w.id)} · ${esc(w.name)}</td><td class="mono">(${w.x}, ${w.y})</td><td class="num">${d} km</td></tr>`;
    }).join("")}</tbody></table>`;
}

async function placeOrder(event) {
  event.preventDefault();
  const lines = [...document.querySelectorAll("#lines .line-row")].map((r) => ({ sku: r.querySelector(".line-sku").value, quantity: Number(r.querySelector(".line-qty").value) }));
  try {
    const order = await api("POST", "/api/orders", { x: Number($("cx").value), y: Number($("cy").value), priority: $("priority").value, lines });
    $("order-result").innerHTML = orderDetailHtml(order, false);
    toast(`${order.id} → ${order.status}`, order.status === "ALLOCATED" ? "ok" : "");
  } catch (err) {
    showError(err, $("order-result"));
  }
}

// ------------------------------------------------------------------ orders

async function renderOrders() {
  const orders = await api("GET", "/api/orders");
  $("orders-table").innerHTML = orders.length ? `<table><thead><tr><th>Order</th><th>Status</th><th>Priority</th><th>Lines</th><th>Created</th></tr></thead><tbody>
    ${orders.map((o) => `<tr class="clickable${o.id === state.selectedOrder ? " selected" : ""}" data-id="${esc(o.id)}">
      <td class="mono">${esc(o.id)}</td><td><span class="status ${esc(o.status)}">${esc(o.status)}</span></td><td>${esc(o.priority)}</td>
      <td class="mono">${o.lines.map((l) => `${esc(l.sku)}×${l.quantity}`).join(" ")}</td><td class="mono small">${esc(simTime(o.createdAt))}</td></tr>`).join("")}
    </tbody></table>` : `<p class="muted">No orders yet. Place one on the "Place order" tab.</p>`;
  $("orders-table").querySelectorAll("tr.clickable").forEach((tr) => tr.onclick = () => { state.selectedOrder = tr.dataset.id; renderOrders(); });
  if (state.selectedOrder) await renderOrderDetail(state.selectedOrder);
}

async function renderOrderDetail(id) {
  try {
    const order = await api("GET", "/api/orders/" + encodeURIComponent(id));
    $("order-detail").innerHTML = orderDetailHtml(order, true);
    $("order-detail").querySelectorAll("[data-action]").forEach((b) => b.onclick = () => orderAction(id, b.dataset.action));
  } catch (err) {
    showError(err, $("order-detail"));
  }
}

const NEXT_ACTION = { ALLOCATED: "pick", PICKED: "pack", PACKED: "ship" };

function orderDetailHtml(o, withActions) {
  const allocations = o.allocations.length
    ? `<table><thead><tr><th>Warehouse</th><th>SKU</th><th class="num">Quantity</th></tr></thead><tbody>${o.allocations.map((a) =>
        `<tr><td>${esc(a.warehouseId)}</td><td class="mono">${esc(a.sku)}</td><td class="num">${a.quantity}</td></tr>`).join("")}</tbody></table>`
    : `<p class="muted small">No allocations.</p>`;
  const picks = Object.entries(o.pickLists || {}).map(([wh, tasks]) => `<div class="wh-title">${esc(wh)}</div>
      <table><thead><tr><th>Bin</th><th>SKU</th><th class="num">Quantity</th></tr></thead><tbody>${tasks.map((t) =>
        `<tr><td class="mono">${esc(t.bin)}</td><td class="mono">${esc(t.sku)}</td><td class="num">${t.quantity}</td></tr>`).join("")}</tbody></table>`).join("");
  const shipments = (o.shipments || []).map((s) => `<div class="card" style="margin-top:8px;padding:10px">
      <div class="kv"><div>Warehouse</div><div>${esc(s.warehouseId)} · zone ${s.zone}</div>
      <div>Cost</div><div><b>${money(s.costCents)}</b></div>
      <div>Ship date</div><div><b>${esc(s.shipDate)}</b> (${esc(s.shipDay)})</div></div>
      ${s.boxes.map((b) => `<span class="box-chip${b.oversize ? " oversize" : ""}">Box ${b.number}: ${(b.weightGrams / 1000).toFixed(3)} kg${b.oversize ? " · oversize" : ""} · ${esc(b.units.join(" "))}</span>`).join("")}
    </div>`).join("");
  const next = NEXT_ACTION[o.status];
  const actions = withActions ? `<div class="actions">
      ${["pick", "pack", "ship", "cancel"].map((a) => `<button class="btn${a === next ? " next primary" : ""}${a === "cancel" ? " danger" : ""}" data-action="${a}">${a[0].toUpperCase() + a.slice(1)}</button>`).join("")}
    </div><p class="muted small">All actions are clickable on purpose: try invalid steps and see how the system reacts. The highlighted one is the normal next step.</p>` : "";
  return `<div class="card-head"><h2>${esc(o.id)}</h2><span class="status ${esc(o.status)}">${esc(o.status)}</span></div>
    <div class="kv"><div>Priority</div><div>${esc(o.priority)}</div>
      <div>Customer at</div><div class="mono">(${o.customer.x}, ${o.customer.y})</div>
      <div>Lines</div><div class="mono">${o.lines.map((l) => `${esc(l.sku)}×${l.quantity}`).join(", ")}</div>
      <div>Created</div><div class="mono">${esc(simTime(o.createdAt))}</div>
      <div>Allocated</div><div class="mono">${esc(simTime(o.allocatedAt))}</div></div>
    ${actions}
    <h3>Allocations</h3>${allocations}
    ${picks ? `<h3>Pick lists</h3>${picks}` : ""}
    ${shipments ? `<h3>Shipments</h3>${shipments}` : ""}`;
}

async function orderAction(id, action) {
  try {
    const order = await api("POST", `/api/orders/${encodeURIComponent(id)}/${action}`);
    toast(`${id}: ${action} → ${order.status}`, "ok");
  } catch (err) {
    showError(err);
  }
  await renderOrders();
}

// ------------------------------------------------------------------ restock + backorders

function fillRestockForm() {
  $("rs-warehouse").innerHTML = state.world.warehouses.map((w) => `<option value="${esc(w.id)}">${esc(w.id)} · ${esc(w.name)}</option>`).join("");
  $("rs-sku").innerHTML = state.world.products.map((p) => `<option value="${esc(p.sku)}">${esc(p.sku)} · ${esc(p.name)}</option>`).join("");
}

async function renderRestock() {
  const [backorders, inventory] = await Promise.all([api("GET", "/api/backorders"), api("GET", "/api/inventory")]);
  $("backorders").innerHTML = backorders.length ? `<table><thead><tr><th>#</th><th>Order</th><th>Lines</th><th>Created</th></tr></thead><tbody>
    ${backorders.map((o, i) => `<tr><td class="num">${i + 1}</td><td class="mono">${esc(o.id)}</td><td class="mono">${o.lines.map((l) => `${esc(l.sku)}×${l.quantity}`).join(" ")}</td><td class="mono small">${esc(simTime(o.createdAt))}</td></tr>`).join("")}
    </tbody></table>` : `<p class="muted">No backorders.</p>`;
  $("inventory-2").innerHTML = inventoryHtml(inventory);
}

async function restock(event) {
  event.preventDefault();
  try {
    const result = await api("POST", "/api/restock", { warehouseId: $("rs-warehouse").value, sku: $("rs-sku").value, quantity: Number($("rs-qty").value) });
    $("restock-result").textContent = result.allocated.length ? `Allocated: ${result.allocated.join(", ")}` : "Restocked. No backorder could be allocated.";
    toast("Restocked", "ok");
  } catch (err) {
    showError(err, $("restock-result"));
  }
  await renderRestock();
}

// ------------------------------------------------------------------ clock

const CLOCK_PRESETS = [
  ["Mon 10:00", "2026-11-23T10:00"], ["Mon 13:59", "2026-11-23T13:59"], ["Mon 14:00", "2026-11-23T14:00"],
  ["Fri 13:00", "2026-11-27T13:00"], ["Fri 15:00", "2026-11-27T15:00"], ["Sat 10:00", "2026-11-28T10:00"], ["Sun 18:00", "2026-11-29T18:00"],
];

async function renderClock() {
  const clock = await api("GET", "/api/clock");
  $("clock-big").textContent = simTime(clock.time);
  $("clock-day").textContent = clock.day;
  $("clock-input").value = clock.time.slice(0, 16);
  $("sim-clock").textContent = simTime(clock.time);
  $("sim-day").textContent = clock.day;
}

async function setClock(value) {
  try {
    await api("POST", "/api/clock", { time: value.length === 16 ? value + ":00" : value });
    await renderClock();
    toast("Clock set to " + simTime(value), "ok");
  } catch (err) {
    showError(err);
  }
}

async function shiftClock(minutes) {
  const clock = await api("GET", "/api/clock");
  const d = new Date(clock.time + "Z");
  d.setUTCMinutes(d.getUTCMinutes() + minutes);
  await setClock(d.toISOString().slice(0, 16));
}

// ------------------------------------------------------------------ tests + exam

let testRunning = false;

async function runTests() {
  if (testRunning) return;
  testRunning = true;
  $("btn-run-tests").disabled = true;
  $("btn-run-tests").textContent = "Running…";
  $("test-summary").innerHTML = `<span class="muted">Running <code>mvnw test</code> (compile + 33 JUnit tests). This takes about 10–20 seconds…</span>`;
  try {
    const r = await api("POST", "/dev/tests/run");
    if (!r.compiled) {
      $("test-summary").innerHTML = errorBox({ error: "Your code does not compile", message: "Fix the compiler errors below, save, and run again." });
      $("test-results").innerHTML = "";
      $("test-output").textContent = r.compileError;
    } else if (r.crashed) {
      $("test-summary").innerHTML = errorBox({ error: "The test run did not finish", message: "See the full report." });
      $("test-results").innerHTML = "";
      $("test-output").textContent = r.output;
    } else {
      const failing = r.tests - r.passed;
      $("test-summary").innerHTML = `<div class="row"><span class="stat-value">${r.score} / ${r.total}</span>
        <span class="muted">${r.passed} of ${r.tests} tests passed · ${failing} failing · ${(r.durationMs / 1000).toFixed(1)} s</span></div>`;
      const rows = [...r.results].sort((a, b) => Number(a.passed) - Number(b.passed));
      $("test-results").innerHTML = `<table><thead><tr><th></th><th>Feature</th><th>Test</th><th class="num">Points</th><th>What went wrong</th></tr></thead><tbody>
        ${rows.map((t) => `<tr class="${t.passed ? "pass" : "fail"}"><td><span class="status ${t.passed ? "PASS" : "FAIL"}">${t.passed ? "PASS" : "FAIL"}</span></td>
          <td>${esc(t.feature)}</td><td>${esc(t.name)}</td><td class="num">${t.passed ? t.points : "0 / " + t.points}</td><td class="small">${esc(t.detail)}</td></tr>`).join("")}
        </tbody></table>`;
      $("test-output").textContent = r.output;
      toast(`Score ${r.score} / ${r.total}`, r.score === r.total ? "ok" : "");
    }
  } catch (err) {
    showError(err, $("test-summary"));
  } finally {
    testRunning = false;
    $("btn-run-tests").disabled = false;
    $("btn-run-tests").textContent = "Run tests";
    pollExam();
  }
}

async function pollExam() {
  try {
    state.exam = await api("GET", "/dev/exam");
    state.examAt = Date.now();
    renderExamHistory();
  } catch { /* dev server restarting */ }
}

function renderTimer() {
  const e = state.exam;
  const timer = $("timer");
  if (!e) return;
  $("btn-exam-start").classList.toggle("hidden", e.started);
  if (!e.started) {
    timer.textContent = mmss(e.limitSeconds);
    timer.className = "timer idle";
    $("timer-sub").textContent = "not started";
  } else if (e.finishedSeconds != null) {
    timer.textContent = mmss(e.finishedSeconds);
    timer.className = "timer";
    $("timer-sub").textContent = e.finishedSeconds <= e.limitSeconds ? "finished inside the limit" : "finished, over the limit";
  } else {
    const used = e.usedSeconds + (Date.now() - state.examAt) / 1000;
    const left = e.limitSeconds - used;
    if (left <= 0) {
      timer.textContent = "+" + mmss(-left);
      timer.className = "timer red";
      $("timer-sub").textContent = e.scoreAtDeadline != null ? `time's up · score at 60:00: ${e.scoreAtDeadline}` : "time's up";
    } else {
      timer.textContent = mmss(left);
      timer.className = "timer" + (left < 300 ? " red" : left < 900 ? " amber" : "");
      $("timer-sub").textContent = mmss(used) + " used";
    }
  }
  const score = e.latestScore;
  $("score").textContent = score == null ? "--" : `${score} / ${e.maxScore}`;
  const bar = $("score-bar");
  bar.style.width = (score || 0) + "%";
  bar.style.background = score === e.maxScore ? "#4ade80" : score >= 80 ? "#fbbf24" : "#f87171";
}

function renderExamHistory() {
  const e = state.exam;
  if (!e || !e.runs.length) { $("test-history").innerHTML = "No runs yet."; return; }
  $("test-history").innerHTML = `<table><thead><tr><th>Run</th><th>Time into the exam</th><th class="num">Score</th></tr></thead><tbody>
    ${e.runs.map((r, i) => ({ r, i })).reverse().map(({ r, i }) => `<tr><td>#${i + 1}</td><td class="mono">${r.atSeconds == null ? "?" : mmss(r.atSeconds)}</td><td class="num">${r.score}</td></tr>`).join("")}
    </tbody></table>`;
}

// ------------------------------------------------------------------ backend status + console

async function pollStatus() {
  let s;
  try {
    s = await api("GET", "/dev/status");
  } catch {
    // the app is restarting (DevTools) or was stopped
    $("backend-pill").textContent = "restarting…";
    $("backend-pill").className = "pill info";
    state.backendState = "restarting";
    return;
  }
  const b = s.backend;
  const pill = $("backend-pill");
  if (s.build.building) { pill.textContent = "recompiling…"; pill.className = "pill info"; }
  else if (b.state === "running") { pill.textContent = `running · up ${mmss(b.upSeconds || 0)}`; pill.className = "pill ok"; }
  else if (b.state === "crashed") { pill.textContent = "crashed"; pill.className = "pill bad"; }
  else { pill.textContent = b.state; pill.className = "pill warn"; }
  $("debug-pill").textContent = b.debugPort ? `debugger :${b.debugPort}` : "no debugger";

  const banner = $("banner");
  if (!s.build.ok) {
    banner.className = "banner";
    banner.innerHTML = `<b>Your last save does not compile.</b> The previous version of your code is still running.<pre>${esc(s.build.error)}</pre>`;
  } else if (b.state === "crashed") {
    banner.className = "banner";
    banner.innerHTML = `<b>The backend crashed.</b> ${esc(b.info)} <button class="btn small" onclick="restartBackend()">Restart backend</button>`;
  } else {
    banner.className = "banner hidden";
  }

  if (b.state === "running" && !s.build.building) {
    if (state.restarts !== null && b.restarts !== state.restarts) {
      toast(`Backend restarted with your latest code${s.build.changed?.length ? " (" + s.build.changed.join(", ") + ")" : ""}. Demo data was reset.`, "ok");
      state.world = null;
      state.selectedOrder = null;
      $("order-result").innerHTML = `<span class="muted">Place an order to see how it is allocated.</span>`;
      refreshPage();
    }
    if (state.backendState !== "running" && state.restarts === null) refreshPage();
    state.restarts = b.restarts;
  }
  state.backendState = b.state;
}

async function pollConsole() {
  try {
    const r = await api("GET", "/dev/console?after=" + state.consoleAfter);
    if (!r.lines.length) return;
    state.consoleAfter = r.last;
    const pre = $("console");
    const html = r.lines.map((l) => {
      const t = l.text;
      const cls = t.startsWith("[dev]") ? "dev" : t.startsWith("[tests]") ? "test" : /^\s+at\s|Exception|error:|BUILD FAILED/.test(t) ? "err" : "";
      return `<span class="${cls}">${esc(t)}</span>\n`;
    }).join("");
    pre.insertAdjacentHTML("beforeend", html);
    while (pre.childNodes.length > 3000) pre.removeChild(pre.firstChild);
    if ($("console-follow").checked) pre.scrollTop = pre.scrollHeight;
  } catch { /* ignore */ }
}

async function restartBackend() {
  try {
    const r = await api("POST", "/dev/restart");
    toast(r.mode === "restart" ? "Restarting the app…" : r.message);
  } catch (err) { showError(err); }
}

async function resetWorld() {
  try {
    await api("POST", "/api/reset");
    state.world = null;
    state.selectedOrder = null;
    toast("Demo data reset", "ok");
    refreshPage();
  } catch (err) { showError(err); }
}

function renderHelp() {
  if (!state.world) return;
  $("help-world").innerHTML = `<table><thead><tr><th>Warehouse</th><th>Location</th></tr></thead><tbody>
      ${state.world.warehouses.map((w) => `<tr><td>${esc(w.id)} · ${esc(w.name)}</td><td class="mono">(${w.x}, ${w.y})</td></tr>`).join("")}</tbody></table>
    <table style="margin-top:10px"><thead><tr><th>SKU</th><th>Product</th><th class="num">Weight</th></tr></thead><tbody>
      ${state.world.products.map((p) => `<tr><td class="mono">${esc(p.sku)}</td><td>${esc(p.name)}</td><td class="num">${kg(p.weightGrams)}</td></tr>`).join("")}</tbody></table>`;
}

// ------------------------------------------------------------------ wiring

function init() {
  $("order-form").addEventListener("submit", placeOrder);
  $("add-line").onclick = () => addLine();
  $("cx").addEventListener("input", renderWarehouseMap);
  $("cy").addEventListener("input", renderWarehouseMap);
  $("restock-form").addEventListener("submit", restock);
  $("clock-set").onclick = () => setClock($("clock-input").value);
  $("clock-presets").innerHTML = CLOCK_PRESETS.map(([n, v]) => `<button class="btn small" data-time="${v}">${n}</button>`).join("");
  $("clock-presets").querySelectorAll("button").forEach((b) => b.onclick = () => setClock(b.dataset.time));
  document.querySelectorAll("[data-shift]").forEach((b) => b.onclick = () => shiftClock(Number(b.dataset.shift)));
  $("btn-run-tests").onclick = runTests;
  $("btn-exam-start").onclick = async () => { await api("POST", "/dev/exam/start"); pollExam(); };
  $("btn-exam-reset").onclick = async () => {
    if (!confirm("Start a fresh 60:00 attempt? The run history is cleared. Your code is not changed.")) return;
    await api("POST", "/dev/exam/reset");
    pollExam();
  };
  $("btn-restart").onclick = restartBackend;
  $("btn-reset-world").onclick = resetWorld;
  $("console-clear").onclick = () => ($("console").innerHTML = "");
  document.addEventListener("keydown", (e) => { if (e.ctrlKey && e.key === "Enter") { e.preventDefault(); location.hash = "#tests"; runTests(); } });

  showPage((location.hash || "#dashboard").slice(1));
  pollStatus();
  pollExam();
  pollConsole();
  setInterval(pollStatus, 1000);
  setInterval(pollExam, 5000);
  setInterval(pollConsole, 1000);
  setInterval(renderTimer, 250);
  setInterval(async () => {
    if (!["dashboard", "restock"].includes(state.page) || state.backendState !== "running") return;
    refreshPage();
  }, 4000);
}

init();
