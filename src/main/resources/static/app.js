/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
const $ = (id) => document.getElementById(id);
const rows = new Map();
let key = sessionStorage.getItem("raven-key") ?? "";
let seconds = [];
let hovered = -1;

function element(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

function setText(node, text) {
  if (node.textContent !== text) node.textContent = text;
}

function count(amount, noun) {
  return `${amount} ${noun}${amount === 1 ? "" : "s"}`;
}

function clock(instant) {
  return new Date(instant).toLocaleTimeString("en-GB");
}

function api(path, method = "GET") {
  return fetch(`/api${path}`, { method, headers: key ? { Authorization: `Bearer ${key}` } : {} });
}

function name(endpoint) {
  return endpoint.description || endpoint.url;
}

function button(label, action) {
  const node = element("button", "", label);
  node.type = "button";
  node.addEventListener("click", () => action().then(refresh));
  return node;
}

function endpointRow(id) {
  const root = element("article", "endpoint");
  const title = element("div");
  const label = element("strong");
  const url = element("small");
  title.append(label, url);
  const state = element("span", "state");
  const waiting = element("span", "waiting");
  const pending = element("span");
  const failed = element("small");
  waiting.append(pending, failed);
  const retry = button("Retry failed", () => api(`/endpoints/${id}/retry`, "POST"));
  const toggle = button("Disable", () => api(`/endpoints/${id}/${root.dataset.enabled === "true" ? "disable" : "enable"}`, "POST"));
  const actions = element("div", "actions");
  actions.append(retry, toggle);
  root.append(title, state, waiting, actions);
  return { root, label, url, state, pending, failed, retry, toggle };
}

function describeState(endpoint) {
  if (!endpoint.enabled) return ["disabled", "state off"];
  if (endpoint.paused) return ["paused", "state paused"];
  return endpoint.failures > 0 ? ["retrying", "state paused"] : ["active", "state"];
}

function renderEndpoint(endpoint) {
  if (!rows.has(endpoint.id)) rows.set(endpoint.id, endpointRow(endpoint.id));
  const row = rows.get(endpoint.id);
  const [state, className] = describeState(endpoint);
  row.root.dataset.enabled = endpoint.enabled;
  setText(row.label, name(endpoint));
  setText(row.url, endpoint.description ? endpoint.url : "");
  setText(row.state, state);
  row.state.className = className;
  setText(row.pending, `${endpoint.pending} waiting`);
  setText(row.failed, endpoint.failed > 0 ? `${endpoint.failed} failed` : "");
  row.retry.hidden = endpoint.failed === 0;
  setText(row.toggle, endpoint.enabled ? "Disable" : "Enable");
  row.toggle.setAttribute("aria-label", `${row.toggle.textContent} ${name(endpoint)}`);
  return row.root;
}

function renderEndpoints(endpoints) {
  const nodes = endpoints.map(renderEndpoint);
  if (nodes.length === 0) nodes.push($("endpoints").querySelector(".empty") ?? element("p", "empty", "No endpoints yet."));
  const current = $("endpoints").children;
  if (nodes.length !== current.length || nodes.some((node, i) => current[i] !== node)) $("endpoints").replaceChildren(...nodes);
  const ids = new Set(endpoints.map((endpoint) => endpoint.id));
  [...rows.keys()].filter((id) => !ids.has(id)).forEach((id) => rows.delete(id));
}

function renderChart() {
  const peak = Math.max(10, ...seconds.map((second) => second.delivered + second.failed));
  setText($("peak"), String(peak));
  while ($("bars").children.length < seconds.length) {
    const bar = element("div", "bar");
    const index = $("bars").children.length;
    bar.addEventListener("pointerenter", () => { hovered = index; renderTip(); });
    $("bars").append(bar);
  }
  seconds.forEach((second, i) => {
    const parts = [["bad", second.failed], ["ok", second.delivered]].filter(([, amount]) => amount > 0);
    $("bars").children[i].replaceChildren(...parts.map(([className, amount]) => {
      const part = element("span", className);
      part.style.height = `calc(${(amount / peak) * 100}% - ${parts.length - 1}px)`;
      return part;
    }));
  });
  $("bars").setAttribute("role", "img");
  $("bars").setAttribute("aria-label", `Last minute: ${sum("delivered")} delivered, ${sum("failed")} failed`);
  if ($("rows").closest("details").open) {
    $("rows").replaceChildren(...[...seconds].reverse().map((second) => {
      const row = element("tr");
      row.append(element("td", "", clock(second.at)), element("td", "", second.delivered), element("td", "", second.failed));
      return row;
    }));
  }
  renderTip();
}

function sum(field) {
  return seconds.reduce((total, second) => total + second[field], 0);
}

function renderTip() {
  const second = seconds[hovered];
  $("tip").hidden = !second;
  if (!second) return;
  setText($("tip"), `${clock(second.at)}\n${second.delivered} delivered\n${second.failed} failed`);
  const bar = $("bars").children[hovered];
  const right = hovered > seconds.length / 2;
  $("tip").style.left = `${right ? bar.offsetLeft - $("tip").offsetWidth - 8 : bar.offsetLeft + bar.offsetWidth + 8}px`;
}

function renderAttempts(attempts, names) {
  $("attempts").replaceChildren(...attempts.map((attempt) => {
    const row = element("li", attempt.error ? "failed" : "");
    const text = element("div");
    const result = attempt.error ?? `delivered in ${attempt.durationMs || "<1"} ms`;
    text.append(`${attempt.type} → ${names.get(attempt.endpointId) ?? attempt.endpointId}`, element("br"),
      element("small", "", attempt.number > 1 ? `${result}, attempt ${attempt.number}` : result));
    row.append(element("time", "", clock(attempt.at)), text);
    return row;
  }));
}

async function refresh() {
  try {
    const response = await api("/status");
    $("login").hidden = response.status !== 401;
    if (!response.ok) {
      throw new Error(response.status === 401 ? "Enter the API key to continue" : `Server error (${response.status})`);
    }
    const status = await response.json();
    seconds = status.seconds;
    renderChart();
    renderEndpoints(status.endpoints);
    renderAttempts(status.attempts, new Map(status.endpoints.map((endpoint) => [endpoint.id, name(endpoint)])));
    const pending = status.endpoints.reduce((total, endpoint) => total + endpoint.pending, 0);
    setText($("summary"), `${count(status.endpoints.length, "endpoint")}, ${pending} waiting`);
    $("summary").className = "";
  } catch (error) {
    setText($("summary"), error instanceof TypeError ? "Can't reach the server, retrying" : error.message);
    $("summary").className = "error";
  }
}

$("bars").addEventListener("pointerleave", () => { hovered = -1; renderTip(); });
$("rows").closest("details").addEventListener("toggle", renderChart);
$("login").addEventListener("submit", (event) => {
  event.preventDefault();
  key = $("key").value;
  sessionStorage.setItem("raven-key", key);
  refresh();
});

async function loop() {
  await refresh();
  setTimeout(loop, 1000);
}

loop();
