"use strict";

const byId = id => document.getElementById(id);
const giveForm = byId("give-form");
const spawnForm = byId("spawn-form");
const statsForm = byId("stats-form");
const taskForm = byId("task-form");
const discipleForm = byId("disciple-form");
const inventoryItemForm = byId("inventory-item-form");
const inventoryEquipmentForm = byId("inventory-equipment-form");
const inventoryConfirmDialog = byId("inventory-confirm-dialog");
const accountForm = byId("account-form");
const announceForm = byId("announce-form");
const rateForm = byId("rate-form");
const accountDialog = byId("account-dialog");
const announceDialog = byId("announce-dialog");
const rateDialog = byId("rate-dialog");
const statFields = Array.from(statsForm.querySelectorAll("input"));
const tabs = Array.from(document.querySelectorAll('[role="tab"]'));
const discipleFields = {
  power: "Sức mạnh", hp: "HP hiện tại", mp: "KI hiện tại", baseHp: "HP gốc", baseMp: "KI gốc",
  baseDamage: "Sức đánh gốc", baseDefense: "Giáp gốc", baseCrit: "Chí mạng gốc"
};
const numberFormat = new Intl.NumberFormat("vi-VN");
const views = {
  players: { title: "Quản lý nhân vật", heading: "players-title" },
  accounts: { title: "Quản lý tài khoản", heading: "accounts-title" },
  gifts: { title: "Tặng vật phẩm", heading: "catalog-title" },
  balance: { title: "Cân bằng game", heading: "balance-title" },
  events: { title: "Giftcode và sự kiện EXP", heading: "events-title" },
  bosses: { title: "Triệu hồi boss", heading: "bosses-title" },
  world: { title: "Thế giới live", heading: "world-title" },
  audit: { title: "Nhật ký quản trị", heading: "audit-title" },
  guide: { title: "Hướng dẫn", heading: "guide-title" }
};
const guideFiles = ["quests", "equipment", "disciple", "world", "systems"];
const questPlanets = ["Trái Đất", "Namek", "Xayda"];
const questLevels = ["Dễ", "Bình thường", "Khó", "Rất khó", "Địa ngục"];
const taskBrowseGroups = [
  { id: "side", key: "sideTasks", name: "Hằng ngày", search: "Bò Mộng", limit: "sidePerDay" },
  { id: "clan", key: "clanTasks", name: "Bang hội", search: "Dr. Brief", limit: "clanPerDay" },
  { id: "badge", key: "badgeTasks", name: "Huy hiệu" },
  { id: "achievement", key: "achievementTasks", name: "Thành tích", search: "Bò Mộng" }
];
const guideTopics = [
  ["quests", "Nhiệm vụ"],
  ["boss-hunting", "Săn boss"],
  ["disciple", "Lấy đệ tử"],
  ["equipment", "Lấy trang bị mạnh"],
  ["world", "Bản đồ, phó bản và sự kiện"],
  ["systems", "Cơ chế chơi"]
];
const bossGuideIds = new Set([
  "san-boss-nhan-thuong", "broly-va-super-broly", "nappa-kuku-rambo-map-dau-dinh", "fide-dai-ca-va-cooler",
  "fide-vang", "xen-hoan-thien-va-xen-con", "black-goku-cumber-baby", "tieu-doi-sat-thu"
]);
const guideSource = "https://github.com/vuongq303/nro/blob/bdb817ece2b942278b0e6d144b342115774e3a5f/";

const state = {
  lifetime: null,
  view: "players",
  refreshTimer: 0,
  playerTimer: 0,
  itemTimer: 0,
  recipientTimer: 0,
  toastTimer: 0,
  playerRequest: 0,
  itemRequest: 0,
  recipientRequest: 0,
  rateRequest: 0,
  taskRequest: 0,
  tasks: null,
  guideRequest: 0,
  guideTaskRequest: 0,
  guideSections: new Map(),
  guideTasks: new Map(),
  guideOpenBeforeSearch: null,
  discipleRequest: 0,
  disciple: null,
  inventoryRequest: 0,
  inventory: null,
  inventoryContainer: "bag",
  inventorySlot: null,
  inventoryBusy: false,
  inventoryStale: false,
  inventoryConfirmation: null,
  inventoryBatchMode: false,
  overviewBusy: false,
  playerRows: new Map(),
  selected: null,
  statsBaseline: {},
  account: null,
  catalogPage: 1,
  giftItem: null,
  previewItem: undefined,
  recipient: null,
  sendingGift: false,
  bosses: [],
  selectedBossId: "",
  bossMatches: [],
  activeBossOption: -1,
  maps: [],
  bossCatalogReady: false,
  bossMapsReady: false,
  loadingBossData: false,
  sendingBoss: false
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
  try {
    const operator = localStorage.getItem("nro-admin-operator");
    if (operator) headers["X-NRO-Operator"] = encodeURIComponent(operator);
  } catch (error) {
    if (error.name !== "SecurityError" && error.name !== "URIError") throw error;
  }
  const request = { headers, signal: state.lifetime?.signal, cache: "no-store", mode: "same-origin", credentials: "omit" };
  if (body !== undefined) {
    request.method = "POST";
    headers["Content-Type"] = "application/json";
    request.body = JSON.stringify(body);
  }
  const response = await fetch(path, request);
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(data.error || "Yêu cầu không thành công. Mã lỗi " + response.status + ".");
    error.status = response.status;
    throw error;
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
  if (state.view === "bosses") loadBossData();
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
    if (!keepEdits || field.value === state.statsBaseline[field.name]) field.value = value;
    state.statsBaseline[field.name] = value;
  }
}

function select(player) {
  if (state.selected?.id === player.id) return;
  state.selected = player;
  state.statsBaseline = {};
  ++state.taskRequest;
  state.tasks = null;
  taskForm.hidden = true;
  byId("task-browse").hidden = true;
  byId("task-reload").hidden = true;
  setMessage("task-load-message");
  ++state.discipleRequest;
  state.disciple = null;
  discipleForm.hidden = true;
  byId("disciple-reload").hidden = true;
  setMessage("disciple-load-message");
  resetInventory();
  window.dispatchEvent(new CustomEvent("admin:character", { detail: player.id }));
  byId("detail-empty").hidden = true;
  byId("details").hidden = false;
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
  if (tab.id === "tab-tasks" && !state.tasks) loadTasks();
  if (tab.id === "tab-disciple" && !state.disciple) loadDisciple();
  if (tab.id === "tab-inventory" && !state.inventory) loadInventory();
  window.dispatchEvent(new CustomEvent("admin:tab", { detail: tab.id }));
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

async function loadTasks() {
  const player = state.selected;
  const lifetime = state.lifetime;
  if (!player || !lifetime) return;
  const request = ++state.taskRequest;
  const isCurrent = () => state.lifetime === lifetime && state.selected?.id === player.id && state.taskRequest === request;
  taskForm.hidden = true;
  byId("task-browse").hidden = true;
  byId("task-reload").hidden = true;
  setMessage("task-load-message", "Đang tải nhiệm vụ…", "success");
  try {
    const data = await api(playerPath(player, "tasks"));
    if (!isCurrent()) return;
    if (!Array.isArray(data.tasks)) throw new Error("Danh mục nhiệm vụ không hợp lệ.");
    state.tasks = data;
    const current = data.current;
    const task = data.tasks.find(item => item.id === current?.id);
    const step = task?.steps.find(item => item.index === current.index);
    byId("task-current-name").textContent = task?.name || (current?.id >= 0 ? "Nhiệm vụ " + current.id : "Chưa có tiến độ");
    byId("task-current-step").textContent = step ? taskStepLabel(step) + (step.count > 0 ? " · " + count(current.count) + "/" + count(step.count) : "") : "";
    byId("task-query").value = "";
    byId("task-target").replaceChildren();
    showTaskBrowse(data);
    filterTaskCatalog();
    taskForm.hidden = false;
    setMessage("task-load-message");
  } catch (error) {
    if (isCurrent() && error.name !== "AbortError") setMessage("task-load-message", failure(error));
  } finally {
    if (isCurrent()) byId("task-reload").hidden = false;
  }
}

function taskStepLabel(step) {
  return "Bước " + (step.index + 1) + (step.name ? " · " + step.name.replace(/\s+/g, " ").trim() : "");
}

function taskStepMeta(step) {
  return [step.count > 0 ? "Số lượng " + count(step.count) : "",
    step.mapName || (step.mapId >= 0 ? "Bản đồ #" + step.mapId : ""),
    step.npcName || (step.npcId >= 0 ? "NPC #" + step.npcId : "")].filter(Boolean).join(" · ");
}

function canSkipTask(task) {
  return task.skipAllowed === true && Boolean(task.steps?.length);
}

function taskTargetChoice(task, selected) {
  const row = document.createElement("label");
  const radio = document.createElement("input");
  const copy = document.createElement("span");
  const branch = questPlanets[task.planet];
  radio.type = "radio";
  radio.name = "task-target";
  radio.value = String(task.id);
  radio.disabled = !canSkipTask(task);
  radio.checked = !radio.disabled && selected === radio.value;
  row.className = "task-target-row";
  copy.append(guideText("strong", task.name || "Nhiệm vụ " + task.id),
    guideText("span", "ID " + task.id + (branch ? " · Nhánh " + branch : ""), "small-text"));
  if (radio.disabled) {
    const reason = task.skipReason || (!task.steps?.length ? "Nhiệm vụ chưa có bước chơi." : "Chưa thể chuyển tới nhiệm vụ này.");
    copy.append(guideText("span", reason, "small-text"));
  }
  row.append(radio, copy);
  return row;
}

function taskAchievement(task, label) {
  const entry = document.createElement("details");
  entry.className = "guide-entry";
  entry.dataset.search = searchText([label, task.name, task.detail, "id " + task.id].filter(Boolean).join(" "));
  const body = document.createElement("div");
  body.className = "guide-body";
  if (task.detail) body.append(guideText("p", task.detail));
  if (task.count > 0) body.append(guideText("p", "Mục tiêu · " + count(task.count), "small-text"));
  if (task.rewardGem > 0) body.append(guideText("p", "Phần thưởng · " + count(task.rewardGem) + " ngọc", "small-text"));
  entry.append(guideText("summary", task.name + " · ID " + task.id), body);
  return entry;
}

function showTaskBrowse(catalog) {
  const groups = taskBrowseGroups.map(({ id, key, name, search, limit }) => {
    const group = document.createElement("details");
    const list = document.createElement("div");
    const label = ["Nhiệm vụ", name, search].filter(Boolean).join(" ");
    group.id = "task-browse-" + id;
    group.className = "task-browse-group";
    list.className = "task-browse-list";
    group.append(guideText("summary", name));
    const daily = catalog.limits?.[limit];
    if (Number.isInteger(daily)) group.append(guideText("p", "Giới hạn " + count(daily) + " lượt mỗi ngày.", "small-text"));
    for (const task of catalog[key] ?? []) {
      let entry;
      if (id === "achievement") entry = taskAchievement(task, label);
      else if (id === "badge") entry = guideBadgeQuest(task);
      else entry = guideRecurringQuest(task, id, label);
      entry.id = group.id + "-" + task.id;
      entry.dataset.taskId = String(task.id);
      list.append(entry);
    }
    if (!list.childElementCount) list.append(guideText("p", "Máy chủ chưa có nhiệm vụ trong mục này.", "small-text"));
    group.append(list);
    return group;
  });
  byId("task-browse-groups").replaceChildren(...groups);
  byId("task-browse").hidden = false;
}

function filterTaskCatalog() {
  const list = byId("task-target");
  const previous = list.querySelector(":checked")?.value;
  const query = searchText(byId("task-query").value.trim());
  const id = /^(?:id\s*)?#?(\d+)$/.exec(query);
  const words = query.split(/\s+/).filter(Boolean);
  const matchesQuery = (taskId, text) => id ? Number(taskId) === Number(id[1]) : words.every(word => text.includes(word));
  const tasks = state.tasks?.tasks ?? [];
  const matches = tasks.filter(task => !query || matchesQuery(task.id, taskSearch(task)));
  const choices = matches.map(task => taskTargetChoice(task, previous));
  list.replaceChildren(...choices);
  list.hidden = matches.length === 0;
  const total = query ? count(matches.length) + " / " + count(tasks.length) : count(tasks.length);
  byId("task-target-count").textContent = total + " nhiệm vụ chính · " + count(matches.filter(canSkipTask).length) + " có thể chuyển";
  renderTaskSteps(Boolean(previous && list.querySelector(":checked")));

  let hasBrowseMatch = false;
  for (const { id: groupId, name } of taskBrowseGroups) {
    const group = byId("task-browse-" + groupId);
    if (!group) continue;
    const entries = [...group.querySelectorAll("[data-task-id]")];
    let visible = 0;
    for (const entry of entries) {
      entry.hidden = !matchesQuery(entry.dataset.taskId, entry.dataset.search);
      if (!entry.hidden) visible++;
    }
    group.querySelector("summary").textContent = name + " (" + count(visible) + ")";
    group.hidden = Boolean(query) && visible === 0;
    hasBrowseMatch ||= visible > 0;
    if (query) {
      group.dataset.beforeSearch ??= String(group.open);
      group.open = visible > 0;
    } else if (group.dataset.beforeSearch != null) {
      group.open = group.dataset.beforeSearch === "true";
      delete group.dataset.beforeSearch;
    }
  }
  byId("task-browse-empty").hidden = !query || hasBrowseMatch;
}

function taskDestination() {
  const id = byId("task-target").querySelector(":checked")?.value;
  return state.tasks?.tasks.find(task => String(task.id) === id && canSkipTask(task));
}

function renderTaskSteps(keepStep = false) {
  const select = byId("task-step");
  const previous = keepStep ? select.value : "";
  const steps = taskDestination()?.steps ?? [];
  select.replaceChildren(...steps.map(step => new Option(taskStepLabel(step), String(step.index))));
  if (steps.some(step => String(step.index) === previous)) select.value = previous;
  select.disabled = steps.length === 0;
  renderTaskDestination();
}

function renderTaskDestination() {
  const task = taskDestination();
  const step = task?.steps.find(item => String(item.index) === byId("task-step").value);
  const current = state.tasks?.current;
  const detail = byId("task-destination-detail");
  const branchHint = task?.inStory === false ? "Thứ tự đánh quái theo nhánh đã chọn. Khi báo cáo, hãy về nhà của nhân vật." : "";
  detail.textContent = step ? [taskStepMeta(step), step.guide || step.notify, branchHint].filter(Boolean).join("\n").trim() : "";
  detail.hidden = !detail.textContent;
  byId("task-submit").disabled = !step || (current?.id === task.id && current?.index === step.index);
}

async function loadDisciple() {
  const player = state.selected;
  const lifetime = state.lifetime;
  if (!player || !lifetime) return;
  const request = ++state.discipleRequest;
  const isCurrent = () => state.lifetime === lifetime && state.selected?.id === player.id && state.discipleRequest === request;
  discipleForm.hidden = true;
  byId("disciple-reload").hidden = true;
  setMessage("action-message");
  setMessage("disciple-load-message", "Đang tải đệ tử…", "success");
  try {
    const details = await api(playerPath(player, "disciple"));
    if (isCurrent()) renderDisciple(details);
  } catch (error) {
    if (isCurrent() && error.name !== "AbortError") {
      setMessage("disciple-load-message", failure(error));
      byId("disciple-reload").hidden = false;
    }
  }
}

function renderDisciple(details) {
  state.disciple = details;
  discipleForm.hidden = !details.hasDisciple;
  byId("disciple-reload").hidden = false;
  byId("disciple-name").textContent = details.name || "Đệ tử";
  const type = byId("disciple-type");
  const races = ["Trái Đất", "Namek", "Xayda"];
  const forms = ["Đệ tử thường", "Mabư", "Uub", "Kid Beer", "Kid Jiren"];
  const tier = details.tier ?? details.limits?.tier;
  type.textContent = [forms[details.type], races[details.gender], tier == null ? "" : "Bậc giới hạn " + tier]
    .filter(Boolean).join(" · ");
  type.hidden = !details.hasDisciple || !type.textContent;
  setMessage("disciple-load-message", details.hasDisciple ? "" : "Nhân vật chưa có đệ tử.", "success");
  if (!details.hasDisciple) return;

  for (const [suffix, field] of [["hp-max", "hpMax"], ["mp-max", "mpMax"], ["damage", "damage"], ["defense", "defense"], ["crit", "crit"]]) {
    byId("disciple-" + suffix).textContent = count(details.stats[field]);
  }
  const statList = byId("disciple-stats");
  statList.replaceChildren();
  for (const [key, label] of Object.entries(discipleFields)) {
    const group = document.createElement("div");
    const heading = document.createElement("label");
    const input = document.createElement("input");
    input.id = "disciple-stat-" + key;
    input.name = key;
    input.inputMode = "numeric";
    input.pattern = "[0-9]+";
    input.value = String(details.stats[key] ?? "");
    heading.htmlFor = input.id;
    heading.textContent = label;
    group.append(heading, input);
    if (details.limits[key] != null) {
      const hint = document.createElement("p");
      hint.className = "small-text";
      hint.id = input.id + "-limit";
      hint.textContent = (key === "hp" || key === "mp" ? "Tối đa hiện tại " : "Tối đa ") + count(details.limits[key]);
      input.setAttribute("aria-describedby", hint.id);
      group.append(hint);
    }
    statList.append(group);
  }
  const skillList = byId("disciple-skills");
  skillList.replaceChildren(...details.skills.map(discipleSkillRow));
}

function discipleSkillRow(skill) {
  const row = document.createElement("div");
  row.className = "disciple-skill";
  const choices = skill.choices || [];
  const editable = skill.unlocked && skill.editable !== false && choices.length > 0;
  const select = document.createElement("select");
  select.id = "disciple-skill-" + skill.slot;
  select.dataset.slot = String(skill.slot);
  select.disabled = !editable;
  const options = choices.map(choice => new Option(choice.name, String(choice.id)));
  if (!options.some(option => option.value === String(skill.id))) {
    options.unshift(new Option(skill.name || "Chưa học", String(skill.id)));
  }
  select.replaceChildren(...options);
  select.value = String(skill.id);
  const level = document.createElement("input");
  level.id = "disciple-level-" + skill.slot;
  level.type = "number";
  level.inputMode = "numeric";
  level.step = "1";
  level.required = true;
  const setLimits = () => {
    const choice = choices.find(item => String(item.id) === select.value);
    level.disabled = !editable || !choice;
    level.min = String(choice?.minLevel ?? skill.minLevel ?? 1);
    level.max = String(choice?.maxLevel ?? skill.maxLevel ?? 1);
    level.value = select.value === String(skill.id) ? String(skill.level) : level.min;
  };
  select.addEventListener("change", setLimits);
  setLimits();
  const skillGroup = document.createElement("div");
  const skillLabel = document.createElement("label");
  skillLabel.htmlFor = select.id;
  skillLabel.textContent = "Chiêu " + skill.slot;
  skillGroup.append(skillLabel, select);
  if (!skill.unlocked && skill.requiredPower != null) {
    const hint = document.createElement("p");
    hint.className = "small-text";
    hint.textContent = "Mở ở " + count(skill.requiredPower) + " sức mạnh";
    skillGroup.append(hint);
  }
  const levelGroup = document.createElement("div");
  const levelLabel = document.createElement("label");
  levelLabel.htmlFor = level.id;
  levelLabel.textContent = "Cấp";
  levelGroup.append(levelLabel, level);
  row.append(skillGroup, levelGroup);
  return row;
}

function showView(view) {
  closeBossPopup();
  state.view = view;
  for (const name of Object.keys(views)) {
    const active = name === view;
    byId(name + "-view").hidden = !active;
    if (active) byId("nav-" + name).setAttribute("aria-current", "page");
    else byId("nav-" + name).removeAttribute("aria-current");
  }
  byId("workspace-title").textContent = views[view].title;
  byId(views[view].heading).focus();
  if (view === "gifts") loadCatalog(state.catalogPage);
  if (view === "bosses") loadBossData(true);
  const guideReady = view === "guide" ? loadGuide() : null;
  window.dispatchEvent(new CustomEvent("admin:view", { detail: view }));
  return guideReady;
}

async function loadGuide() {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const missing = guideFiles.filter(file => !state.guideSections.has(file));
  if (!missing.length) {
    const planet = byId("guide-planet");
    if (!planet) renderGuideTopics();
    else if (!state.guideTasks.has(planet.value)) loadGuideTasks();
    return;
  }
  const request = ++state.guideRequest;
  const downloads = missing.map(async file => {
    const section = await api("/guide-" + file + ".json");
    if (!Array.isArray(section.entries)) throw new Error("Danh mục hướng dẫn không hợp lệ.");
    if (state.lifetime === lifetime) state.guideSections.set(file, section);
  });
  byId("guide-retry").hidden = true;
  setMessage("guide-message", "Đang tải hướng dẫn…", "success");
  const results = await Promise.allSettled(downloads);
  if (state.lifetime !== lifetime || state.guideRequest !== request) return;
  const partial = results.some(result => result.status === "rejected");
  byId("guide-retry").hidden = !partial;
  setMessage("guide-message", partial ? "Một số mục chưa tải được. Bấm Tải lại hướng dẫn để thử lại." : "");
  renderGuideTopics();
}

async function loadGuideTasks() {
  const planet = byId("guide-planet");
  const lifetime = state.lifetime;
  if (!planet || !lifetime) return;
  const selected = planet.value;
  const request = ++state.guideTaskRequest;
  const results = byId("guide-quest-results");
  const open = new Set(Array.from(results.querySelectorAll("details[open]"), row => row.id));
  const isCurrent = () => state.lifetime === lifetime && state.guideTaskRequest === request && planet.value === selected;
  byId("guide-task-retry").hidden = true;
  let catalog = state.guideTasks.get(selected);
  if (!catalog) {
    results.replaceChildren();
    setMessage("guide-task-message", "Đang tải danh sách nhiệm vụ…", "success");
    filterGuide();
    try {
      const data = await api("/api/tasks?gender=" + selected);
      if (!Array.isArray(data.tasks)) throw new Error("Danh mục nhiệm vụ không hợp lệ.");
      if (!isCurrent()) return;
      catalog = data;
      state.guideTasks.set(selected, data);
    } catch (error) {
      if (isCurrent() && error.name !== "AbortError") {
        setMessage("guide-task-message", failure(error));
        byId("guide-task-retry").hidden = false;
        filterGuide();
      }
      return;
    }
  }
  setMessage("guide-task-message");
  const mainTasks = catalog.tasks;
  const names = new Map(mainTasks.map(task => [task.id, task.name]));
  const rows = mainTasks.filter(task => task.inStory !== false).map(task => guideQuest(task, names));
  const branches = mainTasks.filter(task => task.inStory === false).map(task => guideQuest(task, names));
  const groups = [
    guideTaskGroup("main", "Tuyến chính · " + questPlanets[Number(selected)], rows),
    guideTaskGroup("branches", "Nhánh hành tinh khác", branches),
    guideTaskGroup("side", "Nhiệm vụ phụ hằng ngày", (catalog.sideTasks ?? []).map(task => guideRecurringQuest(task, "side", "Nhiệm vụ phụ hằng ngày Bò Mộng")),
      catalog.limits?.sidePerDay, "Bò Mộng giao ba mức Dễ, Bình thường và Khó. Danh mục hiển thị các mức đã cấu hình."),
    guideTaskGroup("clan", "Nhiệm vụ bang hội", (catalog.clanTasks ?? []).map(task => guideRecurringQuest(task, "clan", "Nhiệm vụ bang hội Dr. Brief")),
      catalog.limits?.clanPerDay, "Dr. Brief giao nhiệm vụ ngẫu nhiên tại Lãnh địa Bang Hội."),
    guideTaskGroup("badge", "Nhiệm vụ huy hiệu", (catalog.badgeTasks ?? []).map(guideBadgeQuest))
  ];
  results.replaceChildren(...groups);
  for (const row of results.querySelectorAll("details")) row.open = open.has(row.id) || (!open.size && row === groups[0]);
  filterGuide();
}

function guideText(tag, text, style) {
  const node = document.createElement(tag);
  if (style) node.className = style;
  node.textContent = text;
  return node;
}

function renderGuideTopics() {
  const results = byId("guide-results");
  const open = new Set(Array.from(results.querySelectorAll("details[open]"), row => row.id));
  const existingCatalog = byId("guide-task-catalog");
  const catalog = existingCatalog || byId("guide-task-template").content.firstElementChild.cloneNode(true);
  const world = state.guideSections.get("world")?.entries ?? [];
  const groups = [];
  for (const [key, title] of guideTopics) {
    const section = state.guideSections.get(key);
    let entries = section?.entries ?? [];
    if (key === "boss-hunting") entries = world.filter(entry => bossGuideIds.has(entry.id));
    if (key === "world") entries = world.filter(entry => !bossGuideIds.has(entry.id));
    if (!entries.length && key !== "quests") continue;
    const group = document.createElement("details");
    group.className = "panel guide-topic";
    group.id = "guide-topic-" + key;
    group.open = open.has(group.id);
    const body = document.createElement("div");
    body.className = "guide-topic-content";
    if (key === "quests") body.append(catalog);
    for (const entry of entries) {
      const article = guideArticle(entry, title);
      article.open = open.has(article.id);
      body.append(article);
    }
    group.append(guideText("summary", title), body);
    groups.push(group);
  }
  results.replaceChildren(...groups);
  filterGuide();
  if (!existingCatalog) loadGuideTasks();
}

function guideArticle(entry, topic) {
  const details = document.createElement("details");
  details.className = "guide-entry";
  details.id = "guide-" + entry.id;
  details.dataset.search = searchText([topic, entry.title, entry.summary,
    ...(entry.keywords ?? []), ...(entry.steps ?? []), ...(entry.notes ?? [])].filter(Boolean).join(" "));
  const body = document.createElement("div");
  body.className = "guide-body";
  if (entry.summary) body.append(guideText("p", entry.summary));
  if (entry.steps?.length) {
    const list = document.createElement("ol");
    list.append(...entry.steps.map(step => guideText("li", step)));
    body.append(list);
  }
  for (const note of entry.notes ?? []) body.append(guideText("p", note, "guide-note"));
  if (entry.sources?.length) {
    const sources = document.createElement("div");
    sources.className = "guide-sources";
    for (const source of entry.sources) {
      const link = guideText("a", source.label);
      link.href = guideSource + encodeURI(source.path) + "#L" + source.line;
      link.target = "_blank";
      link.rel = "noopener noreferrer";
      sources.append(link);
    }
    body.append(sources);
  }
  details.append(guideText("summary", entry.title), body);
  return details;
}

function taskSearch(task) {
  return searchText(["danh mục nhiệm vụ chính theo hành tinh", "id " + task.id, task.name, task.detail, questPlanets[task.planet],
    ...(task.steps ?? []).flatMap(step => [step.name, step.notify, step.guide, taskStepMeta(step)])].filter(Boolean).join(" "));
}

function guideTaskGroup(key, name, entries, dailyLimit, note) {
  const group = document.createElement("details");
  group.className = "guide-task-group";
  group.id = "guide-task-group-" + key;
  group.append(guideText("summary", name + " (" + count(entries.length) + ")"));
  if (note) group.append(guideText("p", note, "small-text"));
  if (Number.isInteger(dailyLimit)) group.append(guideText("p", "Giới hạn " + count(dailyLimit) + " lượt mỗi ngày.", "small-text"));
  if (entries.length) group.append(...entries);
  else group.append(guideText("p", "Máy chủ chưa có nhiệm vụ trong mục này.", "small-text"));
  return group;
}

function guideQuest(task, names) {
  const details = document.createElement("details");
  details.className = "guide-entry";
  details.id = "guide-task-" + task.id;
  details.dataset.search = taskSearch(task);
  const body = document.createElement("div");
  body.className = "guide-body";
  if (task.detail) body.append(guideText("p", task.detail));
  const list = document.createElement("ol");
  for (const step of task.steps) {
    const item = document.createElement("li");
    item.append(guideText("strong", step.name || "Bước " + (step.index + 1)));
    const objective = taskStepMeta(step);
    if (objective) item.append(guideText("p", objective, "small-text"));
    if (step.guide) item.append(guideText("p", step.guide, "guide-note"));
    if (step.notify && step.notify.trim() !== step.guide?.trim()) item.append(guideText("p", step.notify, "small-text"));
    list.append(item);
  }
  if (list.children.length) body.append(list);
  const next = names.get(task.nextId);
  if (next) body.append(guideText("p", "Tiếp theo · " + next + " · ID " + task.nextId, "small-text"));
  if (task.terminal) body.append(guideText("p", "Mốc kết thúc tuyến nhiệm vụ.", "small-text"));
  const planet = task.planet == null ? "" : " · " + questPlanets[task.planet];
  details.append(guideText("summary", task.name + " · ID " + task.id + planet), body);
  return details;
}

function guideRecurringQuest(task, category, label) {
  const details = document.createElement("details");
  details.className = "guide-entry";
  details.id = "guide-" + category + "-task-" + task.id;
  details.dataset.search = searchText(["danh mục nhiệm vụ", label, task.name, "id " + task.id, ...questLevels].join(" "));
  const body = document.createElement("div");
  body.className = "guide-body";
  const levels = document.createElement("dl");
  levels.className = "guide-task-levels";
  for (const { level, min, max, available } of task.levels ?? []) {
    const quantity = min === max ? count(min) : count(min) + "–" + count(max);
    const label = quantity + (available === false ? " · Chưa có trong menu NPC" : "");
    levels.append(guideText("dt", questLevels[level] ?? "Cấp " + level), guideText("dd", label));
  }
  if (levels.children.length) body.append(levels);
  details.append(guideText("summary", task.name + " · ID " + task.id), body);
  return details;
}

function guideBadgeQuest(task) {
  const details = document.createElement("details");
  details.className = "guide-entry";
  details.id = "guide-badge-task-" + task.id;
  const reward = task.rewardItemName || (task.rewardItemId != null ? "Vật phẩm #" + task.rewardItemId
    : task.rewardEffectId != null ? "Hiệu ứng #" + task.rewardEffectId : "");
  details.dataset.search = searchText(["danh mục nhiệm vụ huy hiệu", task.name, reward, "id " + task.id].filter(Boolean).join(" "));
  const body = document.createElement("div");
  body.className = "guide-body";
  body.append(guideText("p", "Mục tiêu · " + count(task.count)));
  if (reward) body.append(guideText("p", "Phần thưởng · " + reward + (task.rewardDays > 0 ? " · " + count(task.rewardDays) + " ngày" : "")));
  details.append(guideText("summary", task.name + " · ID " + task.id), body);
  return details;
}

function filterGuide() {
  const results = byId("guide-results");
  const search = searchText(byId("guide-query").value.trim()).split(/\s+/).filter(Boolean);
  const panels = results.querySelectorAll(".guide-topic, .guide-task-catalog, .guide-task-group");
  const taskStatus = byId("guide-task-message");
  if (search.length && !state.guideOpenBeforeSearch) {
    state.guideOpenBeforeSearch = new Set(Array.from(panels).filter(panel => panel.open).map(panel => panel.id));
  } else if (!search.length && state.guideOpenBeforeSearch) {
    for (const panel of panels) panel.open = state.guideOpenBeforeSearch.has(panel.id);
    state.guideOpenBeforeSearch = null;
  }
  for (const entry of results.querySelectorAll(".guide-entry")) {
    entry.hidden = !search.every(word => entry.dataset.search.includes(word));
  }
  for (const panel of panels) {
    const hasTaskStatus = taskStatus && !taskStatus.hidden && panel.contains(taskStatus);
    panel.hidden = search.length > 0 && !hasTaskStatus && !panel.querySelector(".guide-entry:not([hidden])");
    if (search.length && !panel.hidden) panel.open = true;
  }
  byId("guide-empty").hidden = !search.length || !panels.length || Boolean(results.querySelector(".guide-topic:not([hidden])"));
}

function itemName(item) {
  return item.name?.trim() || "Vật phẩm chưa đặt tên";
}

function itemImage(item) {
  const frame = document.createElement("span");
  frame.className = "item-art";
  const fallback = document.createElement("span");
  fallback.className = "item-art-placeholder";
  fallback.textContent = "Không ảnh";
  frame.append(fallback);
  if (Number.isInteger(item?.iconId) && item.iconId >= 0) {
    const image = document.createElement("img");
    image.alt = "";
    image.width = 48;
    image.height = 48;
    image.loading = "lazy";
    image.decoding = "async";
    image.addEventListener("error", () => {
      image.remove();
      fallback.hidden = false;
    }, { once: true });
    fallback.hidden = true;
    image.src = "/item-icons/" + item.iconId + ".png";
    frame.append(image);
  }
  return frame;
}

function itemFacts(item, options = item.variants?.[0]?.options ?? item.options ?? []) {
  const facts = [];
  if (item.powerRequire > 0) facts.push("Yêu cầu sức mạnh " + count(item.powerRequire));
  for (const option of options) {
    const label = option.label?.trim();
    if (label) facts.push(label);
  }
  return facts;
}

function itemStats(facts, limit = facts.length) {
  const list = document.createElement("ul");
  list.className = "item-stats";
  facts.slice(0, limit).forEach(fact => {
    const line = document.createElement("li");
    line.className = "stat-chip";
    line.textContent = fact;
    list.append(line);
  });
  if (facts.length > limit) {
    const remaining = document.createElement("li");
    remaining.className = "stat-chip stat-remainder";
    remaining.textContent = "+" + count(facts.length - limit) + " chỉ số";
    list.append(remaining);
  }
  return list;
}

let optionPickerSerial = 0;

function createItemOptionEditor(choices = [], values = [], { unique = false, allowLegacy = false, onChange = () => {} } = {}) {
  const element = document.createElement("div");
  const list = document.createElement("div");
  const add = document.createElement("button");
  element.className = "option-editor";
  list.className = "option-editor-rows";
  add.type = "button";
  add.className = "button secondary";
  add.textContent = "Thêm chỉ số";
  element.append(list, add);

  const maxRows = 127;
  const rows = [];
  let definitions = new Map();
  let selectable = [];
  let disabled = false;
  let baseline = "";
  const title = option => option?.label || option?.name?.replaceAll("#", "").trim() || "Chỉ số " + option?.id;
  const currentValues = () => rows.map(row => [row.id, row.value.value === "" ? null : Number(row.value.value)]);
  const optionFor = row => definitions.get(row.id) ?? (row.original.id === row.id ? row.original : null);

  function updateAdd() {
    add.disabled = disabled || !selectable.length || rows.length >= maxRows
      || (unique && selectable.every(option => rows.some(row => row.id === option.id)));
  }

  function addRow(original = {}) {
    const id = "item-option-" + ++optionPickerSerial;
    const field = document.createElement("div");
    const choice = document.createElement("div");
    const choiceLabel = document.createElement("label");
    const input = document.createElement("input");
    const popup = document.createElement("div");
    const results = document.createElement("ul");
    const status = document.createElement("p");
    const parameter = document.createElement("div");
    const valueLabel = document.createElement("label");
    const value = document.createElement("input");
    const remove = document.createElement("button");
    const row = { field, input, value, original, id: original.id ?? null, refresh, lock };
    let matches = [];
    let active = -1;
    field.className = "option-editor-row";
    choice.className = "option-editor-choice";
    choiceLabel.htmlFor = input.id = id;
    choiceLabel.textContent = "Chỉ số";
    input.type = "text";
    input.autocomplete = "off";
    input.placeholder = "Tìm tên hoặc ID";
    input.setAttribute("role", "combobox");
    input.setAttribute("aria-autocomplete", "list");
    input.setAttribute("aria-expanded", "false");
    input.setAttribute("aria-controls", id + "-choices");
    popup.className = "option-editor-popup";
    popup.hidden = true;
    results.id = id + "-choices";
    results.setAttribute("role", "listbox");
    results.setAttribute("aria-label", "Danh sách chỉ số");
    status.className = "small-text option-editor-no-results";
    status.setAttribute("role", "status");
    status.textContent = "Không tìm thấy chỉ số.";
    popup.append(results, status);
    choice.append(choiceLabel, input, popup);
    valueLabel.htmlFor = value.id = id + "-value";
    valueLabel.textContent = "Giá trị";
    value.type = "number";
    value.inputMode = "numeric";
    value.step = "1";
    value.value = original.param ?? "";
    parameter.append(valueLabel, value);
    remove.type = "button";
    remove.className = "button quiet option-editor-remove";
    remove.textContent = "Bỏ";
    field.append(choice, parameter, remove);

    function refresh() {
      const option = optionFor(row);
      input.value = option ? title(option) : "";
      value.min = String(option?.minParam ?? 0);
      value.max = String(option?.maxParam ?? 65_535);
      value.disabled = disabled || row.id == null;
      remove.setAttribute("aria-label", option ? "Bỏ chỉ số " + title(option) : "Bỏ dòng chỉ số");
    }

    function close() {
      popup.hidden = true;
      input.setAttribute("aria-expanded", "false");
      input.removeAttribute("aria-activedescendant");
      active = -1;
      refresh();
    }

    function lock() {
      input.disabled = remove.disabled = disabled;
      if (disabled) close();
      else refresh();
    }

    function choose(option) {
      if (row.id !== option.id) value.value = "";
      row.id = option.id;
      close();
      onChange();
      value.focus();
    }

    function show(query = "") {
      const text = searchText(query.trim().replace(/^#/, ""));
      const used = unique ? new Set(rows.filter(other => other !== row).map(other => other.id)) : null;
      matches = selectable.filter(option => !used?.has(option.id)
        && searchText(title(option) + " " + (option.name ?? "") + " " + option.id).includes(text));
      active = -1;
      input.removeAttribute("aria-activedescendant");
      results.replaceChildren(...matches.map(option => {
        const entry = document.createElement("li");
        const code = document.createElement("span");
        entry.id = id + "-choice-" + option.id;
        entry.setAttribute("role", "option");
        entry.setAttribute("aria-selected", "false");
        entry.textContent = title(option);
        code.className = "small-text";
        code.textContent = "#" + option.id;
        entry.append(code);
        entry.addEventListener("click", () => choose(option));
        return entry;
      }));
      status.hidden = matches.length > 0;
      popup.hidden = false;
      results.scrollTop = 0;
      input.setAttribute("aria-expanded", "true");
    }

    function highlight(index) {
      results.children[active]?.setAttribute("aria-selected", "false");
      active = index;
      const entry = results.children[index];
      entry.setAttribute("aria-selected", "true");
      input.setAttribute("aria-activedescendant", entry.id);
      entry.scrollIntoView({ block: "nearest" });
    }

    input.addEventListener("focus", () => { input.select(); show(); });
    input.addEventListener("click", () => { if (popup.hidden) show(); });
    input.addEventListener("input", () => show(input.value));
    input.addEventListener("blur", close);
    input.addEventListener("keydown", event => {
      if (event.isComposing) return;
      if (event.key === "ArrowDown" || event.key === "ArrowUp") {
        event.preventDefault();
        if (popup.hidden) show();
        if (!matches.length) return;
        const next = event.key === "ArrowDown" ? active + 1 : (active < 0 ? matches.length - 1 : active - 1);
        highlight((next + matches.length) % matches.length);
      } else if (event.key === "Enter") {
        event.preventDefault();
        if (popup.hidden) show();
        else if (matches.length) choose(matches[active < 0 ? 0 : active]);
      } else if (event.key === "Escape" && !popup.hidden) {
        event.stopPropagation();
        close();
      }
    });
    results.addEventListener("pointerdown", event => event.preventDefault());
    value.addEventListener("input", onChange);
    remove.addEventListener("click", () => {
      const index = rows.indexOf(row);
      rows.splice(index, 1);
      field.remove();
      updateAdd();
      (rows[index]?.input ?? rows[index - 1]?.input ?? add).focus();
      onChange();
    });
    rows.push(row);
    list.append(field);
    lock();
    updateAdd();
    return row;
  }

  function setChoices(options) {
    definitions = new Map(options.map(option => [option.id, option]));
    selectable = options.filter(option => option.selectable !== false);
    rows.forEach(row => row.refresh());
    updateAdd();
  }

  function reset(options = []) {
    list.replaceChildren();
    rows.length = 0;
    options.forEach(addRow);
    baseline = JSON.stringify(currentValues());
    updateAdd();
  }

  function readRows(preview) {
    const seen = new Set();
    return rows.flatMap(row => {
      const option = definitions.get(row.id);
      const min = option?.minParam ?? 0;
      const max = option?.maxParam ?? 65_535;
      const text = row.value.value;
      const param = Number(text);
      const oldValue = allowLegacy && row.id === row.original.id && param === row.original.param;
      let error = "";
      if ((!option || option.selectable === false) && !oldValue) error = "Chọn tên chỉ số trong danh sách.";
      else if (unique && seen.has(row.id)) error = "Chỉ chọn một lần chỉ số " + title(option) + ".";
      else if (!/^-?\d+$/.test(text) || !Number.isSafeInteger(param) || (!oldValue && (param < min || param > max))) {
        error = "Giá trị " + title(optionFor(row)) + " phải là số nguyên từ " + count(min) + " đến " + count(max) + ".";
      }
      if (error) {
        if (preview) return [];
        (option ? row.value : row.input).focus();
        throw new Error(error);
      }
      seen.add(row.id);
      return [preview ? { ...optionFor(row), param } : { id: row.id, param }];
    });
  }

  function addOption(option = {}) {
    if (disabled) return;
    const current = option.id != null && rows.find(row => row.id === option.id);
    if (current) {
      current.value.focus();
      return;
    }
    if (add.disabled || (option.id != null && !selectable.some(choice => choice.id === option.id))) return;
    const row = addRow(option);
    (option.id == null ? row.input : row.value).focus();
    onChange();
  }

  add.addEventListener("click", () => addOption());
  setChoices(choices);
  reset(values);
  return {
    element, setChoices, reset, add: addOption,
    isDirty: () => JSON.stringify(currentValues()) !== baseline,
    read: () => readRows(false),
    preview: () => readRows(true),
    setDisabled: locked => {
      if (disabled === locked) return;
      disabled = locked;
      rows.forEach(row => row.lock());
      updateAdd();
    }
  };
}

const inventoryOptionsEditor = createItemOptionEditor([], [], { allowLegacy: true });
const giftOptionsEditor = createItemOptionEditor([], [], { unique: true, onChange: renderGiftStats });
const optionChoiceRequests = new WeakMap();
byId("inventory-options").append(inventoryOptionsEditor.element);
byId("item-options").append(giftOptionsEditor.element);

async function loadOptionChoices(context, item, editor, messageId, isSelected) {
  const request = (optionChoiceRequests.get(editor) ?? 0) + 1;
  optionChoiceRequests.set(editor, request);
  editor.setChoices([]);
  editor.setDisabled(true);
  setMessage(messageId);
  if (!item) return;

  const lifetime = state.lifetime;
  const isCurrent = () => state.lifetime === lifetime && optionChoiceRequests.get(editor) === request && isSelected();
  setMessage(messageId, "Đang tải danh sách chỉ số…", "success");
  try {
    const data = await api("/api/item-options?context=" + context + "&itemId=" + encodeURIComponent(item.id));
    if (!isCurrent()) return;
    editor.setChoices(data.options);
    editor.setDisabled(!data.options.length);
    setMessage(messageId, data.options.length ? "" : "Món này không có chỉ số cho phép chỉnh.", "success");
  } catch (error) {
    if (isCurrent() && error.name !== "AbortError") setMessage(messageId, failure(error));
  }
}

function resetInventory() {
  ++state.inventoryRequest;
  state.inventory = null;
  state.inventoryContainer = "bag";
  state.inventorySlot = null;
  state.inventoryBusy = false;
  state.inventoryStale = false;
  state.inventoryConfirmation = null;
  if (inventoryConfirmDialog.open) inventoryConfirmDialog.close();
  byId("inventory-content").hidden = true;
  byId("inventory-editor").hidden = true;
  byId("inventory-reload").disabled = false;
  inventoryOptionsEditor.reset();
  setMessage("inventory-message");
  setMessage("inventory-action-message");
  window.dispatchEvent(new Event("admin:inventory-reset"));
}

function activeInventoryContainer() {
  return state.inventory?.containers.find(container => container.id === state.inventoryContainer);
}

function activeInventoryItem() {
  return activeInventoryContainer()?.items.find(item => item.slot === state.inventorySlot);
}

function updateInventoryControls() {
  const { inventoryBusy: busy, inventoryStale: stale } = state;
  const locked = busy || stale || !activeInventoryItem()?.token;
  byId("inventory-reload").disabled = busy;
  byId("inventory-container").disabled = busy;
  byId("inventory-item-fields").disabled = locked;
  byId("inventory-equipment-fields").disabled = locked;
  byId("inventory-delete").disabled = locked;
  for (const button of byId("inventory-slots").querySelectorAll("button")) {
    button.disabled = busy || button.dataset.batchDisabled === "true";
  }
  window.dispatchEvent(new Event("admin:inventory-controls"));
}

function renderInventoryEditor() {
  const item = activeInventoryItem();
  byId("inventory-editor").hidden = !item || state.inventoryBatchMode;
  if (!item) return;

  byId("inventory-icon").replaceChildren(itemImage(item));
  byId("inventory-item-name").textContent = itemName(item);
  byId("inventory-item-meta").textContent = "Ô " + count(item.slot + 1) + " · ID " + item.id;
  const summary = item.options.map(option => {
    const name = option.name?.trim().replaceAll("#", String(option.param));
    const label = name || "ID " + option.id + " = " + count(option.param);
    return option.editable ? label : label + " · Hệ thống";
  });
  const optionSummary = byId("inventory-option-summary");
  optionSummary.replaceChildren(...(summary.length ? [itemStats(summary)] : []));
  byId("inventory-quantity").value = String(item.quantity);
  byId("inventory-quantity").readOnly = state.inventoryContainer === "body";
  inventoryOptionsEditor.reset(item.options.filter(option => option.editable));
  loadOptionChoices("inventory", item, inventoryOptionsEditor, "inventory-options-status", () => activeInventoryItem() === item);
  const expiry = item.expiry;
  byId("inventory-expiry-field").hidden = !expiry;
  byId("inventory-expiry-mode").value = "";
  byId("inventory-expiry-days-field").hidden = true;
  byId("inventory-expiry-days").value = expiry?.remainingDays > 0 ? String(expiry.remainingDays) : "1";
  byId("inventory-expiry-days").max = String(expiry?.maxDays ?? 65_535);
  byId("inventory-expiry-current").textContent = !expiry?.timed ? "Vĩnh viễn" : expiry.remainingDays
    ? "Còn " + count(expiry.remainingDays) + " ngày · Dự kiến hết hạn " + dateForAdmin(expiry.expiresAt)
    : "Đã hết hạn";
  byId("inventory-upgrade-level").value = String(item.upgradeLevel ?? 0);
  byId("inventory-upgrade-level").max = String(item.maxUpgradeLevel);
  byId("inventory-opened-stars").value = String(item.openedStars ?? 0);
  byId("inventory-opened-stars").min = String(item.minimumOpenedStars ?? item.filledStars ?? 0);
  byId("inventory-opened-stars").max = String(item.maxOpenedStars);
  byId("inventory-filled-stars").textContent = "Đã ép " + count(item.filledStars ?? 0) + " sao.";
  const choices = item.activationSets ?? [];
  const selected = String(item.activationId ?? 0);
  const activations = [new Option("Không kích hoạt", "0"),
    ...choices.map(choice => new Option(choice.name, String(choice.id)))];
  if (selected !== "0" && !choices.some(choice => String(choice.id) === selected)) {
    activations.push(new Option("Bộ hiện tại · ID " + selected, selected));
  }
  const activation = byId("inventory-activation");
  activation.replaceChildren(...activations);
  activation.value = selected;
  byId("inventory-level-field").hidden = !(item.maxUpgradeLevel > 0);
  byId("inventory-stars-field").hidden = !(item.maxOpenedStars > 0);
  byId("inventory-activation-field").hidden = !choices.length;
  inventoryEquipmentForm.hidden = !(item.maxUpgradeLevel > 0 || item.maxOpenedStars > 0 || choices.length);
}

function renderInventorySlots() {
  const container = activeInventoryContainer();
  const items = new Map((container?.items ?? []).map(item => [item.slot, item]));
  const capacity = container?.capacity ?? 0;
  const nodes = [];
  for (let slot = 0; slot < capacity; slot++) {
    const row = document.createElement("li");
    row.dataset.slot = String(slot);
    const item = items.get(slot);
    const control = document.createElement(item ? "button" : "span");
    control.className = "inventory-slot";
    const number = document.createElement("span");
    number.className = "small-text";
    number.textContent = "Ô " + count(slot + 1);
    if (item) {
      control.type = "button";
      control.setAttribute("aria-label", number.textContent + " · " + itemName(item) + " · Số lượng " + count(item.quantity));
      control.setAttribute("aria-pressed", String(state.inventoryBatchMode ? isBatchSlotSelected(container.id, slot) : slot === state.inventorySlot));
      const details = document.createElement("span");
      details.className = "inventory-slot-copy";
      const name = document.createElement("strong");
      name.className = "inventory-slot-name";
      name.textContent = itemName(item);
      const qty = document.createElement("span");
      qty.className = "small-text";
      qty.textContent = "×" + count(item.quantity);
      details.append(number, name, qty);
      control.append(itemImage(item), details);
      if (state.inventoryBatchMode) {
        control.dataset.batchDisabled = String(!(item.maxUpgradeLevel > 0 || item.maxOpenedStars > 0 || item.activationSets?.length));
        const indicator = document.createElement("span");
        indicator.className = "batch-mark";
        indicator.setAttribute("aria-hidden", "true");
        control.append(indicator);
      }
      control.addEventListener("click", () => {
        if (state.inventoryBatchMode) {
          toggleBatchSlot(container, item, control);
          return;
        }
        state.inventorySlot = slot;
        for (const button of byId("inventory-slots").querySelectorAll("button")) {
          button.setAttribute("aria-pressed", String(button === control));
        }
        if (!state.inventoryStale) setMessage("inventory-action-message");
        renderInventoryEditor();
        updateInventoryControls();
        byId("inventory-item-name").focus();
      });
    } else {
      control.classList.add("inventory-slot-empty");
      number.append(" · Trống");
      control.append(number);
    }
    row.append(control);
    nodes.push(row);
  }
  byId("inventory-slots").replaceChildren(...nodes);
  byId("inventory-capacity").textContent = count(items.size) + " / " + count(capacity) + " ô đã dùng";
  renderInventoryEditor();
  updateInventoryControls();
}

function showInventory(snapshot, keepSlot) {
  state.inventory = snapshot;
  state.inventoryStale = false;
  const containers = snapshot.containers;
  if (!activeInventoryContainer()) state.inventoryContainer = containers[0]?.id ?? "";
  if (!keepSlot || !activeInventoryItem()) state.inventorySlot = null;
  const select = byId("inventory-container");
  select.replaceChildren(...containers.map(container => new Option(container.label, container.id)));
  select.value = state.inventoryContainer;
  byId("inventory-live-note").hidden = !snapshot.online;
  byId("inventory-content").hidden = false;
  window.dispatchEvent(new Event("admin:inventory-snapshot"));
  renderInventorySlots();
}

async function loadInventory() {
  const player = state.selected;
  const lifetime = state.lifetime;
  if (!player || !lifetime || state.inventoryBusy) return;
  const token = activeInventoryItem()?.token;
  const request = ++state.inventoryRequest;
  const isCurrent = () => state.lifetime === lifetime && state.selected?.id === player.id && state.inventoryRequest === request;
  state.inventoryBusy = true;
  updateInventoryControls();
  setMessage("inventory-action-message");
  setMessage("inventory-message", "Đang tải kho đồ…", "success");
  try {
    const snapshot = await api(playerPath(player, "inventory"));
    if (!isCurrent()) return;
    const updated = snapshot.containers.find(container => container.id === state.inventoryContainer)
      ?.items.find(item => item.slot === state.inventorySlot);
    showInventory(snapshot, Boolean(token && updated?.token === token));
    setMessage("inventory-message");
  } catch (error) {
    if (isCurrent() && error.name !== "AbortError") setMessage("inventory-message", failure(error));
  } finally {
    if (isCurrent()) {
      state.inventoryBusy = false;
      updateInventoryControls();
    }
  }
}

function requestInventoryMutation(action, changes = {}) {
  const item = activeInventoryItem();
  const player = state.selected;
  if (!item?.token || !player || state.inventoryBusy || state.inventoryStale) return;
  const { id: container, label } = activeInventoryContainer();
  const body = { action, container, slot: item.slot, token: item.token, ...changes };
  if (action !== "delete" && !state.inventory.online) {
    mutateInventory(player, body);
    return;
  }
  state.inventoryConfirmation = { player, body };
  const deleting = action === "delete";
  byId("inventory-confirm-title").textContent = deleting ? "Xóa vật phẩm" : "Lưu thay đổi kho đồ";
  byId("inventory-confirm-submit").textContent = deleting ? "Xóa vật phẩm" : "Lưu và ngắt kết nối";
  const location = itemName(item) + " · " + label + " · Ô " + count(item.slot + 1) + " · " + player.name + ".";
  const deletion = deleting ? " Xóa " + count(item.quantity) + " vật phẩm trong ô này." : "";
  const disconnect = state.inventory.online ? " Nhân vật sẽ bị ngắt kết nối để lưu thay đổi." : "";
  byId("inventory-confirm-text").textContent = location + deletion + disconnect;
  inventoryConfirmDialog.showModal();
}

async function mutateInventory(player, body) {
  const lifetime = state.lifetime;
  const item = activeInventoryItem();
  if (!lifetime || !item || state.selected?.id !== player.id || state.inventoryBusy || state.inventoryStale
      || state.inventoryContainer !== body.container || item.slot !== body.slot || item.token !== body.token) return;
  const request = ++state.inventoryRequest;
  const isCurrent = () => state.lifetime === lifetime && state.selected?.id === player.id && state.inventoryRequest === request;
  state.inventoryBusy = true;
  updateInventoryControls();
  setMessage("inventory-action-message", "Đang lưu thay đổi…", "success");
  try {
    const snapshot = await api(playerPath(player, "inventory"), { body });
    if (!isCurrent()) return;
    showInventory(snapshot, body.action !== "delete");
    const message = snapshot.message || "Đã lưu kho đồ.";
    setMessage("inventory-action-message", message, "success");
    if (snapshot.disconnected) {
      state.selected = { ...state.selected, online: false };
      renderDetails(true);
      setMessage("inventory-message", "Nhân vật đã ngắt kết nối để lưu kho đồ.", "success");
    }
    refreshPlayers();
  } catch (error) {
    if (isCurrent() && error.name !== "AbortError") {
      state.inventoryStale = error.status === 409;
      const message = failure(error) + (state.inventoryStale ? " Bấm Tải lại để cập nhật kho đồ." : "");
      setMessage("inventory-action-message", message);
    }
  } finally {
    if (isCurrent()) {
      state.inventoryBusy = false;
      updateInventoryControls();
    }
  }
}

function inventoryInteger(field, label, minimum, maximum) {
  const value = field.value.trim();
  if (!/^\d+$/.test(value) || Number(value) < minimum || Number(value) > maximum) {
    throw new Error(label + " phải là số nguyên từ " + count(minimum) + " đến " + count(maximum) + ".");
  }
  return Number(value);
}

function canCustomizeGift(item) {
  return Boolean(item && !item.giftRestriction && !item.giftEffect);
}

function loadGiftOptionChoices(item) {
  loadOptionChoices("gift", canCustomizeGift(item) ? item : null, giftOptionsEditor, "gift-options-status",
    () => state.giftItem?.id === item?.id && canCustomizeGift(state.giftItem));
}

function renderGiftItem(item) {
  if (state.previewItem === item) return;
  const sameItem = state.previewItem?.id === item?.id;
  const customizableChanged = canCustomizeGift(state.previewItem) !== canCustomizeGift(item);
  state.previewItem = item;
  if (!sameItem || customizableChanged) {
    giftOptionsEditor.reset();
    loadGiftOptionChoices(item);
  }
  const sourceSelect = byId("gift-source");
  const previousSource = sameItem ? sourceSelect.value : "";
  const variants = item?.variants ?? [];
  sourceSelect.replaceChildren(...variants.map(variant => new Option(variant.label, String(variant.id))));
  if (variants.some(variant => String(variant.id) === previousSource)) sourceSelect.value = previousSource;
  sourceSelect.disabled = variants.length < 2 || Boolean(item?.giftRestriction || item?.giftEffect);
  byId("gift-source-field").hidden = sourceSelect.disabled;
  byId("chosen-icon").replaceChildren(itemImage(item));
  byId("chosen-item").textContent = item ? itemName(item) : "Chọn vật phẩm trong danh mục";
  setMessage("chosen-gift-restriction", item?.giftRestriction || "");
  const meta = item ? "ID " + item.id + (item.nameSource === "unresolved" ? " · Chưa xác định tên cụ thể" : "") : "";
  byId("chosen-item-meta").textContent = meta;
  const templateDescription = item?.description?.trim();
  const description = [templateDescription && templateDescription !== itemName(item) ? templateDescription : null,
    item?.useNote].filter(Boolean).join(" ");
  const descriptionNode = byId("chosen-item-description");
  descriptionNode.textContent = description;
  descriptionNode.hidden = !description;
  byId("chosen-stat-block").hidden = !item;
}

function selectedGiftVariant(item) {
  const source = byId("gift-source").value;
  return item.variants?.find(variant => String(variant.id) === source) ?? item.variants?.[0];
}

function renderGiftStats() {
  const item = state.giftItem;
  if (!item) return;
  const variant = selectedGiftVariant(item);
  const options = variant?.options ?? item.options ?? [];
  const overrides = canCustomizeGift(item) ? giftOptionsEditor.preview() : [];
  const edited = new Set(overrides.map(option => option.id));
  const facts = itemFacts(item, options.filter(option => !edited.has(option.id)));
  for (const option of overrides) {
    const name = option.name?.trim();
    facts.push(name?.includes("#") ? name.replaceAll("#", count(option.param))
      : (option.label || name || "Chỉ số " + option.id) + " · " + count(option.param));
  }
  byId("chosen-stats").replaceChildren(...(facts.length ? [itemStats(facts)] : []));
  const note = variant?.detail?.trim() || (facts.length ? "" : "Nguồn này không có chỉ số hiển thị.");
  byId("chosen-stats-note").textContent = note;
  byId("chosen-stats-note").hidden = !note;
}

function updateGift() {
  const item = state.giftItem;
  const recipient = state.recipient;
  renderGiftItem(item);
  byId("chosen-recipient").textContent = recipient ? recipient.name + " · ID " + recipient.id : "";
  byId("recipient-card").hidden = !recipient;
  byId("give-submit").disabled = state.sendingGift || !item || !recipient || Boolean(item.giftRestriction);
  byId("gift-option-fields").hidden = !canCustomizeGift(item);
  byId("gift-option-fields").disabled = state.sendingGift;
  byId("gift-effect-note").hidden = !item?.giftEffect;
  renderGiftStats();
  for (const row of byId("catalog-rows").rows) {
    const selected = row.dataset.itemId === String(item?.id);
    row.dataset.selected = String(selected);
    const button = row.querySelector("button");
    button.setAttribute("aria-pressed", String(selected));
    button.textContent = selected ? "Đã chọn" : "Chọn";
  }
}

function pickRecipient(player) {
  state.recipient = player;
  clearTimeout(state.recipientTimer);
  ++state.recipientRequest;
  byId("recipient-query").value = "";
  byId("recipient-results").replaceChildren();
  byId("recipient-results").hidden = true;
  setMessage("recipient-message");
  setMessage("gift-message");
  updateGift();
}

function showItems(items, total, page, pageSize) {
  const list = byId("catalog-rows");
  list.replaceChildren();
  const updated = items.find(item => item.id === state.giftItem?.id);
  if (updated) state.giftItem = updated;
  for (const item of items) {
    const row = list.insertRow();
    row.dataset.itemId = String(item.id);
    const card = document.createElement("div");
    card.className = "catalog-item";
    const identity = document.createElement("div");
    identity.className = "item-identity";
    const name = document.createElement("strong");
    name.className = "item-name";
    name.textContent = itemName(item);
    const id = document.createElement("span");
    id.className = "small-text";
    id.textContent = "ID " + item.id;
    const facts = itemFacts(item);
    identity.append(name, id);
    if (facts.length) identity.append(itemStats(facts, 3));
    card.append(itemImage(item), identity);
    row.insertCell().append(card);
    const button = document.createElement("button");
    button.type = "button";
    button.className = "button secondary";
    button.textContent = "Chọn";
    button.setAttribute("aria-label", "Chọn " + itemName(item) + " ID " + item.id);
    button.addEventListener("click", () => {
      const retry = state.giftItem?.id === item.id && byId("gift-options-status").dataset.kind === "error"
        && !byId("gift-options-status").hidden;
      state.giftItem = item;
      setMessage("gift-message");
      updateGift();
      if (retry) loadGiftOptionChoices(item);
      byId(state.recipient ? "quantity" : "recipient-query").focus();
    });
    row.insertCell().append(button);
  }
  const lastPage = Math.max(1, Math.ceil(total / pageSize));
  state.catalogPage = page;
  byId("catalog-total").textContent = count(total) + " vật phẩm";
  byId("catalog-range").textContent = total ? "Trang " + count(page) + " / " + count(lastPage) : "";
  byId("catalog-table-wrap").hidden = !items.length;
  byId("catalog-table-wrap").scrollTop = 0;
  byId("catalog-prev").disabled = page <= 1;
  byId("catalog-next").disabled = page >= lastPage;
  setMessage("catalog-message", items.length ? "" : "Không tìm thấy vật phẩm.", "success");
  updateGift();
}

async function loadCatalog(page = 1) {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const version = ++state.itemRequest;
  const query = byId("item-query").value.trim();
  byId("catalog-table-wrap").hidden = true;
  byId("catalog-prev").disabled = true;
  byId("catalog-next").disabled = true;
  byId("catalog-retry").hidden = true;
  setMessage("catalog-message", "Đang tải danh mục…", "success");
  try {
    const data = await api("/api/items?q=" + encodeURIComponent(query) + "&page=" + page);
    if (state.lifetime === lifetime && version === state.itemRequest && byId("item-query").value.trim() === query) {
      showItems(data.items, data.total, data.page, data.pageSize);
    }
  } catch (error) {
    if (state.lifetime === lifetime && version === state.itemRequest && error.name !== "AbortError") {
      setMessage("catalog-message", failure(error));
      byId("catalog-retry").hidden = false;
    }
  }
}

async function loadRecipients(query) {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const version = ++state.recipientRequest;
  const results = byId("recipient-results");
  setMessage("recipient-message", "Đang tìm nhân vật…", "success");
  try {
    const { players } = await api("/api/players?q=" + encodeURIComponent(query));
    if (state.lifetime !== lifetime || version !== state.recipientRequest) return;
    results.replaceChildren();
    for (const player of players) {
      const choice = document.createElement("button");
      choice.type = "button";
      choice.textContent = player.name + " · ID " + player.id + (player.online ? " · Online" : " · Offline");
      choice.addEventListener("click", () => {
        pickRecipient(player);
        byId("quantity").focus();
      });
      results.append(choice);
    }
    results.hidden = !players.length;
    setMessage("recipient-message", players.length ? "" : "Không tìm thấy nhân vật.", "success");
  } catch (error) {
    if (state.lifetime === lifetime && version === state.recipientRequest && error.name !== "AbortError") {
      setMessage("recipient-message", failure(error));
    }
  }
}

function playerPath(player, action) {
  return "/api/players/" + encodeURIComponent(player.id) + "/" + action;
}

function replaceChoices(select, prompt, choices) {
  const selected = select.value;
  const options = [{ value: "", label: prompt }, ...choices];
  const sameChoices = select.options.length === options.length
    && options.every((option, index) => select.options[index].value === option.value);
  if (sameChoices) {
    options.forEach((option, index) => {
      if (select.options[index].textContent !== option.label) select.options[index].textContent = option.label;
    });
  } else {
    select.replaceChildren(...options.map(option => new Option(option.label, option.value)));
    select.value = choices.some(option => option.value === selected) ? selected : "";
  }
  select.disabled = choices.length === 0;
}

function searchText(value) {
  return String(value).toLocaleLowerCase("vi-VN").normalize("NFD").replace(/\p{Diacritic}/gu, "").replace(/đ/g, "d");
}

const bossModeLabels = { original: "Triệu hồi theo kịch bản gốc", unavailable: "Theo điều kiện trong game" };

function bossChoice() {
  return state.bosses.find(boss => String(boss.id) === state.selectedBossId);
}

function renderBossMode() {
  const boss = bossChoice();
  const detail = byId("boss-mode-detail");
  const label = bossModeLabels[boss?.mode];
  detail.dataset.mode = boss?.mode || "";
  const explanation = boss?.reason
    || (boss?.mode === "original" ? "Giữ các giai đoạn, kỹ năng và phần thưởng trong game."
      : "Boss này xuất hiện khi đủ điều kiện trong game.");
  detail.textContent = boss ? ["ID " + boss.id, boss.group, label, explanation].filter(Boolean).join(" · ") : "";
  detail.hidden = !boss;
  renderBossMaps();
}

function closeBossPopup() {
  byId("boss-popup").hidden = true;
  byId("boss-query").setAttribute("aria-expanded", "false");
  byId("boss-query").removeAttribute("aria-activedescendant");
  state.activeBossOption = -1;
}

function openBossPopup() {
  if (!byId("boss-popup").hidden) return;
  byId("boss-popup").hidden = false;
  byId("boss-query").setAttribute("aria-expanded", "true");
  renderBosses();
}

function renderBosses() {
  if (byId("boss-popup").hidden) return;
  const query = searchText(byId("boss-query").value.trim());
  const group = byId("boss-group").value;
  state.bossMatches = state.bosses.filter(boss => {
    const searchable = [boss.name, boss.id, boss.group].join(" ");
    return (!group || boss.group === group) && searchText(searchable).includes(query);
  });
  const list = byId("boss-suggestions");
  list.replaceChildren();
  state.activeBossOption = -1;
  byId("boss-query").removeAttribute("aria-activedescendant");
  for (const [index, boss] of state.bossMatches.entries()) {
    const option = document.createElement("div");
    option.id = "boss-option-" + index;
    option.className = "boss-option";
    option.dataset.index = String(index);
    option.dataset.mode = boss.mode || "";
    option.setAttribute("role", "option");
    option.setAttribute("aria-selected", "false");
    const name = document.createElement("strong");
    name.className = "boss-option-name";
    name.textContent = boss.name;
    const meta = document.createElement("span");
    meta.className = "small-text boss-option-meta";
    meta.textContent = ["ID " + boss.id, boss.group, bossModeLabels[boss.mode]].filter(Boolean).join(" · ");
    option.append(name, meta);
    if (boss.mode === "unavailable" && boss.reason) {
      const reason = document.createElement("span");
      reason.className = "small-text";
      reason.textContent = boss.reason;
      option.append(reason);
    }
    list.append(option);
  }
  list.scrollTop = 0;
  const notice = state.bossMatches.length ? "" : state.bossCatalogReady ? "Không tìm thấy boss phù hợp."
    : state.loadingBossData ? "Đang tải danh sách boss…" : "Chưa tải được danh sách boss.";
  setMessage("boss-suggestion-status", notice);
}

function highlightBoss(index) {
  const previous = byId("boss-option-" + state.activeBossOption);
  if (previous) previous.setAttribute("aria-selected", "false");
  const active = byId("boss-option-" + index);
  if (!active) return;
  state.activeBossOption = index;
  active.setAttribute("aria-selected", "true");
  byId("boss-query").setAttribute("aria-activedescendant", active.id);
  active.scrollIntoView({ block: "nearest" });
}

function pickBoss(boss) {
  if (!boss) return;
  state.selectedBossId = String(boss.id);
  byId("boss-query").value = boss.name;
  byId("boss-query").focus();
  closeBossPopup();
  setMessage("boss-action-message");
  renderBossMode();
}

function updateSpawnAvailable() {
  const boss = bossChoice();
  byId("spawn-submit").disabled = state.sendingBoss || !state.bossMapsReady || !boss ||
    boss.mode !== "original" || ["boss-map", "boss-zone"].some(id => byId(id).value === "");
}

function renderBossMaps() {
  const query = searchText(byId("boss-map-query").value.trim());
  const boss = bossChoice();
  const canSpawn = boss?.mode === "original";
  const matches = canSpawn ? state.maps.filter(map => searchText(map.name + " " + map.id).includes(query)
    && (!boss.mapIds?.length || boss.mapIds.includes(map.id))) : [];
  byId("boss-map-query").disabled = !canSpawn || !state.bossMapsReady;
  const prompt = !canSpawn ? (boss ? "Boss này theo điều kiện trong game" : "Chọn boss trước")
    : matches.length ? "Chọn bản đồ" : "Không tìm thấy bản đồ phù hợp";
  replaceChoices(byId("boss-map"), prompt, matches.map(map => ({
    value: String(map.id), label: map.name + " · ID " + map.id
  })));
  renderBossZones();
}

function renderBossZones() {
  const current = state.maps.find(map => String(map.id) === byId("boss-map").value);
  const zones = current?.zones || [];
  const select = byId("boss-zone");
  replaceChoices(select, current && !zones.length ? "Chưa có khu đang mở" : "Chọn khu", zones.map(zone => ({
    value: String(zone.id), label: "Khu " + zone.id + " · " + count(zone.players) + " đang online"
  })));
  const selected = zones.find(zone => String(zone.id) === select.value);
  const detail = selected ? count(selected.players) + " người đang online trong khu này." : "";
  if (byId("boss-zone-detail").textContent !== detail) byId("boss-zone-detail").textContent = detail;
  for (const [id, size] of [["boss-x", current?.width], ["boss-y", current?.height]]) {
    const field = byId(id);
    field.disabled = !selected;
    if (Number.isInteger(size) && size > 0) field.max = String(size - 1);
    else field.removeAttribute("max");
  }
  updateSpawnAvailable();
}

async function loadBossData(reload = false) {
  const lifetime = state.lifetime;
  if (!lifetime || state.loadingBossData) return;
  state.loadingBossData = true;
  byId("boss-retry").hidden = true;
  if (!state.bossMapsReady) setMessage("boss-catalog-message", "Đang tải danh sách boss và bản đồ…", "success");
  if (!state.bossCatalogReady) renderBosses();
  try {
    const [catalog, world] = await Promise.all([
      reload || !state.bossCatalogReady ? api("/api/bosses") : null,
      api("/api/maps")
    ]);
    if (state.lifetime !== lifetime) return;
    if (catalog) {
      state.bosses = catalog.bosses;
      state.bossCatalogReady = true;
      const groups = [...new Set(state.bosses.map(boss => boss.group).filter(Boolean))].sort((a, b) => a.localeCompare(b, "vi"));
      replaceChoices(byId("boss-group"), "Tất cả nhóm", groups.map(group => ({ value: group, label: group })));
      renderBosses();
      renderBossMode();
    }
    state.maps = world.maps;
    state.bossMapsReady = true;
    renderBossMaps();
    setMessage("boss-catalog-message");
  } catch (error) {
    if (state.lifetime === lifetime && error.name !== "AbortError") {
      state.bossMapsReady = false;
      updateSpawnAvailable();
      setMessage("boss-catalog-message", failure(error));
      byId("boss-retry").hidden = false;
    }
  } finally {
    if (state.lifetime === lifetime) {
      state.loadingBossData = false;
      if (!state.bossCatalogReady) renderBosses();
    }
  }
}

async function submit(form, path, body, messageId, done) {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const button = form.querySelector('[type="submit"]');
  if (button.disabled) return;
  button.disabled = true;
  if (form === giveForm) {
    state.sendingGift = true;
    byId("gift-option-fields").disabled = true;
  }
  if (form === spawnForm) state.sendingBoss = true;
  setMessage(messageId);
  const playerId = state.selected?.id;
  const messageStillRelevant = () => messageId !== "action-message" || state.selected?.id === playerId;
  try {
    const data = await api(path, { body });
    if (state.lifetime !== lifetime) return;
    const message = data.message || "Thao tác thành công.";
    if (messageStillRelevant()) {
      setMessage(messageId, message, "success");
      done?.(message, data);
    } else {
      toast(message);
    }
    refresh();
  } catch (error) {
    if (state.lifetime === lifetime && error.name !== "AbortError" && messageStillRelevant()) {
      setMessage(messageId, failure(error));
    }
  } finally {
    if (form === giveForm) {
      state.sendingGift = false;
      updateGift();
    } else if (form === spawnForm) {
      state.sendingBoss = false;
      updateSpawnAvailable();
    } else {
      button.disabled = false;
    }
  }
}

byId("player-query").addEventListener("input", () => {
  clearTimeout(state.playerTimer);
  ++state.playerRequest;
  state.playerTimer = setTimeout(refreshPlayers, 230);
});

for (const view of Object.keys(views)) {
  byId("nav-" + view).addEventListener("click", () => showView(view));
}
byId("guide-query").addEventListener("input", filterGuide);
byId("guide-results").addEventListener("change", event => {
  if (event.target.id === "guide-planet") loadGuideTasks();
});
byId("guide-results").addEventListener("click", event => {
  if (event.target.id === "guide-task-retry") loadGuideTasks();
});
byId("guide-retry").addEventListener("click", loadGuide);

byId("gift-selected").addEventListener("click", () => {
  if (!state.selected) return;
  pickRecipient(state.selected);
  showView("gifts");
});

const bossQuery = byId("boss-query");
const bossLookup = byId("boss-lookup");
const bossSuggestions = byId("boss-suggestions");

bossQuery.addEventListener("focus", openBossPopup);
bossQuery.addEventListener("click", openBossPopup);
bossQuery.addEventListener("input", () => {
  state.selectedBossId = "";
  setMessage("boss-action-message");
  renderBossMode();
  if (byId("boss-popup").hidden) openBossPopup();
  else renderBosses();
});

bossQuery.addEventListener("keydown", event => {
  if (event.isComposing) return;
  const open = !byId("boss-popup").hidden;
  if (event.key === "Escape" && open) {
    event.preventDefault();
    closeBossPopup();
  } else if (event.key === "Enter") {
    event.preventDefault();
    if (open) pickBoss(state.bossMatches[Math.max(0, state.activeBossOption)]);
  } else if (event.key === "ArrowDown" || event.key === "ArrowUp") {
    event.preventDefault();
    if (!open) openBossPopup();
    const length = state.bossMatches.length;
    if (!length) return;
    const current = state.activeBossOption;
    const index = event.key === "ArrowDown" ? (current + 1) % length : current <= 0 ? length - 1 : current - 1;
    highlightBoss(index);
  }
});

bossSuggestions.addEventListener("mousedown", event => {
  if (event.target.closest(".boss-option")) event.preventDefault();
});
bossSuggestions.addEventListener("click", event => {
  const option = event.target.closest(".boss-option");
  if (option) pickBoss(state.bossMatches[Number(option.dataset.index)]);
});
document.addEventListener("pointerdown", event => {
  if (!byId("boss-popup").hidden && !bossLookup.contains(event.target)) closeBossPopup();
});
document.addEventListener("focusin", event => {
  if (!byId("boss-popup").hidden && !bossLookup.contains(event.target)) closeBossPopup();
});

byId("boss-group").addEventListener("change", event => {
  const group = event.currentTarget.value;
  if (state.selectedBossId && group && bossChoice()?.group !== group) {
    state.selectedBossId = "";
    bossQuery.value = "";
  }
  renderBosses();
  renderBossMode();
});
byId("boss-retry").addEventListener("click", () => loadBossData(true));
byId("boss-map-query").addEventListener("input", renderBossMaps);
byId("boss-map").addEventListener("change", () => {
  byId("boss-zone").value = "";
  renderBossZones();
});
byId("boss-zone").addEventListener("change", renderBossZones);
spawnForm.addEventListener("change", () => setMessage("boss-action-message"));

spawnForm.addEventListener("submit", event => {
  event.preventDefault();
  const boss = bossChoice();
  if (!boss || byId("spawn-submit").disabled) return;
  const body = {
    bossId: Number(boss.id),
    mapId: Number(byId("boss-map").value),
    zoneId: Number(byId("boss-zone").value)
  };
  for (const axis of ["x", "y"]) {
    const value = byId("boss-" + axis).value;
    if (value !== "") body[axis] = Number(value);
  }
  submit(spawnForm, "/api/bosses/spawn", body, "boss-action-message");
});

byId("catalog-prev").addEventListener("click", () => loadCatalog(state.catalogPage - 1));
byId("catalog-next").addEventListener("click", () => loadCatalog(state.catalogPage + 1));
byId("catalog-retry").addEventListener("click", () => loadCatalog(state.catalogPage));
byId("item-query").addEventListener("input", () => {
  clearTimeout(state.itemTimer);
  ++state.itemRequest;
  state.catalogPage = 1;
  byId("catalog-prev").disabled = true;
  byId("catalog-next").disabled = true;
  state.itemTimer = setTimeout(loadCatalog, 230);
});

byId("recipient-query").addEventListener("input", event => {
  clearTimeout(state.recipientTimer);
  ++state.recipientRequest;
  const query = event.currentTarget.value.trim();
  byId("recipient-results").hidden = true;
  byId("recipient-results").replaceChildren();
  setMessage("recipient-message");
  if (query) state.recipientTimer = setTimeout(() => loadRecipients(query), 230);
});
byId("clear-recipient").addEventListener("click", () => {
  pickRecipient(null);
  byId("recipient-query").focus();
});

byId("gift-source").addEventListener("change", () => {
  setMessage("gift-message");
  renderGiftStats();
});
giveForm.addEventListener("submit", event => {
  event.preventDefault();
  const recipient = state.recipient;
  const itemId = state.giftItem?.id;
  if (!recipient || itemId === undefined || state.giftItem.giftRestriction) return;
  const quantity = Number(byId("quantity").value);
  if (!Number.isInteger(quantity) || quantity < 1 || quantity > 100) {
    setMessage("gift-message", "Nhập số lượng từ 1 đến 100.");
    return;
  }
  let options;
  try {
    options = canCustomizeGift(state.giftItem) ? giftOptionsEditor.read() : [];
  } catch (error) {
    setMessage("gift-message", error.message);
    return;
  }
  const payload = { itemId, quantity, options };
  const variant = selectedGiftVariant(state.giftItem);
  if (variant && !state.giftItem.giftEffect) payload.source = variant.id;
  submit(giveForm, playerPath(recipient, "give"), payload, "gift-message");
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

byId("task-open-catalog").addEventListener("click", async () => {
  const lifetime = state.lifetime;
  await showView("guide");
  if (state.lifetime !== lifetime || state.view !== "guide") return;
  const catalog = byId("guide-task-catalog");
  if (!catalog) return;
  byId("guide-query").value = "";
  filterGuide();
  byId("guide-topic-quests").open = true;
  catalog.open = true;
  catalog.querySelector("summary").focus();
});
byId("task-reload").addEventListener("click", loadTasks);
byId("task-query").addEventListener("input", filterTaskCatalog);
byId("task-target").addEventListener("change", () => renderTaskSteps());
byId("task-step").addEventListener("change", renderTaskDestination);
taskForm.addEventListener("submit", event => {
  event.preventDefault();
  const player = state.selected;
  const task = taskDestination();
  const step = task?.steps.find(item => String(item.index) === byId("task-step").value);
  if (!player || !task || !step) return;
  const body = { taskId: task.id, taskIndex: step.index };
  if (state.tasks.current?.id >= 0 && state.tasks.current.index >= 0) {
    body.expectedTaskId = state.tasks.current.id;
    body.expectedTaskIndex = state.tasks.current.index;
  }
  submit(taskForm, playerPath(player, "stats"), body, "action-message", loadTasks);
});

byId("inventory-reload").addEventListener("click", loadInventory);
byId("inventory-container").addEventListener("change", event => {
  state.inventoryContainer = event.currentTarget.value;
  state.inventorySlot = null;
  if (!state.inventoryStale) setMessage("inventory-action-message");
  renderInventorySlots();
});
byId("inventory-delete").addEventListener("click", () => requestInventoryMutation("delete"));
byId("inventory-cancel").addEventListener("click", () => inventoryConfirmDialog.close());
inventoryConfirmDialog.addEventListener("close", () => {
  state.inventoryConfirmation = null;
});
byId("inventory-confirm-form").addEventListener("submit", event => {
  event.preventDefault();
  const confirmation = state.inventoryConfirmation;
  if (!confirmation) return;
  inventoryConfirmDialog.close();
  if (state.inventory?.online) confirmation.body.confirmDisconnect = true;
  mutateInventory(confirmation.player, confirmation.body);
});

byId("inventory-expiry-mode").addEventListener("change", event => {
  byId("inventory-expiry-days-field").hidden = event.currentTarget.value !== "timed";
});
inventoryItemForm.addEventListener("submit", event => {
  event.preventDefault();
  const item = activeInventoryItem();
  if (!item || state.inventoryBusy || state.inventoryStale) return;
  const changes = {};
  try {
    const quantity = byId("inventory-quantity");
    if (quantity.value !== String(item.quantity)) {
      changes.quantity = inventoryInteger(quantity, "Số lượng", 1, 2_147_483_647);
    }
    if (inventoryOptionsEditor.isDirty()) changes.options = inventoryOptionsEditor.read();
    if (item.expiry) {
      const mode = byId("inventory-expiry-mode").value;
      if (mode === "timed") changes.expiryDays = inventoryInteger(byId("inventory-expiry-days"), "Số ngày còn lại", 1, item.expiry.maxDays);
      else if (mode === "permanent" && item.expiry.timed) changes.expiryDays = 0;
    }
  } catch (error) {
    setMessage("inventory-action-message", error.message);
    return;
  }
  if (Object.keys(changes).length) requestInventoryMutation("update", changes);
  else setMessage("inventory-action-message", "Bạn chưa chỉnh vật phẩm.");
});

inventoryEquipmentForm.addEventListener("submit", event => {
  event.preventDefault();
  const item = activeInventoryItem();
  if (!item || state.inventoryBusy || state.inventoryStale) return;
  const changes = {};
  try {
    if (item.maxUpgradeLevel > 0) {
      const level = byId("inventory-upgrade-level");
      if (level.value !== String(item.upgradeLevel ?? 0)) {
        changes.upgradeLevel = inventoryInteger(level, "Cấp nâng cấp", 0, item.maxUpgradeLevel);
      }
    }
    if (item.maxOpenedStars > 0) {
      const opened = byId("inventory-opened-stars");
      if (opened.value !== String(item.openedStars ?? 0)) {
        changes.openedStars = inventoryInteger(opened, "Số ô sao", Number(opened.min), item.maxOpenedStars);
      }
    }
    if (item.activationSets?.length) {
      const activation = Number(byId("inventory-activation").value);
      if (activation !== (item.activationId ?? 0)) changes.activationId = activation;
    }
  } catch (error) {
    setMessage("inventory-action-message", error.message);
    return;
  }
  if (Object.keys(changes).length) requestInventoryMutation("equipment", changes);
  else setMessage("inventory-action-message", "Bạn chưa chỉnh trang bị.");
});

byId("disciple-reload").addEventListener("click", loadDisciple);
discipleForm.addEventListener("submit", event => {
  event.preventDefault();
  const player = state.selected;
  const details = state.disciple;
  if (!player || !details?.hasDisciple) return;
  const stats = {};
  for (const key of Object.keys(discipleFields)) {
    const value = byId("disciple-stat-" + key).value.trim();
    if (!value || value === String(details.stats[key] ?? "")) continue;
    if (!/^\d+$/.test(value)) {
      setMessage("action-message", discipleFields[key] + " phải là số nguyên không âm.");
      return;
    }
    if (key !== "hp" && key !== "mp" && details.limits[key] != null && BigInt(value) > BigInt(details.limits[key])) {
      setMessage("action-message", discipleFields[key] + " tối đa " + count(details.limits[key]) + " ở bậc hiện tại.");
      return;
    }
    stats[key] = value;
  }
  const skills = [];
  for (const skill of details.skills) {
    const select = byId("disciple-skill-" + skill.slot);
    const level = byId("disciple-level-" + skill.slot);
    if (select.disabled || level.disabled) continue;
    const id = Number(select.value);
    const point = Number(level.value);
    if (id === skill.id && point === skill.level) continue;
    if (!Number.isInteger(point) || point < Number(level.min) || point > Number(level.max)) {
      setMessage("action-message", "Chiêu " + skill.slot + " phải từ cấp " + level.min + " đến " + level.max + ".");
      return;
    }
    skills.push({ slot: skill.slot, id, level: point });
  }
  const changes = {};
  if (Object.keys(stats).length) changes.stats = stats;
  if (skills.length) changes.skills = skills;
  if (!Object.keys(changes).length) {
    setMessage("action-message", "Bạn chưa thay đổi chỉ số hoặc chiêu của đệ tử.");
    return;
  }
  submit(discipleForm, playerPath(player, "disciple"), changes, "action-message", (_, updated) => {
    if (updated.disconnected) {
      state.selected = { ...state.selected, online: false };
      renderDetails(true);
    }
    renderDisciple(updated);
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
  if (!byId("gifts-view").hidden) loadCatalog(state.catalogPage);
  if (!byId("guide-view").hidden) loadGuide();
  if (!byId("tasks-panel").hidden && !state.tasks) loadTasks();
  if (!byId("disciple-panel").hidden && !state.disciple) loadDisciple();
  if (!byId("inventory-panel").hidden && !state.inventory) loadInventory();
  window.dispatchEvent(new CustomEvent("admin:view", { detail: state.view }));
  if (!byId("character-panel").hidden) window.dispatchEvent(new CustomEvent("admin:tab", { detail: "tab-character" }));
  state.refreshTimer = setInterval(refresh, 5000);
}

window.addEventListener("pagehide", () => {
  closeBossPopup();
  resetInventory();
  state.lifetime?.abort();
  state.lifetime = null;
  state.overviewBusy = false;
  state.loadingBossData = false;
  clearInterval(state.refreshTimer);
  clearTimeout(state.playerTimer);
  clearTimeout(state.itemTimer);
  clearTimeout(state.recipientTimer);
  clearTimeout(state.toastTimer);
});

window.addEventListener("pageshow", startPolling);
