package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import nro.models.data.LocalManager;
import nro.models.item.Item;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.services.ItemService;
import nro.models.utils.Logger;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class AdminInventory {
    private static final int MAX_BATCH = 40;
    private static final Set<String> EQUIPMENT_FIELDS = Set.of("upgradeLevel", "openedStars", "activationId", "attackPercent");
    private static final byte[] PREVIEW_KEY = new SecureRandom().generateSeed(32);

    private AdminInventory() {
    }

    static JsonObject view(int id) throws SQLException {
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            if (live != null) {
                return describe(id, snapshot(live), true);
            }
            try (Connection connection = LocalManager.getConnection()) {
                return describe(id, read(connection, id, false).inventory(), false);
            }
        }
    }

    static JsonObject change(int id, JsonObject input) throws SQLException {
        Container container = Container.fromId(AdminOperations.string(input, "container", 8));
        int slot = AdminOperations.integer(input, "slot", Integer.MAX_VALUE);
        String expected = AdminOperations.string(input, "token", 64);
        String action = AdminOperations.string(input, "action", 10);
        validateRequest(action, input);
        boolean confirm = confirmDisconnect(input);
        String reason = reason(input);
        AdminAudit.ensureStorage();

        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            boolean disconnected = false;
            if (live != null) {
                JsonArray liveSlots = snapshot(live, container);
                Change change = plan(id, container, slot, expected, action, input, liveSlots);
                if (!change.changed()) {
                    return result(describe(id, snapshot(live), true), false, false);
                }
                if (!confirm) {
                    throw new Conflict("Nhân vật đang online. Hãy tải lại kho đồ và xác nhận ngắt kết nối trước khi lưu.");
                }
                // Some game inventory moves replace or reorder slots without a shared inventory lock.
                // Disconnecting saves those moves before the slot is checked again under the login lock.
                Client.gI().kickSession(live.getSession());
                disconnected = true;
            }

            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    InventoryData data = read(connection, id, true);
                    Map<Container, JsonArray> inventory = data.inventory();
                    JsonArray slots = inventory.get(container);
                    Change change;
                    try {
                        change = plan(id, container, slot, expected, action, input, slots);
                    } catch (Conflict e) {
                        if (disconnected) {
                            throw new Conflict("Đã ngắt kết nối nhưng vật phẩm đã thay đổi trong lúc lưu. Hãy tải lại kho đồ.");
                        }
                        throw e;
                    }
                    if (change.changed()) {
                        slots.set(slot, new JsonPrimitive(change.serialized()));
                        write(connection, id, container, slots);
                        audit(connection, id, data, "inventory." + action, reason,
                                auditSlot(container, slot, change.before(), "delete".equals(action)),
                                auditSlot(container, slot, change.serialized(), false));
                    }
                    JsonObject response = result(describe(id, inventory, false), change.changed(), disconnected);
                    connection.commit();
                    if (change.changed()) {
                        Logger.log(Logger.YELLOW, "[Admin web] " + action + " inventory " + container.id()
                                + " slot " + slot + " for player " + id + "\n");
                    }
                    return response;
                } catch (SQLException | RuntimeException failure) {
                    connection.rollback();
                    throw failure;
                }
            }
        }
    }

    static JsonObject batch(int id, JsonObject input) throws SQLException {
        BatchRequest request = batchRequest(input);
        if (!request.preview()) {
            AdminAudit.ensureStorage();
        }
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            boolean disconnected = false;
            if (request.preview()) {
                Map<Container, JsonArray> inventory;
                if (live == null) {
                    try (Connection connection = LocalManager.getConnection()) {
                        inventory = read(connection, id, false).inventory();
                    }
                } else {
                    inventory = snapshot(live);
                }
                List<BatchChange> planned = planBatch(id, request, inventory);
                return describePreview(id, live != null, planned);
            }
            if (live != null) {
                Map<Container, JsonArray> current = snapshot(live);
                List<BatchChange> planned = planBatch(id, request, current);
                verifyPreview(id, request, planned);
                if (planned.stream().noneMatch(entry -> entry.change().changed())) {
                    return result(describe(id, current, true), false, false);
                }
                requireDisconnect(request.confirm());
                Client.gI().kickSession(live.getSession());
                disconnected = true;
            }
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    InventoryData data = read(connection, id, true);
                    List<BatchChange> planned;
                    try {
                        planned = planBatch(id, request, data.inventory());
                        verifyPreview(id, request, planned);
                    } catch (Conflict e) {
                        if (disconnected) {
                            throw new Conflict("Đã ngắt kết nối nhưng kho đã thay đổi trong lúc lưu. Hãy xem trước lại.");
                        }
                        throw e;
                    }
                    Set<Container> touched = new HashSet<>();
                    JsonArray before = new JsonArray();
                    JsonArray after = new JsonArray();
                    for (BatchChange entry : planned) {
                        Change change = entry.change();
                        if (!change.changed()) {
                            continue;
                        }
                        Selection selection = entry.selection();
                        data.inventory().get(selection.container()).set(selection.slot(), new JsonPrimitive(change.serialized()));
                        touched.add(selection.container());
                        before.add(auditSlot(selection.container(), selection.slot(), change.before(), false));
                        after.add(auditSlot(selection.container(), selection.slot(), change.serialized(), false));
                    }
                    for (Container container : touched) {
                        write(connection, id, container, data.inventory().get(container));
                    }
                    if (!touched.isEmpty()) {
                        audit(connection, id, data, "inventory.batch", request.reason(), before, after);
                    }
                    JsonObject response = result(describe(id, data.inventory(), false), !touched.isEmpty(), disconnected);
                    connection.commit();
                    return response;
                } catch (SQLException | RuntimeException failure) {
                    connection.rollback();
                    throw failure;
                }
            }
        }
    }

    static JsonObject restore(long auditId, boolean confirm) throws SQLException {
        synchronized (Client.PLAYER_STATE_LOCK) {
            AdminAudit.Deletion original;
            Restore restoration;
            try (Connection connection = LocalManager.getConnection()) {
                original = AdminAudit.deletion(connection, auditId, false);
                restoration = readRestore(original);
                InventoryData data = read(connection, original.playerId(), false);
                requireOwner(original, data);
            }
            int id = original.playerId();
            Player live = livePlayer(id);
            boolean disconnected = false;
            if (live != null) {
                requireEmpty(snapshot(live, restoration.container()), restoration.slot());
                requireDisconnect(confirm);
                Client.gI().kickSession(live.getSession());
                disconnected = true;
            }
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    AdminAudit.Deletion deletion = AdminAudit.deletion(connection, auditId, true);
                    InventoryData data = read(connection, id, true);
                    if (deletion.playerId() != id) {
                        throw new Conflict("Nhân vật hoặc tài khoản của bản ghi đã thay đổi.");
                    }
                    requireOwner(deletion, data);
                    restoration = readRestore(deletion);
                    Container container = restoration.container();
                    int slot = restoration.slot();
                    JsonArray slots = data.inventory().get(container);
                    requireEmpty(slots, slot);
                    JsonElement empty = slots.get(slot);
                    String serializedEmpty = empty.isJsonPrimitive() ? empty.getAsString() : empty.toString();
                    slots.set(slot, new JsonPrimitive(restoration.serialized()));
                    write(connection, id, container, slots);
                    long restoredBy = audit(connection, id, data, "inventory.restore", "Khôi phục từ lịch sử #" + auditId,
                            auditSlot(container, slot, serializedEmpty, false),
                            auditSlot(container, slot, restoration.serialized(), false));
                    AdminAudit.markRestored(connection, auditId, restoredBy);
                    JsonObject result = new JsonObject();
                    result.addProperty("message", disconnected ? "Đã ngắt kết nối và khôi phục vật phẩm vào ô cũ."
                            : "Đã khôi phục vật phẩm vào ô cũ.");
                    result.addProperty("disconnected", disconnected);
                    result.add("inventory", describe(id, data.inventory(), false));
                    connection.commit();
                    return result;
                } catch (SQLException | RuntimeException failure) {
                    connection.rollback();
                    throw failure;
                }
            }
        }
    }

    private static BatchRequest batchRequest(JsonObject input) {
        Set<String> common = Set.of("items", "preview", "previewToken", "confirmDisconnect", "reason");
        if (input.keySet().stream().anyMatch(key -> !common.contains(key) && !EQUIPMENT_FIELDS.contains(key))) {
            throw new IllegalArgumentException("Yêu cầu chỉnh nhiều trang bị có trường không hợp lệ.");
        }
        JsonElement items = input.get("items");
        if (items == null || !items.isJsonArray() || items.getAsJsonArray().size() < 1
                || items.getAsJsonArray().size() > MAX_BATCH) {
            throw new IllegalArgumentException("Hãy chọn từ 1 đến " + MAX_BATCH + " trang bị.");
        }
        List<Selection> selection = new ArrayList<>();
        Set<String> slots = new HashSet<>();
        for (JsonElement row : items.getAsJsonArray()) {
            if (!row.isJsonObject() || !row.getAsJsonObject().keySet().equals(Set.of("container", "slot", "token"))) {
                throw new IllegalArgumentException("Mỗi trang bị cần kho, vị trí ô và mã phiên bản.");
            }
            JsonObject entry = row.getAsJsonObject();
            Container container = Container.fromId(AdminOperations.string(entry, "container", 8));
            int slot = AdminOperations.integer(entry, "slot", Integer.MAX_VALUE);
            String token = AdminOperations.string(entry, "token", 64);
            if (!slots.add(container.id() + ":" + slot)) {
                throw new IllegalArgumentException("Mỗi ô trang bị chỉ được chọn một lần.");
            }
            selection.add(new Selection(container, slot, token));
        }
        selection.sort(Comparator.comparing(Selection::container).thenComparingInt(Selection::slot));
        JsonObject equipment = new JsonObject();
        for (String key : EQUIPMENT_FIELDS) {
            if (input.has(key)) equipment.add(key, input.get(key));
        }
        if (equipment.keySet().isEmpty()) {
            throw new IllegalArgumentException("Hãy nhập ít nhất một thay đổi cho trang bị.");
        }
        boolean preview = booleanField(input, "preview", true);
        String previewToken = preview ? "" : AdminOperations.string(input, "previewToken", 64);
        return new BatchRequest(selection, equipment, preview, previewToken, confirmDisconnect(input), reason(input));
    }

    private static List<BatchChange> planBatch(int id, BatchRequest request, Map<Container, JsonArray> inventory) {
        List<BatchChange> planned = new ArrayList<>();
        for (Selection selection : request.selection()) {
            try {
                Change change = plan(id, selection.container(), selection.slot(), selection.token(), "equipment",
                        request.equipment(), inventory.get(selection.container()));
                planned.add(new BatchChange(selection, change));
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException(selection.container().label + " ô " + (selection.slot() + 1)
                        + ": " + error.getMessage());
            }
        }
        return planned;
    }

    private static JsonObject describePreview(int id, boolean online, List<BatchChange> planned) {
        JsonArray changes = new JsonArray();
        for (BatchChange entry : planned) {
            Selection selection = entry.selection();
            Change change = entry.change();
            JsonObject item = new JsonObject();
            item.addProperty("container", selection.container().id());
            item.addProperty("slot", selection.slot());
            item.addProperty("changed", change.changed());
            item.add("before", describeSlot(id, selection, change.before()));
            item.add("after", describeSlot(id, selection, change.serialized()));
            changes.add(item);
        }
        JsonObject result = new JsonObject();
        result.addProperty("preview", true);
        result.addProperty("previewToken", batchToken(id, planned));
        result.addProperty("online", online);
        result.add("changes", changes);
        result.addProperty("message", "Bản xem trước đã sẵn sàng.");
        return result;
    }

    private static JsonObject describeSlot(int id, Selection selection, String serialized) {
        Item item = AdminItems.readStoredItem(new JsonPrimitive(serialized), false);
        return AdminInventoryItem.describe(item, selection.slot(),
                token(id, selection.container(), selection.slot(), serialized));
    }

    private static void verifyPreview(int id, BatchRequest request, List<BatchChange> planned) {
        if (!MessageDigest.isEqual(batchToken(id, planned).getBytes(StandardCharsets.US_ASCII),
                request.previewToken().getBytes(StandardCharsets.US_ASCII))) {
            throw new Conflict("Kho đồ hoặc nội dung chỉnh sửa đã thay đổi. Hãy xem trước lại.");
        }
    }

    private static String batchToken(int id, List<BatchChange> planned) {
        JsonArray payload = new JsonArray();
        payload.add(id);
        for (BatchChange entry : planned) {
            payload.add(entry.selection().container().id());
            payload.add(entry.selection().slot());
            payload.add(entry.change().before());
            payload.add(entry.change().serialized());
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(PREVIEW_KEY, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void requireDisconnect(boolean confirm) {
        if (!confirm) {
            throw new Conflict("Nhân vật đang online. Hãy xác nhận ngắt kết nối trước khi lưu.");
        }
    }

    private static Restore readRestore(AdminAudit.Deletion deletion) {
        Container container = Container.fromId(AdminOperations.string(deletion.slot(), "container", 8));
        int slot = AdminOperations.integer(deletion.slot(), "slot", Integer.MAX_VALUE);
        String serialized = AdminOperations.string(deletion.slot(), "serialized", 64_000);
        Item item = AdminItems.readStoredItem(new JsonPrimitive(serialized), false);
        if (!item.isNotNullItem() || item.quantity < 1) {
            throw new Conflict("Bản ghi không có vật phẩm hợp lệ để khôi phục.");
        }
        if (ItemService.gI().isOutOfDateTime(item)) {
            throw new Conflict("Vật phẩm đã hết hạn.");
        }
        return new Restore(container, slot, serialized);
    }

    private static void requireEmpty(JsonArray slots, int slot) {
        if (slot >= slots.size() || AdminItems.readStoredItem(slots.get(slot), false).isNotNullItem()) {
            throw new Conflict("Ô vật phẩm đã có đồ hoặc đã thay đổi. Không thể khôi phục.");
        }
    }

    private static void requireOwner(AdminAudit.Deletion deletion, InventoryData data) {
        if (deletion.accountId() != data.accountId()) {
            throw new Conflict("Nhân vật hoặc tài khoản của bản ghi đã thay đổi.");
        }
    }

    private static long audit(Connection connection, int id, InventoryData data, String action, String reason,
                              JsonElement before, JsonElement after) throws SQLException {
        return AdminAudit.record(connection, action, id, data.accountId(), data.character(), reason, before, after);
    }

    private static JsonObject auditSlot(Container container, int slot, String serialized, boolean restoreSource) {
        Item item = AdminItems.readStoredItem(new JsonPrimitive(serialized), false);
        JsonObject entry = new JsonObject();
        entry.addProperty("container", container.id());
        entry.addProperty("slot", slot);
        entry.add("item", AdminInventoryItem.describe(item, slot, null));
        entry.getAsJsonObject("item").remove("token");
        if (restoreSource) entry.addProperty("serialized", serialized);
        return entry;
    }

    private static void validateRequest(String action, JsonObject input) {
        Set<String> common = Set.of("container", "slot", "token", "action", "confirmDisconnect", "reason");
        Set<String> extra = switch (action) {
            case "delete" -> Set.of();
            case "update" -> Set.of("quantity", "options", "expiryDays");
            case "equipment" -> EQUIPMENT_FIELDS;
            default -> throw new IllegalArgumentException("Thao tác vật phẩm không hợp lệ.");
        };
        if (input.keySet().stream().anyMatch(key -> !common.contains(key) && !extra.contains(key))) {
            throw new IllegalArgumentException("Yêu cầu chứa dữ liệu vật phẩm không được hỗ trợ.");
        }
    }

    static boolean confirmDisconnect(JsonObject input) {
        return booleanField(input, "confirmDisconnect", false);
    }

    private static boolean booleanField(JsonObject input, String name, boolean fallback) {
        if (!input.has(name)) {
            return fallback;
        }
        JsonElement value = input.get(name);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Giá trị " + name + " phải là true hoặc false.");
        }
        return value.getAsBoolean();
    }

    private static String reason(JsonObject input) {
        return input.has("reason") ? AdminOperations.string(input, "reason", 400).strip() : "";
    }

    private static Change plan(int id, Container container, int slot, String expected, String action,
                               JsonObject input, JsonArray slots) {
        if (slot >= slots.size()) {
            throw new Conflict("Ô vật phẩm đã thay đổi. Hãy tải lại kho đồ.");
        }
        Item current = AdminItems.readStoredItem(slots.get(slot), false);
        String original = AdminItems.serializeItem(current);
        if (!current.isNotNullItem() || !token(id, container, slot, original).equals(expected)) {
            throw new Conflict("Vật phẩm trong ô đã thay đổi. Hãy tải lại kho đồ trước khi tiếp tục.");
        }
        Item replacement = AdminInventoryItem.change(current, action, input, container == Container.BODY);
        String serialized = AdminItems.serializeItem(replacement);
        return new Change(original, serialized);
    }

    private static Player livePlayer(int id) {
        Player live = Client.gI().getPlayer(id);
        if (live != null && (live.beforeDispose || live.getSession() == null || live.inventory == null)) {
            throw new Conflict("Nhân vật đang ngắt kết nối. Hãy tải lại kho đồ.");
        }
        return live;
    }

    private static Map<Container, JsonArray> snapshot(Player live) {
        Map<Container, JsonArray> data = new EnumMap<>(Container.class);
        for (Container container : Container.values()) {
            data.put(container, snapshot(live, container));
        }
        return data;
    }

    private static JsonArray snapshot(Player live, Container container) {
        List<Item> slots = switch (container) {
            case BODY -> live.inventory.itemsBody;
            case BAG -> live.inventory.itemsBag;
            case BOX -> live.inventory.itemsBox;
        };
        synchronized (slots) {
            try {
                return parse(AdminItems.serializeItems(slots));
            } catch (ConcurrentModificationException | NullPointerException e) {
                throw new Conflict("Kho đồ đang cập nhật. Hãy tải lại sau khi hoàn tất thao tác trong game.");
            }
        }
    }

    private static InventoryData read(Connection connection, int id, boolean lock) throws SQLException {
        String query = "SELECT account_id, name, items_body, items_bag, items_box FROM player WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(lock ? query + " FOR UPDATE" : query)) {
            statement.setInt(1, id);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("Không tìm thấy nhân vật.");
                }
                Map<Container, JsonArray> result = new EnumMap<>(Container.class);
                for (Container container : Container.values()) {
                    result.put(container, parse(row.getString(container.field)));
                }
                return new InventoryData(row.getInt("account_id"), row.getString("name"), result);
            }
        }
    }

    private static void write(Connection connection, int id, Container container, JsonArray slots) throws SQLException {
        // Field names come from the enum, while inventory data and IDs are bound parameters.
        try (PreparedStatement statement = connection.prepareStatement("UPDATE player SET " + container.field + " = ? WHERE id = ?")) {
            statement.setString(1, slots.toString());
            statement.setInt(2, id);
            statement.executeUpdate();
        }
    }

    private static JsonArray parse(String json) {
        JsonElement value = json == null ? null : new JsonParser().parse(json);
        if (value == null || !value.isJsonArray()) {
            throw new IllegalArgumentException("Dữ liệu kho đồ không hợp lệ.");
        }
        return value.getAsJsonArray();
    }

    private static JsonObject describe(int id, Map<Container, JsonArray> inventory, boolean online) {
        JsonArray containers = new JsonArray();
        for (Container container : Container.values()) {
            JsonArray slots = inventory.get(container);
            JsonArray items = new JsonArray();
            for (int slot = 0; slot < slots.size(); slot++) {
                Item item = AdminItems.readStoredItem(slots.get(slot), false);
                if (item.isNotNullItem()) {
                    String version = token(id, container, slot, AdminItems.serializeItem(item));
                    items.add(AdminInventoryItem.describe(item, slot, version));
                }
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("id", container.id());
            entry.addProperty("label", container.label);
            entry.addProperty("capacity", slots.size());
            entry.add("items", items);
            containers.add(entry);
        }
        JsonObject response = new JsonObject();
        response.addProperty("online", online);
        response.add("containers", containers);
        return response;
    }

    private static JsonObject result(JsonObject response, boolean changed, boolean disconnected) {
        response.addProperty("changed", changed);
        response.addProperty("disconnected", disconnected);
        String message = disconnected ? "Đã ngắt kết nối và lưu thay đổi. Nhân vật có thể đăng nhập lại."
                : changed ? "Đã lưu thay đổi vật phẩm." : "Vật phẩm đã có các giá trị đã chọn.";
        response.addProperty("message", message);
        return response;
    }

    private static String token(int id, Container container, int slot, String serialized) {
        byte[] bytes = (id + ":" + container.id() + ":" + slot + ":" + serialized).getBytes(StandardCharsets.UTF_8);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private enum Container {
        BODY("Đang mặc", "items_body"), BAG("Hành trang", "items_bag"), BOX("Rương đồ", "items_box");

        final String label;
        final String field;

        Container(String label, String field) {
            this.label = label;
            this.field = field;
        }

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Container fromId(String id) {
            return switch (id) {
                case "body" -> BODY;
                case "bag" -> BAG;
                case "box" -> BOX;
                default -> throw new IllegalArgumentException("Kho đồ không hợp lệ.");
            };
        }
    }

    private record Change(String before, String serialized) {
        boolean changed() {
            return !serialized.equals(before);
        }
    }

    private record InventoryData(int accountId, String character, Map<Container, JsonArray> inventory) {}
    private record Selection(Container container, int slot, String token) {}
    private record BatchChange(Selection selection, Change change) {}
    private record BatchRequest(List<Selection> selection, JsonObject equipment, boolean preview, String previewToken,
                                boolean confirm, String reason) {}
    private record Restore(Container container, int slot, String serialized) {}

    static final class Conflict extends RuntimeException {
        Conflict(String message) {
            super(message);
        }
    }
}
