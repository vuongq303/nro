(() => {
  const auditRoot = document.getElementById("audit-root");
  const worldRoot = document.getElementById("world-root");
  if (!auditRoot || !worldRoot) return;

  auditRoot.innerHTML = `
    <section class="panel operations-panel" aria-labelledby="audit-title">
      <div class="operations-header">
        <h2 id="audit-title" tabindex="-1">Nhật ký quản trị</h2>
        <button id="audit-reload" type="button" class="button secondary">Tải lại</button>
      </div>
      <div class="operations-filters">
        <form id="audit-search" class="operations-inline">
          <div><label for="audit-query">Tìm thao tác</label>
          <input id="audit-query" type="search" maxlength="100" placeholder="Tên, ID nhân vật hoặc thao tác"></div>
          <button class="button secondary" type="submit">Tìm</button>
        </form>
        <form id="audit-operator-form" class="operations-inline">
          <div><label for="audit-operator">Tên người thao tác</label>
          <input id="audit-operator" type="text" maxlength="60" autocomplete="off" placeholder="Tên ghi vào nhật ký"></div>
          <button class="button secondary" type="submit">Lưu tên</button>
        </form>
      </div>
      <p id="audit-message" class="form-message" role="status" hidden></p>
      <div id="audit-entries" class="operations-list"></div>
      <div class="operations-pager">
        <button id="audit-prev" type="button" class="button secondary" disabled>Trang trước</button>
        <span id="audit-page" class="small-text" aria-live="polite"></span>
        <button id="audit-next" type="button" class="button secondary" disabled>Trang sau</button>
      </div>
    </section>`;

  worldRoot.innerHTML = `
    <section class="panel operations-panel" aria-labelledby="world-title">
      <div class="operations-header">
        <h2 id="world-title" tabindex="-1">Nhân vật và boss đang hoạt động</h2>
        <button id="world-reload" type="button" class="button secondary">Tải lại</button>
      </div>
      <div class="operations-world-filter">
        <label for="world-query">Lọc theo tên, bản đồ hoặc khu</label>
        <input id="world-query" type="search" maxlength="100" placeholder="Tên nhân vật, boss hoặc bản đồ">
      </div>
      <p id="world-message" class="form-message" role="status" hidden></p>
      <div class="operations-world">
        <section aria-labelledby="world-players-title">
          <h3 id="world-players-title">Nhân vật online</h3>
          <div id="world-players" class="operations-list"></div>
        </section>
        <section aria-labelledby="world-bosses-title">
          <h3 id="world-bosses-title">Boss đang hoạt động</h3>
          <div id="world-bosses" class="operations-list"></div>
        </section>
      </div>
    </section>`;

  const dialog = document.createElement("dialog");
  dialog.setAttribute("aria-labelledby", "operations-confirm-title");
  dialog.setAttribute("aria-describedby", "operations-confirm-text");
  dialog.innerHTML = `<form>
    <h2 id="operations-confirm-title"></h2><p id="operations-confirm-text" class="dialog-description"></p>
    <p id="operations-confirm-error" class="form-message" role="alert" hidden></p>
    <div class="dialog-actions">
      <button id="operations-confirm-cancel" class="button secondary" type="button">Hủy</button>
      <button id="operations-confirm-submit" class="button primary" type="submit">Xác nhận</button>
    </div>
  </form>`;
  document.body.append(dialog);

  const labels = {
    "inventory.update": "Sửa vật phẩm",
    "inventory.equipment": "Sửa trang bị",
    "inventory.delete": "Xóa vật phẩm",
    "inventory.restore": "Khôi phục vật phẩm",
    "inventory.batch": "Chỉnh cả bộ trang bị",
    "item.give": "Tặng vật phẩm",
    "player.stats": "Sửa chỉ số",
    "character.update": "Chỉnh nhân vật",
    "disciple.update": "Sửa đệ tử",
    "account.setAdmin": "Đổi quyền admin",
    "account.setActive": "Đổi trạng thái tài khoản",
    "account.ban": "Khóa tài khoản",
    "account.unban": "Mở khóa tài khoản",
    "world.recoverPlayer": "Đưa nhân vật về nhà",
    "world.withdrawBoss": "Thu hồi boss",
    "boss.spawn": "Triệu hồi boss",
    "balance.item.update": "Cân bằng vật phẩm",
    "balance.skill": "Cân bằng chiêu thức",
    "balance.boss.update": "Cấu hình boss",
    "balance.boss.live": "Chỉnh boss đang hoạt động",
    "events.createGiftcode": "Tạo giftcode",
    "events.stopGiftcode": "Dừng giftcode",
    "events.scheduleExp": "Đặt lịch EXP",
    "events.cancelExp": "Hủy lịch EXP",
    "server.announce": "Thông báo toàn máy chủ"
  };
  const operatorKey = "nro-admin-operator";
  let auditPage = 1;
  let auditPages = 1;
  let auditQuery = "";
  let auditRequest = 0;
  let worldLoading = false;
  let world = { players: [], bosses: [] };
  let confirmAction = null;
  let submitting = false;

  function element(tag, text, className) {
    const node = document.createElement(tag);
    if (text !== undefined) node.textContent = text;
    if (className) node.className = className;
    return node;
  }

  function actionButton(text, onClick, kind = "secondary") {
    const button = element("button", text, "button " + kind);
    button.type = "button";
    button.addEventListener("click", onClick);
    return button;
  }

  function displayTime(value) {
    if (!value) return "—";
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString("vi-VN");
  }

  function recordData(title, data) {
    const section = element("section");
    section.append(element("h3", title), element("pre", data == null ? "—" : JSON.stringify(data, null, 2)));
    return section;
  }

  function openConfirmation(title, text, execute) {
    if (submitting || dialog.open) return;
    byId("operations-confirm-title").textContent = title;
    byId("operations-confirm-text").textContent = text;
    setMessage("operations-confirm-error");
    confirmAction = execute;
    dialog.showModal();
  }

  function requestRestore(entry) {
    const subject = entry.character || (entry.playerId ? "nhân vật #" + entry.playerId : "nhân vật này");
    openConfirmation("Khôi phục vật phẩm", "Khôi phục món đã xóa của " + subject
      + ". Nếu đang online, nhân vật sẽ ngắt kết nối để lưu.", async () => {
      const result = await api("/api/audit/restore", { body: { id: entry.id, confirmDisconnect: true } });
      await loadAudit(auditPage);
      setMessage("audit-message", result.message || "Đã khôi phục vật phẩm.", "success");
    });
  }

  function renderAudit(data) {
    auditPage = data.page;
    auditPages = Math.max(1, data.pageCount);
    byId("audit-page").textContent = `${count(auditPage)} / ${count(auditPages)} trang · ${count(data.total)} thao tác`;
    const entries = data.entries.map(entry => {
      const record = element("article", undefined, "operations-record");
      const title = element("div", undefined, "operations-record-head");
      const heading = element("h3", labels[entry.action] || entry.action);
      const subject = entry.character || (entry.playerId ? "Nhân vật #" + entry.playerId
        : entry.accountId ? "Tài khoản #" + entry.accountId : "Máy chủ");
      title.append(heading, element("span", displayTime(entry.time), "small-text"));
      record.append(title, element("p", subject + " · " + entry.actor, "small-text"));
      if (entry.reason) record.append(element("p", entry.reason));
      if (entry.before != null || entry.after != null) {
        const details = element("details", undefined, "operations-payload");
        const columns = element("div", undefined, "operations-change");
        columns.append(recordData("Trước", entry.before), recordData("Sau", entry.after));
        details.append(element("summary", "Xem thay đổi"), columns);
        record.append(details);
      }
      if (entry.canRestore) record.append(actionButton("Khôi phục vật phẩm", () => requestRestore(entry)));
      if (entry.restoredBy) record.append(element("p", "Đã khôi phục", "small-text"));
      return record;
    });
    byId("audit-entries").replaceChildren(...(entries.length ? entries : [element("p", "Chưa có thao tác phù hợp.", "small-text")]));
  }

  async function loadAudit(page = 1) {
    const request = ++auditRequest;
    byId("audit-reload").disabled = true;
    byId("audit-next").disabled = true;
    byId("audit-prev").disabled = true;
    setMessage("audit-message");
    try {
      const query = new URLSearchParams({ q: auditQuery, page });
      const data = await api("/api/audit?" + query);
      if (request === auditRequest) renderAudit(data);
    } catch (error) {
      if (request === auditRequest && error.name !== "AbortError") setMessage("audit-message", failure(error));
    } finally {
      if (request === auditRequest) {
        byId("audit-reload").disabled = false;
        byId("audit-prev").disabled = auditPage <= 1;
        byId("audit-next").disabled = auditPage >= auditPages;
      }
    }
  }

  function matches(entry, filter) {
    return !filter || [entry.name, entry.id, entry.mapName, `map ${entry.mapId}`, `khu ${entry.zoneId}`]
      .some(value => String(value ?? "").toLocaleLowerCase("vi").includes(filter));
  }

  function locationLabel(entry) {
    const location = entry.mapName || (entry.mapId >= 0 ? "Bản đồ #" + entry.mapId : "—");
    return entry.zoneId >= 0 ? `${location} · Khu ${count(entry.zoneId)} · (${count(entry.x)}, ${count(entry.y)})` : location;
  }

  function worldCard(entry, isBoss) {
    const node = element("article", undefined, "operations-record");
    const head = element("div", undefined, "operations-record-head");
    head.append(element("h3", entry.name), element("span", "HP " + count(entry.hp) + " / " + count(entry.maxHp), "small-text"));
    node.append(head, element("p", locationLabel(entry), "small-text"));
    if (isBoss && entry.canWithdraw && entry.encounterId) {
      node.append(actionButton("Thu hồi boss", () => worldAction("Thu hồi boss", entry.name + " tại " + locationLabel(entry) + ".",
        { action: "withdrawBoss", encounterId: entry.encounterId }), "danger"));
    } else if (!isBoss) {
      if (entry.canRecover) {
        const safe = entry.safeMapName || "bản đồ nhà";
        node.append(actionButton("Đưa về nhà", () => worldAction("Đưa nhân vật về nhà", "Đưa " + entry.name + " về " + safe + ".",
          { action: "recoverPlayer", playerId: entry.id })));
      } else if (entry.recoverBlockedReason) {
        node.append(element("p", entry.recoverBlockedReason, "small-text"));
      }
    }
    return node;
  }

  function renderWorld() {
    const filter = byId("world-query").value.trim().toLocaleLowerCase("vi");
    for (const [id, entries] of [["world-players", world.players], ["world-bosses", world.bosses]]) {
      const nodes = entries.filter(entry => matches(entry, filter)).map(entry => worldCard(entry, id === "world-bosses"));
      byId(id).replaceChildren(...(nodes.length ? nodes : [element("p", "Không có kết quả phù hợp.", "small-text")]));
    }
  }

  async function loadWorld(background = false) {
    if (worldLoading) return;
    worldLoading = true;
    byId("world-reload").disabled = true;
    if (!background) setMessage("world-message");
    try {
      world = await api("/api/world");
      if (!dialog.open || !background) renderWorld();
    } catch (error) {
      if (error.name !== "AbortError") setMessage("world-message", failure(error));
    } finally {
      worldLoading = false;
      byId("world-reload").disabled = false;
    }
  }

  function worldAction(title, description, body) {
    openConfirmation(title, description, async () => {
      const result = await api("/api/world", { body });
      await loadWorld();
      setMessage("world-message", result.message || "Đã cập nhật.", "success");
    });
  }

  byId("audit-search").addEventListener("submit", event => {
    event.preventDefault();
    auditQuery = byId("audit-query").value.trim();
    loadAudit();
  });
  byId("audit-reload").addEventListener("click", () => loadAudit(auditPage));
  byId("audit-prev").addEventListener("click", () => loadAudit(auditPage - 1));
  byId("audit-next").addEventListener("click", () => loadAudit(auditPage + 1));
  try {
    byId("audit-operator").value = localStorage.getItem(operatorKey) || "";
  } catch (error) {
    if (error.name !== "SecurityError") throw error;
  }
  byId("audit-operator-form").addEventListener("submit", event => {
    event.preventDefault();
    const name = byId("audit-operator").value.trim();
    try {
      if (name) localStorage.setItem(operatorKey, name);
      else localStorage.removeItem(operatorKey);
      setMessage("audit-message", name ? "Đã lưu tên người thao tác." : "Đã dùng tên mặc định của web.", "success");
    } catch (error) {
      setMessage("audit-message", "Trình duyệt chưa lưu được tên người thao tác.");
    }
  });
  byId("world-reload").addEventListener("click", () => loadWorld());
  byId("world-query").addEventListener("input", renderWorld);
  byId("operations-confirm-cancel").addEventListener("click", () => dialog.close());
  dialog.addEventListener("cancel", event => {
    if (submitting) event.preventDefault();
  });
  dialog.addEventListener("close", () => { confirmAction = null; });
  dialog.querySelector("form").addEventListener("submit", async event => {
    event.preventDefault();
    if (!confirmAction || submitting) return;
    submitting = true;
    byId("operations-confirm-submit").disabled = true;
    byId("operations-confirm-cancel").disabled = true;
    setMessage("operations-confirm-error");
    try {
      await confirmAction();
      dialog.close();
    } catch (error) {
      setMessage("operations-confirm-error", failure(error));
    } finally {
      submitting = false;
      byId("operations-confirm-submit").disabled = false;
      byId("operations-confirm-cancel").disabled = false;
    }
  });

  window.addEventListener("admin:view", event => {
    if (event.detail === "audit") loadAudit(auditPage);
    if (event.detail === "world") loadWorld();
  });
  setInterval(() => {
    if (!document.hidden && !byId("world-view").hidden && !dialog.open && !worldRoot.contains(document.activeElement)) {
      loadWorld(true);
    }
  }, 5000);
})();
