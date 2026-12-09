"use strict";

const byId = id => document.getElementById(id);
const giveForm = byId("give-form");
const statsForm = byId("stats-form");
const accountForm = byId("account-form");
const announceForm = byId("announce-form");
const rateForm = byId("rate-form");
const accountDialog = byId("account-dialog");
const announceDialog = byId("announce-dialog");
const rateDialog = byId("rate-dialog");
const statFields = Array.from(statsForm.querySelectorAll("input"));
const tabs = Array.from(document.querySelectorAll('[role="tab"]'));
const numberFormat = new Intl.NumberFormat("vi-VN");

const state = {
  lifetime: null,
  refreshTimer: 0,
  playerTimer: 0,
  itemTimer: 0,
  toastTimer: 0,
  playerRequest: 0,
  itemRequest: 0,
  rateRequest: 0,
  overviewBusy: false,
  playerRows: new Map(),
  selected: null,
  statsBaseline: {},
  account: null
};

function setMessage(id, message = "", kind = "error") {
  const node = byId(id);
  node.textContent = message;
  node.dataset.kind = kind;
  node.hidden = !message;
}

function toast(message) {
  clearTimeout(state.toastTimer);
  setMessage("global-message", message, "success");
  state.toastTimer = setTimeout(() => setMessage("global-message"), 4500);
}

function count(value) {
  if (value === null || value === undefined || value === "") return "—";
  const text = String(value);
  return /^-?\d+$/.test(text) ? numberFormat.format(BigInt(text)) : text;
}

function setConnection(status, label) {
  byId("connection").dataset.state = status;
  byId("connection-text").textContent = label;
  byId("connection-help").hidden = status !== "error";
  byId("open-rate").disabled = status !== "connected";
  byId("open-announce").disabled = status !== "connected";
}

async function api(path, { body } = {}) {
  const headers = { Accept: "application/json", "X-NRO-Admin": "local" };
  const request = { headers, signal: state.lifetime?.signal, cache: "no-store", mode: "same-origin", credentials: "omit" };
  if (body !== undefined) {
    request.method = "POST";
    headers["Content-Type"] = "application/json";
    request.body = JSON.stringify(body);
  }
  const response = await fetch(path, request);
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(data.error || "Yêu cầu không thành công. Mã lỗi " + response.status + ".");
  }
  return data;
}

function failure(error) {
  return error.message === "Failed to fetch" || error.name === "TypeError"
    ? "Không thể kết nối với máy chủ."
    : error.message;
}

function showOverview(overview) {
  byId("online-count").textContent = count(overview.online);
  byId("character-count").textContent = count(overview.characters);
  byId("server-name").textContent = overview.server || "—";
  setConnection("connected", "Đã kết nối");
}

async function refreshOverview() {
  const lifetime = state.lifetime;
  if (!lifetime || state.overviewBusy) return;
  state.overviewBusy = true;
  try {
    const overview = await api("/api/overview");
    if (state.lifetime === lifetime) showOverview(overview);
  } catch (error) {
    if (state.lifetime === lifetime && error.name !== "AbortError") {
      setConnection("error", "Máy chủ chưa phản hồi");
    }
  } finally {
    if (state.lifetime === lifetime) state.overviewBusy = false;
  }
}

function refresh() {
  refreshOverview();
  refreshPlayers();
}

function initialFor(player) {
  return Array.from(String(player.name || "?"))[0].toLocaleUpperCase("vi-VN");
}

function renderPlayerRows(players) {
  const list = byId("player-results");
  const viewState = byId("player-list-message");
  const retained = new Set();
  players.forEach((player, index) => {
    const id = String(player.id);
    retained.add(id);
    let row = state.playerRows.get(id);
    if (!row) {
      const button = document.createElement("button");
      const avatar = document.createElement("span");
      const description = document.createElement("span");
      const name = document.createElement("span");
      const playerId = document.createElement("span");
      const badge = document.createElement("span");
      button.type = "button";
      button.className = "player-row";
      avatar.className = "avatar";
      avatar.setAttribute("aria-hidden", "true");
      name.className = "row-name";
      playerId.className = "row-id";
      badge.className = "status-pill";
      description.append(name, playerId);
      button.append(avatar, description, badge);
      row = { button, avatar, name, playerId, badge, player };
      button.addEventListener("click", () => select(row.player));
      state.playerRows.set(id, row);
    }
    row.player = player;
    row.avatar.textContent = initialFor(player);
    row.name.textContent = player.name;
    row.playerId.textContent = "ID " + id;
    row.badge.dataset.state = player.online ? "online" : "offline";
    row.badge.textContent = player.online ? "Online" : "Offline";
    row.button.setAttribute("aria-pressed", String(state.selected?.id === player.id));
    const current = list.children[index];
    if (current !== row.button) list.insertBefore(row.button, current || null);
  });
  for (const [id, row] of state.playerRows) {
    if (!retained.has(id)) {
      row.button.remove();
      state.playerRows.delete(id);
    }
  }
  byId("result-count").textContent = players.length ? count(players.length) + " kết quả" : "";
  viewState.textContent = "Không tìm thấy nhân vật.";
  viewState.hidden = players.length > 0;
}

async function refreshPlayers() {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const version = ++state.playerRequest;
  const query = byId("player-query").value.trim();
  try {
    const data = await api("/api/players?q=" + encodeURIComponent(query));
    if (state.lifetime !== lifetime || version !== state.playerRequest || byId("player-query").value.trim() !== query) return;
    const players = Array.isArray(data.players) ? data.players : [];
    const updated = players.find(player => player.id === state.selected?.id);
    if (updated) {
      state.selected = updated;
      renderDetails(true);
    }
    renderPlayerRows(players);
  } catch (error) {
    if (state.lifetime === lifetime && version === state.playerRequest && error.name !== "AbortError") {
      byId("player-list-message").textContent = failure(error);
      byId("player-list-message").hidden = false;
    }
  }
}

function renderDetails(keepEdits) {
  const player = state.selected;
  byId("details").parentElement.setAttribute("aria-labelledby", "selected-name");
  byId("selected-name").textContent = player.name;
  byId("selected-initial").textContent = initialFor(player);
  byId("selected-id").textContent = "ID " + player.id + " · Tài khoản " + player.accountId;
  byId("selected-online").dataset.state = player.online ? "online" : "offline";
  byId("selected-status-text").textContent = player.online ? "Online" : "Offline";
  byId("selected-power").textContent = count(player.power);
  byId("selected-gold").textContent = count(player.gold);
  byId("selected-potential").textContent = count(player.potential);
  byId("account-status").textContent = player.banned
    ? "Tài khoản đang bị khóa."
    : player.active ? "Tài khoản đã kích hoạt." : "Tài khoản chưa kích hoạt.";
  byId("kick-player").disabled = !player.online;
  byId("ban-player").disabled = player.banned;
  byId("unban-player").disabled = !player.banned;
  for (const field of statFields) {
    const value = String(player[field.name] ?? "");
    if (field.name === "petPower") {
      field.disabled = player.petPower == null;
      field.placeholder = field.disabled ? "Chưa có đệ tử" : "";
    }
    if (!keepEdits || field.value === state.statsBaseline[field.name]) field.value = value;
    state.statsBaseline[field.name] = value;
  }
}

function select(player) {
  if (state.selected?.id === player.id) return;
  state.selected = player;
  state.statsBaseline = {};
  clearTimeout(state.itemTimer);
  ++state.itemRequest;
  byId("detail-empty").hidden = true;
  byId("details").hidden = false;
  byId("item-query").value = "";
  byId("item-results").hidden = true;
  byId("item-results").replaceChildren();
  byId("chosen-item").hidden = true;
  setMessage("item-message");
  setMessage("action-message");
  giveForm.reset();
  activateTab(tabs[0]);
  for (const row of state.playerRows.values()) {
    row.button.setAttribute("aria-pressed", String(row.player.id === player.id));
  }
  renderDetails(false);
  if (window.matchMedia("(max-width: 760px)").matches) {
    byId("details").scrollIntoView({ block: "start" });
  }
}

function activateTab(tab) {
  for (const item of tabs) {
    const active = tab === item;
    item.setAttribute("aria-selected", String(active));
    item.tabIndex = active ? 0 : -1;
    byId(item.getAttribute("aria-controls")).hidden = !active;
  }
  setMessage("action-message");
}

for (const [index, tab] of tabs.entries()) {
  tab.addEventListener("click", () => activateTab(tab));
  tab.addEventListener("keydown", event => {
    const positions = {
      ArrowLeft: (index + tabs.length - 1) % tabs.length,
      ArrowRight: (index + 1) % tabs.length,
      Home: 0,
      End: tabs.length - 1
    };
    if (!Object.hasOwn(positions, event.key)) return;
    event.preventDefault();
    const next = tabs[positions[event.key]];
    activateTab(next);
    next.focus();
  });
}

function showItems(items) {
  const list = byId("item-results");
  list.replaceChildren();
  for (const item of items) {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = item.name + " · ID " + item.id;
    button.addEventListener("click", () => {
      byId("item-id").value = String(item.id);
      byId("chosen-item").textContent = "Đã chọn " + item.name;
      byId("chosen-item").hidden = false;
      byId("quantity").focus();
    });
    list.append(button);
  }
  list.hidden = !items.length;
  setMessage("item-message", items.length ? "" : "Không tìm thấy vật phẩm.", "success");
}

async function refreshItems(query) {
  const lifetime = state.lifetime;
  const version = ++state.itemRequest;
  if (!lifetime || !query) return;
  try {
    const data = await api("/api/items?q=" + encodeURIComponent(query));
    if (state.lifetime === lifetime && version === state.itemRequest && byId("item-query").value.trim() === query) {
      showItems(Array.isArray(data.items) ? data.items : []);
    }
  } catch (error) {
    if (state.lifetime === lifetime && version === state.itemRequest && error.name !== "AbortError") {
      setMessage("item-message", failure(error));
    }
  }
}

function playerPath(player, action) {
  return "/api/players/" + encodeURIComponent(player.id) + "/" + action;
}

async function submit(form, path, body, messageId, done) {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const button = form.querySelector('[type="submit"]');
  if (button.disabled) return;
  button.disabled = true;
  setMessage(messageId);
  const playerId = state.selected?.id;
  const messageStillRelevant = () => messageId !== "action-message" || state.selected?.id === playerId;
  try {
    const data = await api(path, { body });
    if (state.lifetime !== lifetime) return;
    const message = data.message || "Thao tác thành công.";
    if (messageStillRelevant()) {
      setMessage(messageId, message, "success");
      done(message);
    } else {
      toast(message);
    }
    refresh();
  } catch (error) {
    if (state.lifetime === lifetime && error.name !== "AbortError" && messageStillRelevant()) {
      setMessage(messageId, failure(error));
    }
  } finally {
    button.disabled = false;
  }
}

byId("player-query").addEventListener("input", () => {
  clearTimeout(state.playerTimer);
  ++state.playerRequest;
  state.playerTimer = setTimeout(refreshPlayers, 230);
});

byId("item-query").addEventListener("input", event => {
  clearTimeout(state.itemTimer);
  ++state.itemRequest;
  const query = event.currentTarget.value.trim();
  byId("item-results").hidden = true;
  byId("item-results").replaceChildren();
  setMessage("item-message");
  if (query) state.itemTimer = setTimeout(() => refreshItems(query), 230);
});

byId("item-id").addEventListener("input", () => { byId("chosen-item").hidden = true; });

giveForm.addEventListener("submit", event => {
  event.preventDefault();
  const player = state.selected;
  if (!player) return;
  const itemId = Number(byId("item-id").value);
  const quantity = Number(byId("quantity").value);
  const options = byId("item-options").value.trim();
  if (!Number.isInteger(itemId) || itemId < 0 || itemId > 32767 || !Number.isInteger(quantity) || quantity < 1 || quantity > 100) {
    setMessage("action-message", "Nhập ID hợp lệ và số lượng từ 1 đến 100.");
    return;
  }
  submit(giveForm, playerPath(player, "give"), { itemId, quantity, options }, "action-message", () => {
    giveForm.reset();
    byId("chosen-item").hidden = true;
  });
});

statsForm.addEventListener("submit", event => {
  event.preventDefault();
  const player = state.selected;
  if (!player) return;
  const updates = {};
  for (const field of statFields) {
    if (field.disabled) continue;
    const value = field.value.trim();
    if (value !== "" && value !== state.statsBaseline[field.name]) updates[field.name] = value;
  }
  if (!Object.keys(updates).length) {
    setMessage("action-message", "Bạn chưa thay đổi chỉ số nào.");
    return;
  }
  submit(statsForm, playerPath(player, "stats"), updates, "action-message", () => {
    state.selected = { ...state.selected, ...updates };
    renderDetails(true);
  });
});

const accountLabels = {
  kick: "Ngắt kết nối",
  ban: "Khóa tài khoản",
  unban: "Mở khóa tài khoản"
};

function confirmAccount(action) {
  if (!state.selected || accountDialog.open) return;
  state.account = { action, player: state.selected };
  byId("confirm-title").textContent = accountLabels[action];
  byId("confirm-text").textContent = accountLabels[action] + " của " + state.selected.name + " (ID " + state.selected.id + ")?";
  setMessage("confirm-message");
  accountDialog.showModal();
  byId("close-account").focus();
}

for (const action of Object.keys(accountLabels)) {
  byId(action + "-player").addEventListener("click", () => confirmAccount(action));
}
byId("close-account").addEventListener("click", () => accountDialog.close());
accountDialog.addEventListener("close", () => { state.account = null; });

accountForm.addEventListener("submit", event => {
  event.preventDefault();
  const request = state.account;
  if (!request) return;
  submit(accountForm, playerPath(request.player, "account"), { action: request.action }, "confirm-message", message => {
    accountDialog.close();
    setMessage("action-message", message, "success");
  });
});

byId("open-announce").addEventListener("click", () => {
  announceForm.reset();
  setMessage("announce-message");
  announceDialog.showModal();
  byId("announcement").focus();
});
byId("close-announce").addEventListener("click", () => announceDialog.close());

announceForm.addEventListener("submit", event => {
  event.preventDefault();
  const message = byId("announcement").value.trim();
  if (!message) {
    setMessage("announce-message", "Nhập nội dung thông báo.");
    return;
  }
  submit(announceForm, "/api/announce", { message }, "announce-message", result => {
    announceDialog.close();
    toast(result);
  });
});

byId("open-rate").addEventListener("click", async () => {
  const lifetime = state.lifetime;
  const request = ++state.rateRequest;
  if (!lifetime) return;
  rateForm.reset();
  setMessage("rate-message", "Đang tải hệ số…", "success");
  const field = byId("rate");
  field.disabled = true;
  rateDialog.showModal();
  try {
    const { rate } = await api("/api/rate");
    if (lifetime !== state.lifetime || request !== state.rateRequest || !rateDialog.open) return;
    field.value = String(rate);
    setMessage("rate-message");
  } catch (error) {
    if (lifetime === state.lifetime && request === state.rateRequest && rateDialog.open && error.name !== "AbortError") {
      setMessage("rate-message", failure(error));
    }
  } finally {
    if (lifetime === state.lifetime && request === state.rateRequest && rateDialog.open) {
      field.disabled = false;
      field.focus();
    }
  }
});
byId("close-rate").addEventListener("click", () => rateDialog.close());

rateForm.addEventListener("submit", event => {
  event.preventDefault();
  const rate = Number(byId("rate").value);
  if (!Number.isInteger(rate) || rate < 1 || rate > 127) {
    setMessage("rate-message", "Nhập số nguyên từ 1 đến 127.");
    return;
  }
  submit(rateForm, "/api/rate", { rate }, "rate-message", result => {
    rateDialog.close();
    toast(result);
  });
});

function startPolling() {
  if (state.lifetime) return;
  state.lifetime = new AbortController();
  refresh();
  state.refreshTimer = setInterval(refresh, 5000);
}

window.addEventListener("pagehide", () => {
  state.lifetime?.abort();
  state.lifetime = null;
  state.overviewBusy = false;
  clearInterval(state.refreshTimer);
  clearTimeout(state.playerTimer);
  clearTimeout(state.itemTimer);
  clearTimeout(state.toastTimer);
});

window.addEventListener("pageshow", startPolling);
