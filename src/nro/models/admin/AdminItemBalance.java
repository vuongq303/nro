package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import nro.models.combine.AdminEquipmentEdit;
import nro.models.data.DataGame;
import nro.models.data.LocalManager;
import nro.models.item.Item.ItemOption;
import nro.models.player_system.Template.ItemOptionTemplate;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.server.Manager;
import nro.models.services.ItemService;
import nro.models.services.ItemService.TemplateDefaults;
import nro.models.services.ItemService.TemplateOption;
import nro.models.utils.Logger;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class AdminItemBalance {
    private static final String DOMAIN = "item";
    private static final int PAGE_SIZE = 40;
    private static final int MAX_DEFAULT_OPTIONS = 64;
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Object UPDATE_LOCK = new Object();
    private static final Set<String> FIELDS = Set.of("name", "description", "powerRequire", "gold", "gem",
            "iconId", "part", "head", "body", "leg", "stackable", "defaultOptions", "activationId");
    private static final Set<String> REQUEST = Set.of("token", "resetOptions", "reason");
    private static final Set<Integer> PROTECTED_OPTIONS = Set.of(1, 30, 31, 72, 73, 93, 102, 107,
            209, 210, 213, 218, 228, 231, 232, 235, 250);
    private static final Set<Integer> SAFE_STACK_TYPES = Set.of(6, 14, 15, 16, 30);

    private AdminItemBalance() {}

    static void initialize() throws SQLException {
        Map<Integer, JsonObject> stored = AdminBalanceStore.load(DOMAIN);
        synchronized (DataGame.CATALOG_LOCK) {
            for (Map.Entry<Integer, JsonObject> row : stored.entrySet()) {
                if (hasItem(row.getKey())) {
                    try {
                        ItemTemplate template = requireItem(row.getKey());
                        JsonObject value = row.getValue();
                        List<TemplateOption> options = value.has("defaultOptions")
                                ? readOptions(value.get("defaultOptions")) : List.of();
                        ItemService.setTemplateDefaults(template.id, new TemplateDefaults(options, readActivation(template, value)));
                    } catch (IllegalArgumentException invalid) {
                        Logger.logException(AdminItemBalance.class, invalid, "Cấu hình mẫu vật phẩm lỗi #" + row.getKey());
                    }
                }
            }
        }
    }

    static JsonObject list(String query, int requestedPage) {
        synchronized (DataGame.CATALOG_LOCK) {
            String search = fold(query == null ? "" : query.strip());
            boolean numeric = search.matches("[0-9]+");
            List<ItemTemplate> filtered = new ArrayList<>();
            for (ItemTemplate template : Manager.ITEM_TEMPLATES) {
                if (template != null && (search.isEmpty() || (numeric
                        ? String.valueOf(template.id).equals(search)
                        : fold(template.name).contains(search) || fold(template.description).contains(search)))) {
                    filtered.add(template);
                }
            }
            int pageCount = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            int page = Math.max(1, Math.min(pageCount, requestedPage));
            int start = (page - 1) * PAGE_SIZE;
            JsonArray items = new JsonArray();
            for (int index = start; index < Math.min(start + PAGE_SIZE, filtered.size()); index++) {
                items.add(summary(filtered.get(index)));
            }
            JsonObject result = new JsonObject();
            result.add("items", items);
            result.addProperty("page", page);
            result.addProperty("pageCount", pageCount);
            result.addProperty("total", filtered.size());
            result.addProperty("pageSize", PAGE_SIZE);
            return result;
        }
    }

    static JsonObject view(int id) {
        ItemTemplate template = requireItem(id);
        synchronized (DataGame.CATALOG_LOCK) {
            return detail(template);
        }
    }

    static JsonObject update(int id, JsonObject input) throws SQLException {
        if (input.keySet().stream().anyMatch(key -> !FIELDS.contains(key) && !REQUEST.contains(key))) {
            throw new IllegalArgumentException("Yêu cầu chứa trường vật phẩm không thể chỉnh sửa.");
        }
        String expected = AdminOperations.string(input, "token", 64);
        String reason = input.has("reason") ? AdminOperations.string(input, "reason", 400).strip() : "";
        boolean reset = input.has("resetOptions") && booleanValue(input.get("resetOptions"), "resetOptions");
        if ((reset && input.has("defaultOptions")) || (!reset && input.keySet().stream().noneMatch(FIELDS::contains))) {
            throw new IllegalArgumentException("Hãy chọn thay đổi vật phẩm hoặc đặt lại các chỉ số mặc định.");
        }

        AdminBalanceStore.ensureStorage();
        AdminAudit.ensureStorage();
        synchronized (UPDATE_LOCK) {
            ItemTemplate live = requireItem(id);
            Values previous = values(live);
            TemplateDefaults oldDefaults = ItemService.templateDefaults(id);
            if (!version(id, previous, oldDefaults).equals(expected)) {
                throw new AdminInventory.Conflict("Mẫu vật phẩm đã thay đổi. Hãy tải lại trước khi lưu.");
            }
            Values next = patch(live, previous, input);
            List<TemplateOption> options = reset ? List.of()
                    : input.has("defaultOptions") ? readOptions(input.get("defaultOptions")) : oldDefaults.options();
            Integer activation = input.has("activationId") ? readActivation(live, input) : oldDefaults.activationId();
            TemplateDefaults defaults = new TemplateDefaults(options, activation);
            if (previous.equals(next) && oldDefaults.equals(defaults)) {
                JsonObject response = view(id);
                response.addProperty("message", "Mẫu vật phẩm đã có cấu hình này.");
                return response;
            }
            int version;
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    verifyMetadata(connection, id, previous);
                    if (!next.equals(previous)) {
                        validateParts(connection, live.type, previous, next);
                        writeMetadata(connection, id, next);
                    }
                    if (!defaults.equals(oldDefaults)) {
                        JsonObject override = null;
                        if (!defaults.isEmpty()) {
                            override = new JsonObject();
                            addDefaults(override, defaults, false);
                        }
                        AdminBalanceStore.write(connection, DOMAIN, id, override);
                    }
                    AdminAudit.record(connection, "balance.item.update", null, null, null, reason,
                            audited(id, previous, oldDefaults), audited(id, next, defaults));
                    version = AdminBalanceStore.nextVersion(connection, DOMAIN);
                    connection.commit();
                } catch (SQLException | RuntimeException failure) {
                    connection.rollback();
                    throw failure;
                }
            }

            synchronized (DataGame.CATALOG_LOCK) {
                apply(live, next);
                ItemService.setTemplateDefaults(id, defaults);
                AdminBalanceStore.publishVersion(DOMAIN, version);
                JsonObject response = detail(live);
                response.addProperty("message", "Đã lưu mẫu vật phẩm. Dùng phiên mới để tải tên và mô tả đã cập nhật.");
                return response;
            }
        }
    }

    private static JsonObject detail(ItemTemplate template) {
        Values current = values(template);
        TemplateDefaults defaults = ItemService.templateDefaults(template.id);
        JsonObject response = summary(template);
        current.addTo(response);
        response.addProperty("ruby", template.ruby);
        response.addProperty("token", version(template.id, current, defaults));
        addDefaults(response, defaults, true);

        JsonArray activationSets = new JsonArray();
        for (AdminEquipmentEdit.ActivationSet set : AdminEquipmentEdit.supportedSetsForTemplate(template)) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", set.id());
            entry.addProperty("name", set.name());
            activationSets.add(entry);
        }
        response.add("activationSets", activationSets);

        JsonArray nativeOptions = new JsonArray();
        for (ItemOption option : ItemService.gI().getDefaultItemOptions(template)) {
            if (option != null && option.optionTemplate != null) {
                nativeOptions.add(option(option.optionTemplate.id, option.param, true));
            }
        }
        response.add("nativeOptions", nativeOptions);
        JsonArray optionTemplates = new JsonArray();
        for (ItemOptionTemplate option : Manager.ITEM_OPTION_TEMPLATES) {
            if (option != null && configurable(option.id)) {
                JsonObject entry = new JsonObject();
                entry.addProperty("id", option.id);
                entry.addProperty("name", option.name);
                entry.addProperty("maxParam", maxParam(option.id));
                optionTemplates.add(entry);
            }
        }
        response.add("optionTemplates", optionTemplates);
        JsonObject editable = new JsonObject();
        for (String key : FIELDS) {
            editable.addProperty(key, switch (key) {
                case "stackable" -> SAFE_STACK_TYPES.contains((int) template.type);
                case "activationId" -> AdminEquipmentEdit.supportsTemplateActivation(template);
                default -> true;
            });
        }
        response.add("editable", editable);
        return response;
    }

    private static JsonObject summary(ItemTemplate template) {
        JsonObject item = new JsonObject();
        item.addProperty("id", template.id);
        item.addProperty("name", template.name);
        item.addProperty("description", template.description == null ? "" : template.description);
        item.addProperty("type", template.type);
        item.addProperty("gender", template.gender);
        item.addProperty("level", template.level);
        item.addProperty("iconId", template.iconID);
        item.addProperty("powerRequire", template.strRequire);
        item.addProperty("configured", !ItemService.templateDefaults(template.id).isEmpty());
        return item;
    }

    private static Values values(ItemTemplate template) {
        return new Values(template.name, template.description == null ? "" : template.description,
                template.strRequire, template.gold, template.gem, template.iconID, template.part, template.head,
                template.body, template.leg, template.isUpToUp);
    }

    private static Values patch(ItemTemplate template, Values previous, JsonObject input) {
        String name = input.has("name") ? AdminOperations.string(input, "name", 255).strip() : previous.name();
        String description = input.has("description") ? AdminOperations.string(input, "description", 75) : previous.description();
        if (input.has("name") && name.isEmpty()) {
            throw new IllegalArgumentException("Tên vật phẩm không được để trống.");
        }
        boolean stackable = input.has("stackable") ? booleanValue(input.get("stackable"), "stackable") : previous.stackable();
        if (stackable != previous.stackable() && !SAFE_STACK_TYPES.contains((int) template.type)) {
            throw new IllegalArgumentException("Loại vật phẩm này cần giữ nguyên khả năng xếp chồng.");
        }
        return new Values(name, description, number(input, "powerRequire", previous.powerRequire(), 0, Integer.MAX_VALUE),
                number(input, "gold", previous.gold(), 0, Integer.MAX_VALUE),
                number(input, "gem", previous.gem(), 0, Integer.MAX_VALUE),
                number(input, "iconId", previous.iconId(), -1, Short.MAX_VALUE),
                number(input, "part", previous.part(), -1, Short.MAX_VALUE),
                number(input, "head", previous.head(), -1, Short.MAX_VALUE),
                number(input, "body", previous.body(), -1, Short.MAX_VALUE),
                number(input, "leg", previous.leg(), -1, Short.MAX_VALUE), stackable);
    }

    private static int number(JsonObject input, String key, int previous, int min, int max) {
        if (!input.has(key)) {
            return previous;
        }
        try {
            int value = Integer.parseInt(AdminOperations.string(input, key, 20).strip());
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException invalid) {
            // Invalid and out-of-range values have the same public contract.
        }
        throw new IllegalArgumentException("Giá trị " + key + " phải là số nguyên từ " + min + " đến " + max + ".");
    }

    private static boolean booleanValue(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Giá trị " + field + " phải là true hoặc false.");
        }
        return value.getAsBoolean();
    }

    private static List<TemplateOption> readOptions(JsonElement value) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() > MAX_DEFAULT_OPTIONS) {
            throw new IllegalArgumentException("Chỉ số mặc định cần là một mảng tối đa " + MAX_DEFAULT_OPTIONS + " dòng.");
        }
        List<TemplateOption> options = new ArrayList<>();
        for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonObject() || !entry.getAsJsonObject().keySet().equals(Set.of("id", "param"))) {
                throw new IllegalArgumentException("Mỗi chỉ số cần đúng mã id và giá trị param.");
            }
            JsonObject row = entry.getAsJsonObject();
            int id = AdminOperations.integer(row, "id", 255);
            if (!configurable(id)) {
                throw new IllegalArgumentException("Chỉ số " + id + " do cơ chế vật phẩm quản lý hoặc chưa có dữ liệu.");
            }
            options.add(new TemplateOption(id, AdminOperations.integer(row, "param", maxParam(id))));
        }
        return List.copyOf(options);
    }

    private static Integer readActivation(ItemTemplate template, JsonObject input) {
        JsonElement value = input.get("activationId");
        if (value == null || value.isJsonNull()) {
            return null;
        }
        int setId = AdminOperations.integer(input, "activationId", 255);
        AdminEquipmentEdit.validateActivation(template, setId);
        return setId;
    }

    private static int maxParam(int option) {
        return option == 6 || option == 7 ? 65_535_000 : 65_535;
    }

    private static boolean configurable(int id) {
        return id >= 0 && id <= 255 && id < Manager.ITEM_OPTION_TEMPLATES.size()
                && Manager.ITEM_OPTION_TEMPLATES.get(id) != null && Manager.ITEM_OPTION_TEMPLATES.get(id).id == id
                && !PROTECTED_OPTIONS.contains(id) && !AdminEquipmentEdit.isActivationOption(id);
    }

    private static JsonArray optionValues(List<TemplateOption> options, boolean names) {
        JsonArray result = new JsonArray();
        for (TemplateOption option : options) result.add(option(option.id(), option.param(), names));
        return result;
    }

    private static JsonObject option(int id, int param, boolean name) {
        JsonObject option = new JsonObject();
        option.addProperty("id", id);
        option.addProperty("param", param);
        if (name) option.addProperty("name", Manager.ITEM_OPTION_TEMPLATES.get(id).name);
        return option;
    }

    private static void addDefaults(JsonObject target, TemplateDefaults defaults, boolean names) {
        target.add("defaultOptions", optionValues(defaults.options(), names));
        target.addProperty("activationId", defaults.activationId());
    }

    private static JsonObject audited(int id, Values metadata, TemplateDefaults defaults) {
        JsonObject snapshot = new JsonObject();
        snapshot.addProperty("id", id);
        metadata.addTo(snapshot);
        addDefaults(snapshot, defaults, false);
        return snapshot;
    }

    private static String version(int id, Values metadata, TemplateDefaults defaults) {
        try {
            byte[] bytes = audited(id, metadata, defaults).toString().getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void verifyMetadata(Connection connection, int id, Values previous) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("""
                SELECT name, COALESCE(description, ''), power_require, gold, gem, icon_id, part, head, body, leg, is_up_to_up
                FROM item_template WHERE id = ? FOR UPDATE
                """)) {
            query.setInt(1, id);
            try (ResultSet row = query.executeQuery()) {
                if (row.next()) {
                    Values persisted = new Values(row.getString(1), row.getString(2), row.getInt(3), row.getInt(4),
                            row.getInt(5), row.getInt(6), row.getInt(7), row.getInt(8), row.getInt(9), row.getInt(10),
                            row.getBoolean(11));
                    if (previous.equals(persisted)) {
                        return;
                    }
                }
            }
        }
        throw new AdminInventory.Conflict("Mẫu vật phẩm trong cơ sở dữ liệu đã thay đổi. Tải lại danh mục server trước khi lưu.");
    }

    private static void writeMetadata(Connection connection, int id, Values next) throws SQLException {
        try (PreparedStatement update = connection.prepareStatement("""
                UPDATE item_template
                SET name = ?, description = ?, power_require = ?, gold = ?, gem = ?,
                    icon_id = ?, part = ?, head = ?, body = ?, leg = ?, is_up_to_up = ?
                WHERE id = ?
                """)) {
            update.setString(1, next.name());
            update.setString(2, next.description());
            update.setInt(3, next.powerRequire());
            update.setInt(4, next.gold());
            update.setInt(5, next.gem());
            update.setInt(6, next.iconId());
            update.setInt(7, next.part());
            update.setInt(8, next.head());
            update.setInt(9, next.body());
            update.setInt(10, next.leg());
            update.setBoolean(11, next.stackable());
            update.setInt(12, id);
            if (update.executeUpdate() != 1) {
                throw new AdminInventory.Conflict("Không thể lưu mẫu vật phẩm đã thay đổi.");
            }
        }
    }

    private static void validateParts(Connection connection, int itemType, Values previous, Values next) throws SQLException {
        if (previous.part() == next.part() && previous.head() == next.head()
                && previous.body() == next.body() && previous.leg() == next.leg()) {
            return;
        }
        try (PreparedStatement part = connection.prepareStatement("SELECT type FROM part WHERE id = ?")) {
            if (previous.part() != next.part()) {
                requirePart(part, next.part(), itemType == 0 ? 1 : itemType == 1 ? 2 : -1, "part");
            }
            if (previous.head() != next.head()) requirePart(part, next.head(), 0, "head");
            if (previous.body() != next.body()) requirePart(part, next.body(), 1, "body");
            if (previous.leg() != next.leg()) requirePart(part, next.leg(), 2, "leg");
        }
    }

    private static void requirePart(PreparedStatement part, int id, int expectedType, String field) throws SQLException {
        if (id < 0) {
            return;
        }
        part.setInt(1, id);
        try (ResultSet row = part.executeQuery()) {
            if (row.next() && (expectedType < 0 || row.getInt(1) == expectedType)) {
                return;
            }
        }
        throw new IllegalArgumentException("Mã giao diện " + field + " chưa có dữ liệu hoặc sai loại hình ảnh.");
    }

    private static void apply(ItemTemplate live, Values values) {
        live.name = values.name();
        live.description = values.description();
        live.strRequire = values.powerRequire();
        live.gold = values.gold();
        live.gem = values.gem();
        live.iconID = (short) values.iconId();
        live.part = (short) values.part();
        live.head = values.head();
        live.body = values.body();
        live.leg = values.leg();
        live.isUpToUp = values.stackable();
    }

    private static boolean hasItem(int id) {
        return id >= 0 && id < Manager.ITEM_TEMPLATES.size() && Manager.ITEM_TEMPLATES.get(id) != null
                && Manager.ITEM_TEMPLATES.get(id).id == id;
    }

    private static ItemTemplate requireItem(int id) {
        if (!hasItem(id)) {
            throw new IllegalArgumentException("Không tìm thấy mẫu vật phẩm.");
        }
        return Manager.ITEM_TEMPLATES.get(id);
    }

    private static String fold(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return DIACRITICS.matcher(decomposed).replaceAll("").replace('đ', 'd');
    }

    private record Values(String name, String description, int powerRequire, int gold, int gem, int iconId, int part,
                          int head, int body, int leg, boolean stackable) {
        void addTo(JsonObject json) {
            json.addProperty("name", name);
            json.addProperty("description", description);
            json.addProperty("powerRequire", powerRequire);
            json.addProperty("gold", gold);
            json.addProperty("gem", gem);
            json.addProperty("iconId", iconId);
            json.addProperty("part", part);
            json.addProperty("head", head);
            json.addProperty("body", body);
            json.addProperty("leg", leg);
            json.addProperty("stackable", stackable);
        }
    }
}
