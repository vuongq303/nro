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
import nro.models.utils.Logger;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ConcurrentModificationException;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class AdminInventory {

    private AdminInventory() {
    }

    static JsonObject view(int id) throws SQLException {
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            if (live != null) {
                return describe(id, snapshot(live), true);
            }
            try (Connection connection = LocalManager.getConnection()) {
                return describe(id, read(connection, id, false), false);
            }
        }
    }

    static JsonObject change(int id, JsonObject input) throws SQLException {
        Container container = Container.fromId(AdminOperations.string(input, "container", 8));
        int slot = AdminOperations.integer(input, "slot", Integer.MAX_VALUE);
        String expected = AdminOperations.string(input, "token", 64);
        String action = AdminOperations.string(input, "action", 10);
        validateRequest(action, input);

        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            boolean disconnected = false;
            if (live != null) {
                JsonArray liveSlots = snapshot(live, container);
                Change change = plan(id, container, slot, expected, action, input, liveSlots);
                if (!change.changed()) {
                    return result(describe(id, snapshot(live), true), false, false);
                }
                if (!input.has("confirmDisconnect") || !input.get("confirmDisconnect").getAsBoolean()) {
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
                    Map<Container, JsonArray> inventory = read(connection, id, true);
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

    private static void validateRequest(String action, JsonObject input) {
        Set<String> common = Set.of("container", "slot", "token", "action", "confirmDisconnect");
        Set<String> extra = switch (action) {
            case "delete" -> Set.of();
            case "update" -> Set.of("quantity", "options");
            case "equipment" -> Set.of("upgradeLevel", "openedStars", "activationId");
            default -> throw new IllegalArgumentException("Thao tác vật phẩm không hợp lệ.");
        };
        if (input.keySet().stream().anyMatch(key -> !common.contains(key) && !extra.contains(key))) {
            throw new IllegalArgumentException("Yêu cầu chứa dữ liệu vật phẩm không được hỗ trợ.");
        }
        if (input.has("confirmDisconnect") && (!input.get("confirmDisconnect").isJsonPrimitive()
                || !input.getAsJsonPrimitive("confirmDisconnect").isBoolean())) {
            throw new IllegalArgumentException("Xác nhận ngắt kết nối phải là true hoặc false.");
        }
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
        return new Change(serialized, !serialized.equals(original));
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

    private static Map<Container, JsonArray> read(Connection connection, int id, boolean lock) throws SQLException {
        String query = "SELECT items_body, items_bag, items_box FROM player WHERE id = ?";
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
                return result;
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

    private record Change(String serialized, boolean changed) {
    }

    static final class Conflict extends RuntimeException {
        Conflict(String message) {
            super(message);
        }
    }
}
