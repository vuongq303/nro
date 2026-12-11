(() => {
  "use strict";

  const labels = { items: "Danh sách vật phẩm", skills: "Danh sách kỹ năng", bosses: "Danh sách boss" };
  const balance = { mode: "items", page: 1, listRequest: 0, detailRequest: 0, item: null, busy: false, timer: 0,
    skillEdits: new Map(), live: [], liveRequest: 0, liveBusy: false };
  const query = byId("balance-query");
  const planet = byId("balance-class");
  const detail = byId("balance-detail-body");
  const liveForm = byId("balance-live-form");

  function apiPath(id) {
    const path = "/api/balance/" + balance.mode + (id == null ? "" : "/" + id);
    return balance.mode === "skills" ? path + "?classId=" + planet.value : path;
  }

  const normalize = value => String(value ?? "").toLocaleLowerCase("vi-VN")
    .normalize("NFD").replace(/\p{M}/gu, "").replaceAll("đ", "d");
  const note = (text, extra = "") => managementNode("p", text, "small-text " + extra);

  function numeric(input, minimum, maximum, asString = false) {
    const raw = input.value.trim();
    if (!/^-?\d+$/.test(raw)) throw new Error(input.dataset.label + " phải là số nguyên.");
    const val = BigInt(raw);
    if (val < BigInt(minimum) || val > BigInt(maximum)) {
      throw new Error(input.dataset.label + " phải từ " + count(minimum) + " đến " + count(maximum) + ".");
    }
    return asString ? String(val) : Number(val);
  }

  function inputField(id, label, value, { type = "number", editable = true, help = "", min, max } = {}) {
    const row = managementNode("div", "");
    const caption = managementNode("label", label);
    caption.htmlFor = id;
    const input = document.createElement(type === "textarea" ? "textarea" : "input");
    input.id = id;
    input.dataset.label = label;
    if (type === "textarea") input.rows = 2;
    else input.type = type;
    if (type === "number") { input.step = "1"; input.inputMode = "numeric"; }
    if (type === "checkbox") {
      row.className = "balance-checkbox";
      input.checked = Boolean(value);
    } else input.value = value ?? "";
    if (min != null) input.min = String(min);
    if (max != null) input.max = String(max);
    input.disabled = !editable;
    row.append(caption, input);
    if (help) row.append(note(help));
    return { row, input };
  }

  function visibleForm(legend) {
    const form = managementNode("form", "", "inventory-form");
    form.noValidate = true;
    const fields = document.createElement("fieldset");
    fields.append(managementNode("legend", legend));
    form.append(fields);
    return { form, fields };
  }

  function formActions(fields, editable = true) {
    const actions = managementNode("div", "", "account-actions");
    if (editable) {
      const save = managementNode("button", "Lưu thay đổi", "button primary");
      save.type = "submit";
      actions.append(save);
    }
    fields.append(actions);
    return actions;
  }

  function addReason(fields) {
    const reason = inputField("balance-reason", "Lý do", "", { type: "text" });
    reason.input.maxLength = 240;
    fields.append(reason.row);
  }

  function saveHandler(form, plan, message) {
    form.addEventListener("submit", event => {
      event.preventDefault();
      try {
        const changes = plan();
        if (!Object.keys(changes).length) {
          setMessage("balance-detail-message", "Bạn chưa thay đổi cấu hình.");
          return;
        }
        queueBalanceSave(changes, message);
      } catch (error) {
        setMessage("balance-detail-message", error.message);
      }
    });
  }

  function rowMeta(row) {
    if (balance.mode === "items") return "ID " + row.id + (row.configured ? " · Đã tùy chỉnh" : "");
    if (balance.mode === "skills") return "ID " + row.id + " · " + count(row.levelCount) + " cấp";
    return "ID " + row.id + (row.group ? " · " + row.group : "") + (row.overridden ? " · Đã tùy chỉnh" : "");
  }

  async function loadList(page = 1) {
    const lifetime = state.lifetime;
    if (!lifetime) return;
    const mode = balance.mode;
    const key = query.value.trim();
    const request = ++balance.listRequest;
    const isCurrent = () => state.lifetime === lifetime && request === balance.listRequest;
    const path = mode === "items" ? apiPath() + "?q=" + encodeURIComponent(key) + "&page=" + page : apiPath();
    byId("balance-prev").disabled = true;
    byId("balance-next").disabled = true;
    setMessage("balance-list-message", "Đang tải danh sách…", "success");
    try {
      const result = await api(path);
      if (!isCurrent()) return;
      let rows = mode === "bosses" ? result.bosses : result.items;
      if (mode === "skills") rows = rows.filter(row => Number(row.classId) === Number(planet.value));
      if (mode !== "items" && key) rows = rows.filter(row => normalize(row.name).includes(normalize(key)) || String(row.id) === key);
      const list = byId("balance-list");
      list.replaceChildren(...rows.map(row => {
        const button = managementButton("", () => loadDetail(row.id), "account-entry");
        button.dataset.balanceId = String(row.id);
        button.setAttribute("aria-pressed", String(row.id === balance.item?.id));
        button.append(managementNode("strong", itemName(row)), note(rowMeta(row)));
        return button;
      }));
      if (mode === "items") {
        balance.page = result.page;
        const pages = Math.max(1, Math.ceil(result.total / result.pageSize));
        byId("balance-page").textContent = "Trang " + count(balance.page) + " / " + count(pages);
        byId("balance-prev").disabled = balance.page <= 1;
        byId("balance-next").disabled = balance.page >= pages;
      }
      setMessage("balance-list-message", rows.length ? "" : "Không tìm thấy kết quả.", "success");
    } catch (error) {
      if (isCurrent() && error.name !== "AbortError") setMessage("balance-list-message", failure(error));
    }
  }

  async function loadDetail(id) {
    const lifetime = state.lifetime;
    if (!lifetime || balance.busy) return;
    const request = ++balance.detailRequest;
    const isCurrent = () => state.lifetime === lifetime && request === balance.detailRequest;
    setMessage("balance-detail-message", "Đang tải cấu hình…", "success");
    balance.item = null;
    detail.hidden = true;
    try {
      const row = await api(apiPath(id));
      if (!isCurrent()) return;
      showDetail(row);
      setMessage("balance-detail-message");
    } catch (error) {
      if (isCurrent() && error.name !== "AbortError") setMessage("balance-detail-message", failure(error));
    }
  }

  function showDetail(value) {
    balance.item = value;
    detail.hidden = false;
    byId("balance-detail-title").textContent = itemName(value);
    detail.replaceChildren();
    for (const button of byId("balance-list").querySelectorAll("[data-balance-id]")) {
      button.setAttribute("aria-pressed", String(button.dataset.balanceId === String(value.id)));
    }
    if (balance.mode === "items") buildItem(value);
    else if (balance.mode === "skills") buildSkill(value);
    else buildBoss(value);
  }

  function queueBalanceSave(changes, message) {
    const current = balance.item;
    const mode = balance.mode;
    const season = planet.value;
    const reason = byId("balance-reason")?.value.trim();
    const body = reason ? { ...changes, reason } : changes;
    confirmManagement("Lưu cấu hình", itemName(current) + ". " + message, async () => {
      if (balance.item !== current || balance.mode !== mode || planet.value !== season || balance.busy) return;
      const lifetime = state.lifetime;
      const version = ++balance.detailRequest;
      const cancel = () => state.lifetime !== lifetime || balance.detailRequest !== version;
      balance.busy = true;
      detail.querySelector("fieldset").disabled = true;
      setMessage("balance-detail-message", "Đang lưu cấu hình…", "success");
      try {
        const result = await api(apiPath(current.id), { body });
        if (cancel()) return;
        showDetail(result);
        setMessage("balance-detail-message", result.message || "Đã lưu cấu hình.", "success");
        loadList(balance.page);
      } catch (error) {
        if (!cancel() && error.name !== "AbortError") {
          setMessage("balance-detail-message", failure(error) + (error.status === 409 ? " Bấm Tải lại rồi chỉnh lại." : ""));
        }
      } finally {
        if (!cancel()) {
          balance.busy = false;
          const fields = detail.querySelector("fieldset");
          if (fields) fields.disabled = false;
        }
      }
    });
  }

  const itemEffectCopy = "Chỉ số mới dùng khi phát vật phẩm sau khi lưu. Chỉ số đã lưu trên từng món hiện có giữ nguyên.";
  const itemCatalogCopy = "Đăng nhập lại để tải tên, mô tả và hình mới.";
  const itemFields = [
    ["name", "Tên", "text", 255], ["description", "Mô tả", "textarea", 75],
    ["powerRequire", "Yêu cầu sức mạnh", "number", 2_147_483_647, 0],
    ["gold", "Giá vàng", "number", 2_147_483_647, 0], ["gem", "Giá ngọc", "number", 2_147_483_647, 0],
    ["ruby", "Giá hồng ngọc", "number", 2_147_483_647, 0],
    ["iconId", "ID hình", "number", 32_767, -1], ["part", "ID hình trang bị", "number", 32_767, -1],
    ["head", "Đầu", "number", 32_767, -1], ["body", "Thân", "number", 32_767, -1], ["leg", "Chân", "number", 32_767, -1],
    ["stackable", "Cho phép xếp chồng", "checkbox"]
  ];

  function buildItem(item) {
    const heading = managementNode("div", "", "balance-item-heading");
    heading.append(itemImage(item), note("ID " + item.id + " · Loại " + item.type + " · Giới tính " + item.gender + " · Cấp " + item.level));
    detail.append(heading, note(itemEffectCopy + " " + itemCatalogCopy, "balance-mode-note"),
      note("Giá vàng và ngọc là giá nền. Các cửa hàng có thể có giá riêng."));
    const { form, fields } = visibleForm("Thuộc tính vật phẩm");
    const grid = managementNode("div", "", "form-grid");
    const controls = new Map();
    for (const [key, label, type, max, min] of itemFields) {
      if (!Object.hasOwn(item, key)) continue;
      const editable = item.editable?.[key] === true;
      const control = inputField("balance-item-" + key, label, item[key], { type, editable, min, max });
      if (type === "text" || type === "textarea") control.input.maxLength = max;
      grid.append(control.row);
      if (editable) controls.set(key, { input: control.input, type, min, max });
    }
    fields.append(grid);

    const sets = item.activationSets ?? [];
    const currentSet = item.activationId ?? null;
    let activation = null;
    if (item.editable?.activationId) {
      const row = managementNode("div", "");
      const label = managementNode("label", "Bộ kích hoạt cho đồ mới");
      label.htmlFor = "balance-item-activation";
      activation = document.createElement("select");
      activation.id = label.htmlFor;
      activation.append(new Option("Theo nguồn phát gốc", "native"), new Option("Gỡ bộ kích hoạt", "0"),
        ...sets.map(set => new Option(set.name, String(set.id))));
      activation.value = currentSet == null ? "native" : String(currentSet);
      row.append(label, activation, note("Để đổi bộ của món đã sở hữu, mở Nhân vật → Kho đồ."));
      fields.append(row);
    }

    const native = item.nativeOptions ?? [];
    if (native.length) {
      fields.append(managementNode("h4", "Chỉ số gốc tham chiếu"));
      fields.append(itemStats(native.map(option => (option.name || "ID " + option.id).replaceAll("#", String(option.param)))));
    }
    const index = new Map(item.optionTemplates.map(option => [option.id, option]));
    const list = document.createElement("datalist");
    list.id = "balance-option-ids";
    list.replaceChildren(...item.optionTemplates.map(option => new Option(option.name, String(option.id))));
    const rows = managementNode("div", "", "balance-item-options");
    let serial = 0;
    const addRow = (option = {}) => {
      const key = ++serial;
      const row = managementNode("div", "", "balance-option-row");
      const id = inputField("option-id-" + key, "Mã chỉ số", option.id, { min: 0, max: 255 });
      id.input.setAttribute("list", list.id);
      const value = inputField("option-value-" + key, "Giá trị", option.param, { min: 0 });
      row.append(id.row, value.row, managementButton("Bỏ", () => row.remove(), "quiet"));
      rows.append(row);
    };
    item.defaultOptions.forEach(addRow);
    if (index.size) {
      fields.append(managementNode("h4", "Chỉ số mặc định tùy chỉnh"), note("Chỉ số theo mã đã nhập sẽ ghi đè. Có thể giữ nhiều dòng cùng mã nếu cần."), list, rows,
        managementButton("Thêm chỉ số", () => addRow()));
    }
    addReason(fields);
    const actions = formActions(fields, controls.size > 0 || index.size > 0 || activation !== null);
    if (item.defaultOptions.length && index.size) {
      actions.append(managementButton("Dùng lại chỉ số gốc", () => queueBalanceSave({ resetOptions: true, token: item.token }, itemEffectCopy)));
    }
    detail.append(form);
    saveHandler(form, () => {
      const changes = {};
      for (const [key, control] of controls) {
        const raw = control.type === "checkbox" ? control.input.checked : control.input.value;
        if (String(raw) === String(item[key] ?? "")) continue;
        changes[key] = control.type === "number" ? numeric(control.input, control.min, control.max) : raw;
      }
      const options = Array.from(rows.children, row => {
        const [idField, paramField] = row.querySelectorAll("input");
        const id = numeric(idField, 0, 255);
        const option = index.get(id);
        if (!option) throw new Error("Không thể chỉnh chỉ số ID " + id + ".");
        return { id, param: numeric(paramField, 0, option.maxParam ?? 65_535) };
      });
      const before = item.defaultOptions.map(({ id, param }) => ({ id, param }));
      if (JSON.stringify(options) !== JSON.stringify(before)) changes.defaultOptions = options;
      if (activation) {
        const selected = activation.value === "native" ? null : Number(activation.value);
        if (selected !== currentSet) changes.activationId = selected;
      }
      if (Object.keys(changes).length) changes.token = item.token;
      return changes;
    }, itemEffectCopy + " " + itemCatalogCopy);
  }

  const skillEffectCopy = "Máy chủ dùng thông số đã lưu. Người chơi cần đăng nhập lại để tải thông số kỹ năng mới.";

  function buildSkill(skill) {
    balance.skillEdits.clear();
    detail.append(note(skill.className + " · ID " + skill.id));
    if (skill.linkedClassIds?.length > 1) {
      detail.append(note("Kỹ năng dùng chung giữa các hành tinh. Chỉnh một lần sẽ đổi thông số ở mọi hành tinh liên kết."));
    }
    detail.append(note(skillEffectCopy, "balance-mode-note"));
    for (const explanation of skill.notes?.slice(1) ?? []) detail.append(note(explanation));
    const { form, fields } = visibleForm("Thông số kỹ năng");
    const manaLabel = managementNode("label", "Cách dùng KI");
    manaLabel.htmlFor = "balance-skill-mana-mode";
    const mana = document.createElement("select");
    mana.id = manaLabel.htmlFor;
    for (const [value, title] of ["KI cố định", "Phần trăm KI tối đa", "Toàn bộ KI"].entries()) {
      mana.append(new Option(title, String(value)));
    }
    mana.value = String(skill.manaUseType);
    const manaGroup = managementNode("div", "");
    manaGroup.append(manaLabel, mana);

    const levelGroup = managementNode("div", "");
    const levelLabel = managementNode("label", "Cấp kỹ năng");
    levelLabel.htmlFor = "balance-skill-point";
    const point = document.createElement("select");
    point.id = levelLabel.htmlFor;
    point.append(...skill.levels.map(level => new Option("Cấp " + level.point, String(level.point))));
    if (skill.levels.some(level => level.point === balance.skillPoint)) point.value = String(balance.skillPoint);
    levelGroup.append(levelLabel, point);
    const groups = managementNode("div", "", "form-grid");
    groups.append(manaGroup, levelGroup);
    const levelFields = managementNode("div", "", "form-grid");
    const other = managementNode("div", "", "small-text balance-skill-info");
    fields.append(groups, levelFields, other);

    const maximum = (field, mode) => field.key === "manaUse" ? (mode === 1 ? 100 : 32_767) : field.max;

    function renderLevel() {
      const row = skill.levels.find(level => String(level.point) === point.value);
      balance.skillPoint = row?.point;
      if (!row) return;
      const staged = balance.skillEdits.get(row.point) ?? {};
      const nodes = skill.fields.filter(field => row[field.key] != null).map(field => {
        const isMana = field.key === "manaUse";
        const useText = field.key === "powerRequire";
        const title = field.key === "damage" && skill.damageLabel ? skill.damageLabel : field.label;
        const control = inputField("balance-skill-" + field.key, title, staged[field.key] ?? row[field.key], {
          type: useText ? "text" : "number", editable: isMana ? mana.value !== "2" : field.editable !== false,
          min: field.min, max: maximum(field, Number(mana.value)), help: isMana && mana.value === "2" ? "Dùng toàn bộ KI." : field.note
        });
        if (useText) control.input.inputMode = "numeric";
        control.input.addEventListener("input", () => {
          const edits = balance.skillEdits.get(row.point) ?? {};
          if (control.input.value === String(row[field.key])) delete edits[field.key];
          else edits[field.key] = control.input.value;
          if (Object.keys(edits).length) balance.skillEdits.set(row.point, edits);
          else balance.skillEdits.delete(row.point);
        });
        return control.row;
      });
      levelFields.replaceChildren(...nodes);
      const info = [row.price ? "Giá học " + count(row.price) : "", row.info].filter(Boolean);
      other.textContent = info.join(" · ");
    }
    point.addEventListener("change", renderLevel);
    mana.addEventListener("change", renderLevel);
    renderLevel();
    addReason(fields);
    formActions(fields, skill.levels.length > 0);
    detail.append(form);
    saveHandler(form, () => {
      const body = {};
      const manaUseType = Number(mana.value);
      if (manaUseType !== skill.manaUseType) body.manaUseType = manaUseType;
      const levels = [];
      for (const [level, edits] of balance.skillEdits) {
        const change = { point: level };
        for (const [key, raw] of Object.entries(edits)) {
          const field = skill.fields.find(descriptor => descriptor.key === key);
          if (key === "manaUse" && manaUseType === 2) continue;
          change[key] = numeric({ value: raw, dataset: { label: field.label } }, field.min, maximum(field, manaUseType), key === "powerRequire");
        }
        if (Object.keys(change).length > 1) levels.push(change);
      }
      if (levels.length) body.levels = levels;
      return body;
    }, skillEffectCopy);
  }

  const bossEffectCopy = "Cấu hình này dùng từ lần boss xuất hiện tiếp theo. Dùng mục Boss đang hoạt động để chỉnh một phiên bản đang chạy.";

  function buildBoss(boss) {
    detail.append(note("ID " + boss.id + (boss.group ? " · " + boss.group : "")));
    detail.append(note(boss.editable ? bossEffectCopy : boss.reason || "Boss này không hỗ trợ chỉnh cấu hình.", "balance-mode-note"));
    if (!boss.editable) return;
    const current = boss.overrides ?? {};
    const { form, fields } = visibleForm("Mặc định của boss");
    const grid = managementNode("div", "", "form-grid");
    const ready = [
      ["hp", "HP tối đa", boss.hp, boss.minHp ?? 1, boss.maxHp ?? 2_147_483_647]
    ];
    if (boss.canEditDamage !== false) ready.push(["damage", "Sát thương", boss.damage, 1, 2_147_483_647]);
    if (boss.canEditRespawn) ready.push(["respawnSeconds", "Hồi sinh sau (giây)", boss.respawnSeconds, 1, 604_800]);
    const controls = new Map();
    for (const [key, label, value, min, max] of ready) {
      let display = count(value);
      if (key === "hp" && current.hp == null) {
        if (boss.nativeHpMin != null && boss.nativeHpMax != null) display = count(boss.nativeHpMin) + "–" + count(boss.nativeHpMax);
        else if (boss.hpOptions?.length > 1) display = boss.hpOptions.map(count).join(" / ");
      }
      const control = inputField("balance-boss-" + key, label, current[key], { min, max, help: "Đang áp dụng " + display });
      control.input.placeholder = "Dùng mặc định";
      controls.set(key, { input: control.input, min, max });
      grid.append(control.row);
    }
    fields.append(grid);
    if (boss.canEditDamage === false) fields.append(note("Sát thương tính theo công thức riêng của boss."));

    const spawn = managementNode("div", "", "form-grid");
    const mapOption = document.createElement("select");
    mapOption.id = "balance-boss-map";
    mapOption.append(new Option("Theo vị trí mặc định", ""),
      ...boss.spawnMaps.map(map => new Option(map.name + " · ID " + map.id, String(map.id))));
    mapOption.value = current.spawnMapId == null ? "" : String(current.spawnMapId);
    const zoneOption = document.createElement("select");
    zoneOption.id = "balance-boss-zone";
    const coords = ["X", "Y"].map(axis => inputField("balance-boss-" + axis.toLowerCase(), "Vị trí " + axis, current["spawn" + axis], { min: 0, max: 32767 }));
    for (const [control, text] of [[mapOption, "Bản đồ xuất hiện"], [zoneOption, "Khu xuất hiện"]]) {
      const group = managementNode("div", "");
      const title = managementNode("label", text);
      title.htmlFor = control.id;
      group.append(title, control);
      spawn.append(group);
    }
    spawn.append(...coords.map(control => control.row));
    function renderZones(zone) {
      const map = boss.spawnMaps.find(row => String(row.id) === mapOption.value);
      zoneOption.replaceChildren(new Option("Theo khu mặc định", ""),
        ...(map?.zones ?? []).map(id => new Option("Khu " + id, String(id))));
      zoneOption.value = zone == null ? "" : String(zone);
      zoneOption.disabled = !map;
      for (const [index, control] of coords.entries()) {
        control.input.disabled = !map;
        const dimension = index === 0 ? map?.width : map?.height;
        control.input.max = String(dimension > 0 ? Math.min(32_767, dimension - 1) : 32_767);
      }
    }
    if (boss.canEditSpawn) {
      renderZones(current.spawnZoneId);
      mapOption.addEventListener("change", () => {
        coords.forEach(control => { control.input.value = ""; });
        renderZones();
      });
      fields.append(spawn, note("Chọn cả X và Y để ghi đè điểm xuất hiện. Để trống để dùng mặc định."));
    }
    addReason(fields);
    const actions = formActions(fields);
    if (boss.overridden) actions.append(managementButton("Dùng lại cấu hình gốc", () => queueBalanceSave({ reset: true }, bossEffectCopy)));
    detail.append(form);
    saveHandler(form, () => {
      const changes = {};
      for (const [key, { input, min, max }] of controls) {
        if (input.value !== String(current[key] ?? "")) changes[key] = input.value ? numeric(input, min, max) : null;
      }
      if (boss.canEditSpawn) {
        const map = mapOption.value === "" ? null : Number(mapOption.value);
        const zone = zoneOption.value === "" ? null : Number(zoneOption.value);
        if (map !== (current.spawnMapId ?? null)) changes.spawnMapId = map;
        if (zone !== (current.spawnZoneId ?? null)) changes.spawnZoneId = zone;
        const [x, y] = coords.map(control => map == null || control.input.value === "" ? null : numeric(control.input, 0, Number(control.input.max)));
        if ((x == null) !== (y == null)) throw new Error("Nhập cả X và Y hoặc để trống cả hai.");
        if (x !== (current.spawnX ?? null) || y !== (current.spawnY ?? null)) {
          changes.spawnX = x;
          changes.spawnY = y;
        }
      }
      return changes;
    }, bossEffectCopy);
  }

  const liveSelect = byId("balance-live-boss");
  const selectedLiveBoss = () => balance.live.find(boss => boss.instanceId === liveSelect.value);

  function renderLiveFields() {
    const boss = selectedLiveBoss();
    byId("balance-live-note").textContent = boss
      ? boss.mapName + " · Khu " + boss.zoneId + ". Thay đổi có hiệu lực với phiên bản này." : "";
    const unavailable = boss && !boss.canEdit;
    if (unavailable) byId("balance-live-note").textContent += " Phiên bản này không hỗ trợ chỉnh trực tiếp.";
    const fields = [
      ["hp", "HP hiện tại", 1], ["maxHp", "HP tối đa", 1], ["x", "Tọa độ X", 0], ["y", "Tọa độ Y", 0]
    ].map(([key, label, min]) => inputField("balance-live-" + key, label, boss?.[key], {
      editable: Boolean(boss?.canEdit), min, max: key === "x" || key === "y" ? 32_767 : 2_147_483_647
    }).row);
    byId("balance-live-fields").replaceChildren(...fields);
    liveForm.querySelector("[type='submit']").disabled = !boss?.canEdit;
    byId("balance-live-reason").disabled = !boss?.canEdit;
  }

  async function loadLive() {
    const lifetime = state.lifetime;
    if (!lifetime || balance.liveBusy) return;
    const version = ++balance.liveRequest;
    const isCurrent = () => state.lifetime === lifetime && balance.liveRequest === version;
    byId("balance-live-reload").disabled = true;
    setMessage("balance-live-message", "Đang tải boss hoạt động…", "success");
    try {
      const result = await api("/api/balance/bosses/live");
      if (!isCurrent()) return;
      const previous = liveSelect.value;
      balance.live = result.bosses;
      liveSelect.replaceChildren(new Option("Chọn boss", ""), ...balance.live.map(boss =>
        new Option(boss.name + " · " + boss.mapName + " · Khu " + boss.zoneId, boss.instanceId)
      ));
      if (balance.live.some(boss => boss.instanceId === previous)) liveSelect.value = previous;
      liveForm.hidden = !balance.live.length;
      renderLiveFields();
      setMessage("balance-live-message", balance.live.length ? "" : "Không có boss đang hoạt động.", "success");
    } catch (error) {
      if (isCurrent() && error.name !== "AbortError") setMessage("balance-live-message", failure(error));
    } finally {
      if (isCurrent()) byId("balance-live-reload").disabled = false;
    }
  }

  async function saveLive(boss, body) {
    const lifetime = state.lifetime;
    if (!lifetime || balance.liveBusy || selectedLiveBoss() !== boss) return;
    balance.liveBusy = true;
    ++balance.liveRequest;
    liveForm.querySelector("fieldset").disabled = true;
    byId("balance-live-reload").disabled = true;
    setMessage("balance-live-message", "Đang cập nhật boss…", "success");
    try {
      const result = await api("/api/balance/bosses/live", { body });
      if (state.lifetime !== lifetime) return;
      const next = { ...boss, ...result };
      balance.live = balance.live.map(row => row === boss ? next : row);
      renderLiveFields();
      const message = [result.message || "Đã cập nhật boss.", result.auditWarning].filter(Boolean).join(" ");
      setMessage("balance-live-message", message, "success");
    } catch (error) {
      if (state.lifetime === lifetime && error.name !== "AbortError") {
        setMessage("balance-live-message", failure(error) + (error.status === 409 ? " Bấm Tải lại để chọn boss hiện tại." : ""));
      }
    } finally {
      if (state.lifetime === lifetime) {
        balance.liveBusy = false;
        liveForm.querySelector("fieldset").disabled = false;
        byId("balance-live-reload").disabled = false;
      }
    }
  }

  liveSelect.addEventListener("change", renderLiveFields);
  byId("balance-live-reload").addEventListener("click", loadLive);
  liveForm.addEventListener("submit", event => {
    event.preventDefault();
    const boss = selectedLiveBoss();
    if (!boss?.canEdit || balance.liveBusy) return;
    try {
      const changes = {};
      for (const key of ["hp", "maxHp", "x", "y"]) {
        const input = byId("balance-live-" + key);
        if (input.value !== String(boss[key])) changes[key] = numeric(input, Number(input.min), Number(input.max));
      }
      if (Object.hasOwn(changes, "x") || Object.hasOwn(changes, "y")) {
        changes.x ??= boss.x;
        changes.y ??= boss.y;
      }
      if (!Object.keys(changes).length) {
        setMessage("balance-live-message", "Bạn chưa thay đổi boss.");
        return;
      }
      const body = { instanceId: boss.instanceId, actorId: boss.id, ...changes };
      const reason = byId("balance-live-reason").value.trim();
      if (reason) body.reason = reason;
      confirmManagement("Cập nhật boss đang chạy", boss.name + " · " + boss.mapName + " · Khu " + boss.zoneId + ".",
        () => saveLive(boss, body));
    } catch (error) {
      setMessage("balance-live-message", error.message);
    }
  });

  function resetDetail() {
    ++balance.detailRequest;
    balance.item = null;
    balance.busy = false;
    balance.skillPoint = null;
    balance.skillEdits.clear();
    detail.hidden = true;
    detail.replaceChildren();
    byId("balance-detail-title").textContent = "Chọn một mục";
    setMessage("balance-detail-message");
  }

  const buttons = Array.from(document.querySelectorAll("[data-balance-mode]"));
  for (const button of buttons) {
    button.addEventListener("click", () => {
      const mode = button.dataset.balanceMode;
      if (mode === balance.mode) return;
      balance.mode = mode;
      balance.page = 1;
      query.value = "";
      clearTimeout(balance.timer);
      resetDetail();
      byId("balance-list").replaceChildren();
      for (const other of buttons) other.setAttribute("aria-pressed", String(other === button));
      byId("balance-list-title").textContent = labels[mode];
      byId("balance-class-field").hidden = mode !== "skills";
      byId("balance-pager").hidden = mode !== "items";
      byId("balance-live").hidden = mode !== "bosses";
      loadList();
      if (mode === "bosses") loadLive();
    });
  }

  query.addEventListener("input", () => {
    clearTimeout(balance.timer);
    ++balance.listRequest;
    balance.timer = setTimeout(loadList, 210);
  });
  planet.addEventListener("change", () => {
    clearTimeout(balance.timer);
    resetDetail();
    byId("balance-list").replaceChildren();
    loadList();
  });
  byId("balance-prev").addEventListener("click", () => loadList(balance.page - 1));
  byId("balance-next").addEventListener("click", () => loadList(balance.page + 1));
  byId("balance-reload").addEventListener("click", () => {
    loadList(balance.page);
    if (balance.item) loadDetail(balance.item.id);
    if (balance.mode === "bosses") loadLive();
  });
  window.addEventListener("admin:view", event => {
    if (event.detail !== "balance") return;
    byId("balance-list-title").textContent = labels[balance.mode];
    byId("balance-pager").hidden = balance.mode !== "items";
    loadList(balance.page);
    if (balance.mode === "bosses") loadLive();
  });
  window.addEventListener("pagehide", () => {
    ++balance.listRequest;
    ++balance.liveRequest;
    balance.liveBusy = false;
    resetDetail();
    liveForm.querySelector("fieldset").disabled = false;
    clearTimeout(balance.timer);
  });
})();
