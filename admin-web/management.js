"use strict";

const manageDialog = byId("manage-confirm-dialog");
let manageConfirmation = null;
const management = {
  batch: new Map(),
  batchPreview: null,
  character: null,
  characterRequest: 0,
  characterBusy: false,
  account: null,
  accountId: null,
  accountRequest: 0,
  accountListRequest: 0,
  accountTimer: 0,
  accountBusy: false,
  events: null,
  eventsBusy: false
};

function confirmManagement(title, message, action) {
  manageConfirmation = action;
  byId("manage-confirm-title").textContent = title;
  byId("manage-confirm-text").textContent = message;
  manageDialog.showModal();
}

byId("manage-confirm-cancel").addEventListener("click", () => manageDialog.close());
manageDialog.addEventListener("close", () => { manageConfirmation = null; });
byId("manage-confirm-form").addEventListener("submit", event => {
  event.preventDefault();
  const action = manageConfirmation;
  manageDialog.close();
  action?.();
});

function managementNode(tag, text, className = "") {
  const node = document.createElement(tag);
  node.textContent = text;
  node.className = className;
  return node;
}

function managementButton(text, action, kind = "secondary") {
  const button = managementNode("button", text, "button " + kind);
  button.type = "button";
  button.addEventListener("click", action);
  return button;
}

function dateForAdmin(value) {
  if (value == null || value === "") return "—";
  const date = new Date(value);
  return Number.isNaN(date.valueOf()) ? String(value) : new Intl.DateTimeFormat("vi-VN", {
    dateStyle: "short", timeStyle: "short"
  }).format(date);
}

const batchKey = (container, slot) => container + ":" + slot;
const batchForm = byId("inventory-batch-form");
const batchActivation = byId("batch-activation");

function isBatchSlotSelected(container, slot) {
  return management.batch.has(batchKey(container, slot));
}

function clearBatchPreview() {
  management.batchPreview = null;
  byId("inventory-batch-results").replaceChildren();
  byId("batch-apply-button").disabled = true;
  setMessage("inventory-batch-message");
}

function updateBatchControls() {
  const blocked = !state.inventoryBatchMode || state.inventoryBusy || state.inventoryStale;
  byId("inventory-batch-mode").disabled = state.inventoryBusy;
  batchForm.querySelector("fieldset").disabled = blocked;
  byId("batch-preview-button").disabled = blocked || !management.batch.size;
  byId("batch-apply-button").disabled = blocked || !management.batchPreview?.canApply;
}

function renderBatchSelection() {
  const entries = Array.from(management.batch.values());
  byId("inventory-batch-count").textContent = count(entries.length) + " / 40 ô đã chọn";
  const chips = entries.map(entry => managementButton(
    entry.label + " · Ô " + count(entry.slot + 1) + " · " + itemName(entry.item),
    () => {
      management.batch.delete(batchKey(entry.container, entry.slot));
      clearBatchPreview();
      renderBatchSelection();
      renderInventorySlots();
    }
  ));
  byId("inventory-batch-selection").replaceChildren(...chips);
  const selected = batchActivation.value;
  const commonSets = (entries[0]?.item.activationSets ?? []).filter(set =>
    entries.every(entry => entry.item.activationSets?.some(choice => choice.id === set.id))
  );
  const choices = [new Option("Giữ nguyên", "")];
  if (entries.length && entries.every(entry => entry.item.activationSets?.length)) {
    choices.push(new Option("Bỏ kích hoạt", "0"));
  }
  choices.push(...commonSets.map(set => new Option(set.name, String(set.id))));
  batchActivation.replaceChildren(...choices);
  if (choices.some(choice => choice.value === selected)) batchActivation.value = selected;
  updateBatchControls();
}

function toggleBatchSlot(container, item, control) {
  if (state.inventoryBusy || !item.token) return;
  const key = batchKey(container.id, item.slot);
  if (management.batch.has(key)) {
    management.batch.delete(key);
  } else if (management.batch.size < 40) {
    management.batch.set(key, { container: container.id, label: container.label, slot: item.slot, token: item.token, item });
  } else {
    setMessage("inventory-batch-message", "Mỗi lần có thể chọn tối đa 40 ô.");
    return;
  }
  control.setAttribute("aria-pressed", String(management.batch.has(key)));
  clearBatchPreview();
  renderBatchSelection();
}

function describeBatchEquipment(item) {
  if (!item) return "—";
  const parts = ["Cấp +" + count(item.upgradeLevel ?? 0), count(item.openedStars ?? 0) + " ô sao"];
  if (item.activationId) {
    parts.push(item.activationSets?.find(set => set.id === item.activationId)?.name ?? "Bộ " + item.activationId);
  }
  const attack = item.options?.filter(option => option.id === 50) ?? [];
  if (attack.length) parts.push("Sức đánh +" + count(attack.reduce((sum, option) => sum + Number(option.param), 0)) + "%");
  return parts.join(" · ");
}

function renderBatchPreview(result, body) {
  const rows = result.changes.map(change => {
    const row = managementNode("div", "", "manage-record");
    const label = management.batch.get(batchKey(change.container, change.slot))?.label ?? change.container;
    row.append(managementNode("strong", itemName(change.after ?? change.before) + " · " + label + " · Ô " + count(change.slot + 1)));
    row.append(managementNode("span", "Hiện tại · " + describeBatchEquipment(change.before), "small-text"));
    row.append(managementNode("span", change.changed ? "Sau khi lưu · " + describeBatchEquipment(change.after) : "Giữ nguyên", "small-text"));
    return row;
  });
  byId("inventory-batch-results").replaceChildren(...rows);
  management.batchPreview = { token: result.previewToken, online: result.online, body, canApply: result.changes.some(change => change.changed) };
  setMessage("inventory-batch-message", result.message || "Đã xem trước thay đổi.", "success");
}

async function runInventoryBatch(body) {
  const lifetime = state.lifetime;
  const player = state.selected;
  if (!lifetime || !player || state.inventoryBusy || state.inventoryStale) return;
  const request = ++state.inventoryRequest;
  const current = () => state.lifetime === lifetime && state.selected?.id === player.id && state.inventoryRequest === request;
  state.inventoryBusy = true;
  updateInventoryControls();
  setMessage("inventory-batch-message", body.preview ? "Đang xem trước…" : "Đang lưu trang bị…", "success");
  try {
    const result = await api(playerPath(player, "inventory-batch"), { body });
    if (!current()) return;
    if (body.preview) {
      renderBatchPreview(result, body);
    } else {
      management.batch.clear();
      clearBatchPreview();
      showInventory(result, false);
      setMessage("inventory-batch-message", result.message || "Đã lưu trang bị.", "success");
      if (result.disconnected) setMessage("inventory-message", "Nhân vật đã ngắt kết nối để lưu kho đồ.", "success");
      refreshPlayers();
    }
  } catch (error) {
    if (!current() || error.name === "AbortError") return;
    clearBatchPreview();
    if (error.status === 409) state.inventoryStale = true;
    setMessage("inventory-batch-message", failure(error) + (state.inventoryStale ? " Bấm Tải lại và chọn lại các ô." : ""));
  } finally {
    if (current()) {
      state.inventoryBusy = false;
      updateInventoryControls();
    }
  }
}

byId("inventory-batch-mode").addEventListener("click", () => {
  state.inventoryBatchMode = !state.inventoryBatchMode;
  byId("inventory-batch-mode").setAttribute("aria-pressed", String(state.inventoryBatchMode));
  batchForm.hidden = !state.inventoryBatchMode;
  if (!state.inventoryBatchMode) {
    management.batch.clear();
    clearBatchPreview();
  }
  renderBatchSelection();
  renderInventorySlots();
});
batchForm.addEventListener("input", clearBatchPreview);
batchForm.addEventListener("submit", event => {
  event.preventDefault();
  if (!management.batch.size) return;
  const body = { items: Array.from(management.batch.values(), ({ container, slot, token }) => ({ container, slot, token })), preview: true };
  try {
    for (const [field, id, label, min, max] of [
      ["upgradeLevel", "batch-level", "Cấp nâng cấp", 0, 8],
      ["openedStars", "batch-stars", "Ô sao", 0, 10],
      ["attackPercent", "batch-attack", "Phần trăm sức đánh", 1, 100]
    ]) {
      const input = byId(id);
      if (input.value !== "") body[field] = inventoryInteger(input, label, min, max);
    }
    if (batchActivation.value !== "") body.activationId = Number(batchActivation.value);
  } catch (error) {
    setMessage("inventory-batch-message", error.message);
    return;
  }
  if (Object.keys(body).length === 2) {
    setMessage("inventory-batch-message", "Chọn ít nhất một thay đổi.");
    return;
  }
  runInventoryBatch(body);
});
byId("batch-apply-button").addEventListener("click", () => {
  const preview = management.batchPreview;
  if (!preview?.canApply || !preview.token) return;
  const playerId = state.selected.id;
  confirmManagement("Áp dụng thay đổi trang bị",
    "Cập nhật " + count(preview.body.items.length) + " ô của " + state.selected.name + "." +
      (preview.online ? " Nhân vật sẽ bị ngắt kết nối để lưu thay đổi." : ""),
    () => {
      if (state.selected?.id === playerId && management.batchPreview === preview) {
        runInventoryBatch({ ...preview.body, preview: false, previewToken: preview.token,
          ...(preview.online ? { confirmDisconnect: true } : {}) });
      }
    }
  );
});
window.addEventListener("admin:inventory-controls", updateBatchControls);
window.addEventListener("admin:inventory-reset", () => {
  state.inventoryBatchMode = false;
  management.batch.clear();
  batchForm.reset();
  batchForm.hidden = true;
  byId("inventory-batch-mode").setAttribute("aria-pressed", "false");
  clearBatchPreview();
  renderBatchSelection();
});
window.addEventListener("admin:inventory-snapshot", () => {
  for (const [key, entry] of management.batch) {
    const item = state.inventory.containers.find(container => container.id === entry.container)?.items.find(row => row.slot === entry.slot);
    if (!item || item.token !== entry.token) management.batch.delete(key);
  }
  clearBatchPreview();
  renderBatchSelection();
});

const characterForm = byId("character-form");
const characterTier = byId("character-tier");
const characterIntrinsic = byId("character-intrinsic");
const characterStatLabels = { baseHp: "HP gốc", baseMp: "KI gốc", baseDamage: "Sức đánh gốc", baseDefense: "Giáp gốc", baseCrit: "Chí mạng gốc" };
const characterStatMinimums = { baseHp: 2, baseMp: 1, baseDamage: 1, baseDefense: 0, baseCrit: 0 };

function characterInput(id, title, value, min, max) {
  const wrap = managementNode("div", "");
  const label = managementNode("label", title);
  label.htmlFor = id;
  const input = document.createElement("input");
  Object.assign(input, { id, type: "number", inputMode: "numeric", step: "1", min: String(min), max: String(max), value: String(value) });
  wrap.append(label, input);
  return wrap;
}

function updateCharacterTier() {
  const tier = management.character.tiers.find(row => String(row.tier) === characterTier.value);
  for (const key of Object.keys(characterStatLabels)) {
    const field = byId("character-" + key);
    field.max = String(tier?.[key] ?? "");
    const note = byId("character-" + key + "-limit");
    note.textContent = tier?.[key] == null ? "" : "Tối đa " + count(tier[key]);
  }
}

function updateCharacterIntrinsic(resetParameters) {
  const choice = management.character.intrinsicChoices.find(row => String(row.id) === characterIntrinsic.value);
  byId("character-intrinsic-values").hidden = !choice || !choice.id;
  if (!choice?.id) return;
  const current = management.character.intrinsic;
  for (const [id, key] of [["character-intrinsic-first", "param1"], ["character-intrinsic-second", "param2"]]) {
    const input = byId(id);
    input.min = String(choice[key + "Min"]);
    input.max = String(choice[key + "Max"]);
    if (resetParameters) input.value = String(current?.id === choice.id ? current[key] : choice[key + "Min"]);
  }
}

function renderCharacter(snapshot) {
  management.character = snapshot;
  characterForm.hidden = false;
  byId("character-power").textContent = "Sức mạnh hiện tại " + count(snapshot.power);
  byId("character-online-note").hidden = !snapshot.online;
  characterTier.replaceChildren(...snapshot.tiers.map(tier =>
    new Option("Bậc " + count(tier.tier) + " · " + count(tier.powerMax) + " sức mạnh", String(tier.tier))
  ));
  characterTier.value = String(snapshot.limitPower);
  const fields = Object.entries(characterStatLabels).map(([key, label]) => {
    const field = characterInput("character-" + key, label, snapshot.stats[key], characterStatMinimums[key], 2_147_483_647);
    const note = managementNode("p", "", "small-text");
    note.id = "character-" + key + "-limit";
    field.append(note);
    return field;
  });
  byId("character-base-fields").replaceChildren(...fields);
  updateCharacterTier();
  const skillRows = snapshot.skills.map(skill => characterInput("character-skill-" + skill.id,
    skill.name + " · tối đa " + count(skill.maxLevel), skill.level, skill.minLevel ?? 1, skill.maxLevel));
  byId("character-skills").replaceChildren(...(skillRows.length ? skillRows : [managementNode("p", "Chưa học chiêu.", "small-text")]));
  const choices = [new Option("Chưa có nội tại", "0"),
    ...snapshot.intrinsicChoices.filter(choice => choice.id !== 0).map(choice => new Option(choice.name, String(choice.id)))];
  if (snapshot.intrinsic?.id && !choices.some(choice => choice.value === String(snapshot.intrinsic.id))) {
    choices.push(new Option(snapshot.intrinsic.name, String(snapshot.intrinsic.id)));
  }
  characterIntrinsic.replaceChildren(...choices);
  characterIntrinsic.value = String(snapshot.intrinsic?.id ?? 0);
  updateCharacterIntrinsic(true);
}

function setCharacterBusy(busy) {
  management.characterBusy = busy;
  byId("character-reload").disabled = busy;
  for (const field of characterForm.querySelectorAll("fieldset, button[type='submit']")) field.disabled = busy;
}

async function characterRequest(body) {
  const player = state.selected;
  const lifetime = state.lifetime;
  if (!player || !lifetime || management.characterBusy) return;
  const version = ++management.characterRequest;
  const current = () => state.lifetime === lifetime && state.selected?.id === player.id && management.characterRequest === version;
  setCharacterBusy(true);
  setMessage("character-message", body ? "Đang lưu năng lực…" : "Đang tải năng lực…", "success");
  try {
    const snapshot = await api(playerPath(player, "character"), { body });
    if (!current()) return;
    renderCharacter(snapshot);
    setMessage("character-message", body ? (snapshot.message || "Đã lưu năng lực.") +
      (snapshot.disconnected ? " Nhân vật đã ngắt kết nối." : "") : "", "success");
    if (snapshot.disconnected) {
      state.selected = { ...state.selected, online: false };
      renderDetails(true);
      refreshPlayers();
    }
  } catch (error) {
    if (current() && error.name !== "AbortError") setMessage("character-message", failure(error));
  } finally {
    if (current()) setCharacterBusy(false);
  }
}

byId("character-reload").addEventListener("click", () => characterRequest());
characterTier.addEventListener("change", updateCharacterTier);
characterIntrinsic.addEventListener("change", () => updateCharacterIntrinsic(true));
characterForm.addEventListener("submit", event => {
  event.preventDefault();
  const snapshot = management.character;
  if (!snapshot || management.characterBusy) return;
  const body = {};
  try {
    const tier = Number(characterTier.value);
    if (tier !== snapshot.limitPower) body.limitPower = tier;
    const stats = {};
    for (const [key, label] of Object.entries(characterStatLabels)) {
      const field = byId("character-" + key);
      if (field.value !== String(snapshot.stats[key])) stats[key] = inventoryInteger(field, label, Number(field.min), Number(field.max || 2_147_483_647));
    }
    if (Object.keys(stats).length) body.stats = stats;
    const skills = [];
    for (const skill of snapshot.skills) {
      const field = byId("character-skill-" + skill.id);
      if (field.value !== String(skill.level)) skills.push({ id: skill.id, level: inventoryInteger(field, skill.name, skill.minLevel ?? 1, skill.maxLevel) });
    }
    if (skills.length) body.skills = skills;
    const id = Number(characterIntrinsic.value);
    const first = byId("character-intrinsic-first");
    const second = byId("character-intrinsic-second");
    const intrinsic = snapshot.intrinsic;
    if (id !== (intrinsic?.id ?? 0) || (id && !byId("character-intrinsic-values").hidden &&
        (first.value !== String(intrinsic?.param1) || second.value !== String(intrinsic?.param2)))) {
      body.intrinsic = { id, param1: id ? inventoryInteger(first, "Chỉ số nội tại 1", Number(first.min), Number(first.max)) : 0,
        param2: id ? inventoryInteger(second, "Chỉ số nội tại 2", Number(second.min), Number(second.max)) : 0 };
    }
  } catch (error) {
    setMessage("character-message", error.message);
    return;
  }
  if (!Object.keys(body).length) {
    setMessage("character-message", "Bạn chưa thay đổi năng lực.");
  } else if (snapshot.online) {
    const id = state.selected.id;
    confirmManagement("Lưu năng lực nhân vật", state.selected.name + " có thể bị ngắt kết nối để cập nhật năng lực.",
      () => {
        if (state.selected?.id === id && management.character === snapshot) characterRequest({ ...body, confirmDisconnect: true });
      });
  } else {
    characterRequest(body);
  }
});

window.addEventListener("admin:character", () => {
  ++management.characterRequest;
  management.character = null;
  characterForm.hidden = true;
  setCharacterBusy(false);
  setMessage("character-message");
});
window.addEventListener("admin:tab", event => {
  if (event.detail === "tab-character" && !management.character) characterRequest();
});

const accountNames = {
  setAdmin: "Đổi quyền quản trị", setActive: "Đổi trạng thái kích hoạt", ban: "Khóa tài khoản",
  unban: "Mở khóa tài khoản", kick: "Ngắt kết nối"
};

async function loadAccounts() {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  const query = byId("accounts-query").value.trim();
  const request = ++management.accountListRequest;
  const current = () => state.lifetime === lifetime && management.accountListRequest === request && byId("accounts-query").value.trim() === query;
  setMessage("accounts-message", "Đang tải tài khoản…", "success");
  try {
    const result = await api("/api/accounts?q=" + encodeURIComponent(query));
    if (!current()) return;
    byId("accounts-results").replaceChildren(...result.accounts.map(account => {
      const button = managementButton("", () => loadManagedAccount(account.id), "account-entry");
      button.setAttribute("aria-pressed", String(account.id === management.accountId));
      button.dataset.accountId = String(account.id);
      const summary = ["ID " + account.id, account.isAdmin ? "Quản trị" : "Người chơi",
        account.banned ? "Đang khóa" : account.online ? "Online" : "Offline"];
      button.append(managementNode("strong", account.username), managementNode("span", summary.join(" · "), "small-text"));
      return button;
    }));
    setMessage("accounts-message", result.accounts.length ? "" : "Không tìm thấy tài khoản.", "success");
  } catch (error) {
    if (current() && error.name !== "AbortError") setMessage("accounts-message", failure(error));
  }
}

async function openAccountCharacter(id) {
  try {
    const { players } = await api("/api/players?q=" + id);
    const player = players.find(row => row.id === id);
    if (!player) throw new Error("Không tìm thấy nhân vật.");
    showView("players");
    select(player);
  } catch (error) {
    if (error.name !== "AbortError") setMessage("account-detail-message", failure(error));
  }
}

function renderManagedAccount(account) {
  management.account = account;
  byId("account-detail-name").textContent = account.username;
  byId("account-detail-body").hidden = false;
  byId("account-detail-summary").textContent = [
    "ID " + account.id, account.isAdmin ? "Quản trị" : "Người chơi", account.active ? "Đã kích hoạt" : "Chưa kích hoạt",
    account.online ? "Online" : "Offline", account.banned ? (account.banUntil ? "Khóa đến " + dateForAdmin(account.banUntil) : "Khóa vĩnh viễn") : "Không khóa",
    account.banReason ? "Lý do " + account.banReason : "",
    account.lastLogin ? "Đăng nhập " + dateForAdmin(account.lastLogin) : "",
    account.lastLogout ? "Đăng xuất " + dateForAdmin(account.lastLogout) : ""
  ].filter(Boolean).join(" · ");
  byId("account-characters").replaceChildren(...account.characters.map(character =>
    managementButton(character.name + " · ID " + character.id, () => openAccountCharacter(character.id))
  ));
  byId("account-role").textContent = account.isAdmin ? "Gỡ quyền quản trị" : "Cấp quyền quản trị";
  byId("account-active").textContent = account.active ? "Hủy kích hoạt" : "Kích hoạt";
  byId("account-ban-duration-field").hidden = account.timedBansAvailable === false;
  byId("account-ban-duration").value = "";
  const entries = (account.history ?? []).map(entry => {
    const row = managementNode("div", "", "manage-record");
    const action = entry.action?.replace(/^account\./, "");
    row.append(managementNode("strong", accountNames[action] || action || "Thay đổi tài khoản"));
    row.append(managementNode("span", [dateForAdmin(entry.at), entry.until ? "Đến " + dateForAdmin(entry.until) : "", entry.reason]
      .filter(Boolean).join(" · "), "small-text"));
    return row;
  });
  const empty = account.historyAvailable === false ? "Chưa đọc được lịch sử tài khoản." : "Chưa có lịch sử.";
  byId("account-history").replaceChildren(...(entries.length ? entries : [managementNode("p", empty, "small-text")]));
}

function updateAccountControls() {
  const account = management.account;
  const busy = management.accountBusy || !account;
  byId("account-role").disabled = busy;
  byId("account-active").disabled = busy;
  byId("account-kick").disabled = busy || !account?.online;
  byId("account-unban").disabled = busy || !account?.banned;
  byId("account-ban-form").querySelector('button[type="submit"]').disabled = busy;
}

async function loadManagedAccount(id, body) {
  const lifetime = state.lifetime;
  if (!lifetime) return;
  if (!body) {
    management.accountId = id;
    management.account = null;
    byId("account-detail-body").hidden = true;
    byId("account-detail-name").textContent = "Tài khoản";
  } else if (management.accountId !== id || management.accountBusy) return;
  for (const button of byId("accounts-results").querySelectorAll("button")) {
    button.setAttribute("aria-pressed", String(button.dataset.accountId === String(id)));
  }
  const version = ++management.accountRequest;
  const current = () => state.lifetime === lifetime && management.accountId === id && management.accountRequest === version;
  management.accountBusy = true;
  updateAccountControls();
  setMessage("account-detail-message", body ? "Đang lưu tài khoản…" : "Đang tải hồ sơ…", "success");
  try {
    const account = await api("/api/accounts/" + id, { body });
    if (!current()) return;
    renderManagedAccount(account);
    setMessage("account-detail-message", body ? account.message || "Đã lưu tài khoản." : "", "success");
    if (body) {
      loadAccounts();
      refreshPlayers();
    }
  } catch (error) {
    if (current() && error.name !== "AbortError") setMessage("account-detail-message", failure(error));
  } finally {
    if (current()) {
      management.accountBusy = false;
      updateAccountControls();
    }
  }
}

function requestAccountAction(body, title, detail = "") {
  const account = management.account;
  if (!account || management.accountBusy) return;
  confirmManagement(title, account.username + (detail ? " · " + detail : "") + ".",
    () => {
      if (management.account === account) loadManagedAccount(account.id, body);
    }
  );
}

byId("accounts-query").addEventListener("input", () => {
  clearTimeout(management.accountTimer);
  ++management.accountListRequest;
  management.accountTimer = setTimeout(loadAccounts, 230);
});
byId("open-player-account").addEventListener("click", () => {
  if (!state.selected?.accountId) return;
  showView("accounts");
  loadManagedAccount(state.selected.accountId);
});
byId("account-role").addEventListener("click", () => {
  const isAdmin = !management.account?.isAdmin;
  requestAccountAction({ action: "setAdmin", isAdmin }, isAdmin ? "Cấp quyền quản trị" : "Gỡ quyền quản trị");
});
byId("account-active").addEventListener("click", () => {
  const active = !management.account?.active;
  requestAccountAction({ action: "setActive", active }, active ? "Kích hoạt tài khoản" : "Hủy kích hoạt tài khoản");
});
byId("account-kick").addEventListener("click", () => requestAccountAction({ action: "kick" }, "Ngắt kết nối tài khoản"));
byId("account-unban").addEventListener("click", () => requestAccountAction({ action: "unban" }, "Mở khóa tài khoản"));
byId("account-ban-form").addEventListener("submit", event => {
  event.preventDefault();
  const reason = byId("account-ban-reason").value.trim();
  if (!reason) {
    setMessage("account-detail-message", "Nhập lý do khóa.");
    return;
  }
  try {
    const body = { action: "ban", reason };
    const field = byId("account-ban-duration");
    if (management.account?.timedBansAvailable !== false && field.value !== "") {
      body.durationMinutes = inventoryInteger(field, "Số phút khóa", 1, 2_147_483_647);
    }
    requestAccountAction(body, "Khóa tài khoản", (body.durationMinutes ? count(body.durationMinutes) + " phút" : "Vĩnh viễn") + " · " + reason);
  } catch (error) {
    setMessage("account-detail-message", error.message);
  }
});

const giftcodeForm = byId("giftcode-form");
const expEventForm = byId("exp-event-form");
const giftcodeStates = { active: "Đang mở", expired: "Hết hạn", exhausted: "Hết lượt", stopped: "Đã dừng" };
const expStates = { scheduled: "Sắp diễn ra", active: "Đang chạy", ended: "Đã kết thúc" };
let rewardCount = 0;

function addGiftcodeReward() {
  const list = byId("giftcode-rewards");
  const key = ++rewardCount;
  const row = managementNode("div", "", "giftcode-reward");
  const item = characterInput("giftcode-item-" + key, "ID vật phẩm", "", 0, 32_767);
  const quantity = characterInput("giftcode-quantity-" + key, "Số lượng", 1, 1, 2_147_483_647);
  row.append(item, quantity, managementButton("Bỏ", () => {
    row.remove();
    if (!list.children.length) addGiftcodeReward();
  }, "quiet"));
  list.append(row);
}

function dateTimeForInput(value) {
  const date = new Date(value);
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
}

function renderManagementEvents(events) {
  management.events = events;
  const codes = events.giftcodes.map(code => {
    const row = managementNode("div", "", "manage-record");
    const title = managementNode("div", "", "manage-record-heading");
    title.append(managementNode("strong", code.code));
    if (code.status === "active") {
      title.append(managementButton("Dừng mã", () => confirmManagement("Dừng giftcode", "Mã " + code.code + " sẽ dừng nhận lượt mới.",
        () => manageEvents({ action: "stopGiftcode", id: code.id })), "danger"));
    }
    const availability = code.limitUnlimited || code.remaining < 0 ? "Không giới hạn" : "Còn " + count(code.remaining) + " lượt";
    const expiry = code.expiresAt ? "Hạn " + dateForAdmin(code.expiresAt) : "";
    row.append(title, managementNode("span", [giftcodeStates[code.status] ?? code.status, availability, expiry].filter(Boolean).join(" · "), "small-text"));
    if (code.rewards.length) row.append(itemStats(code.rewards.map(item => (item.name || "Vật phẩm " + item.id) + " ×" + count(item.quantity))));
    return row;
  });
  byId("giftcode-list").replaceChildren(...(codes.length ? codes : [managementNode("p", "Chưa có giftcode.", "small-text")]));
  const { exp } = events;
  const schedule = exp.schedule;
  const lines = ["Mức gốc ×" + count(exp.baseRate), "Đang áp dụng ×" + count(exp.currentRate)];
  if (schedule) {
    lines.push(expStates[schedule.status] ?? schedule.status, "×" + count(schedule.rate),
      dateForAdmin(schedule.startsAt) + " – " + dateForAdmin(schedule.endsAt));
    if (!byId("exp-event-rate").value) byId("exp-event-rate").value = String(schedule.rate);
    if (!byId("exp-event-start").value) byId("exp-event-start").value = dateTimeForInput(schedule.startsAt);
    if (!byId("exp-event-end").value) byId("exp-event-end").value = dateTimeForInput(schedule.endsAt);
  }
  byId("exp-event-summary").textContent = lines.join(" · ");
}

function updateEventsControls() {
  byId("events-reload").disabled = management.eventsBusy;
  for (const field of [giftcodeForm.querySelector("fieldset"), expEventForm.querySelector("fieldset")]) {
    field.disabled = management.eventsBusy || !management.events;
  }
  byId("exp-event-cancel").disabled = management.eventsBusy || !management.events?.exp?.schedule
    || management.events.exp.schedule.status === "ended";
  for (const button of byId("giftcode-list").querySelectorAll("button")) button.disabled = management.eventsBusy;
}

async function manageEvents(body) {
  const lifetime = state.lifetime;
  if (!lifetime || management.eventsBusy) return;
  management.eventsBusy = true;
  updateEventsControls();
  setMessage("events-message", body ? "Đang lưu…" : "Đang tải sự kiện…", "success");
  try {
    const result = await api("/api/events", { body });
    if (state.lifetime !== lifetime) return;
    renderManagementEvents(result);
    if (body?.action === "createGiftcode") {
      giftcodeForm.reset();
      byId("giftcode-rewards").replaceChildren();
      addGiftcodeReward();
    }
    setMessage("events-message", body ? result.message || "Đã lưu sự kiện." : "", "success");
  } catch (error) {
    if (state.lifetime === lifetime && error.name !== "AbortError") setMessage("events-message", failure(error));
  } finally {
    if (state.lifetime === lifetime) {
      management.eventsBusy = false;
      updateEventsControls();
    }
  }
}

function readEventTime(id, title) {
  const raw = byId(id).value;
  const date = new Date(raw).getTime();
  if (!raw || !Number.isFinite(date)) throw new Error("Chọn " + title + ".");
  return date;
}

byId("giftcode-add-reward").addEventListener("click", addGiftcodeReward);
byId("events-reload").addEventListener("click", () => manageEvents());
giftcodeForm.addEventListener("submit", event => {
  event.preventDefault();
  try {
    const code = byId("giftcode-code").value.trim();
    if (!/^[a-zA-Z0-9_-]{3,32}$/.test(code)) throw new Error("Mã phải dài từ 3 đến 32 ký tự, gồm chữ cái, số, gạch ngang hoặc gạch dưới.");
    const limit = inventoryInteger(byId("giftcode-limit"), "Số lượt dùng", 1, 2_147_483_647);
    const expiresAt = readEventTime("giftcode-end", "hạn sử dụng");
    const rewards = Array.from(byId("giftcode-rewards").children, row => {
      const [item, quantity] = row.querySelectorAll("input");
      return { id: inventoryInteger(item, "ID vật phẩm", 0, 32_767), quantity: inventoryInteger(quantity, "Số lượng quà", 1, 2_147_483_647) };
    });
    if (new Set(rewards.map(reward => reward.id)).size !== rewards.length) throw new Error("Mỗi mã vật phẩm chỉ chọn một lần.");
    manageEvents({ action: "createGiftcode", code, limit, expiresAt, rewards });
  } catch (error) {
    setMessage("events-message", error.message);
  }
});
expEventForm.addEventListener("submit", event => {
  event.preventDefault();
  try {
    const rate = inventoryInteger(byId("exp-event-rate"), "Hệ số EXP", 1, 127);
    const startsAt = readEventTime("exp-event-start", "thời gian bắt đầu");
    const endsAt = readEventTime("exp-event-end", "thời gian kết thúc");
    if (endsAt <= startsAt) throw new Error("Thời gian kết thúc phải sau thời gian bắt đầu.");
    manageEvents({ action: "scheduleExp", rate, startsAt, endsAt });
  } catch (error) {
    setMessage("events-message", error.message);
  }
});
byId("exp-event-cancel").addEventListener("click", () => confirmManagement("Hủy lịch EXP",
  "Hệ số EXP sẽ trở về mức gốc.", () => manageEvents({ action: "cancelExp" })));
addGiftcodeReward();
updateEventsControls();

window.addEventListener("admin:view", event => {
  if (event.detail === "accounts") loadAccounts();
  if (event.detail === "events") manageEvents();
});
window.addEventListener("pagehide", () => {
  if (manageDialog.open) manageDialog.close();
  ++management.characterRequest;
  ++management.accountRequest;
  ++management.accountListRequest;
  management.characterBusy = false;
  management.accountBusy = false;
  management.eventsBusy = false;
  clearTimeout(management.accountTimer);
});
