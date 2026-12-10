package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import nro.models.data.LocalManager;
import nro.models.network.Message;
import nro.models.player.Inventory;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.Service;
import nro.models.services.TaskService;
import nro.models.task.TaskMain;
import nro.models.utils.Logger;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Set;

final class AdminOperations {

    private static final long MAX_POWER = 90_010_000_000L;
    private static final Set<String> STATS = Set.of(
            "gold", "gem", "ruby", "power", "potential", "eventPoint", "petPower", "taskId", "taskIndex");

    private AdminOperations() {
    }

    static String give(int id, JsonObject body) throws SQLException {
        int itemId = integer(body, "itemId", Short.MAX_VALUE);
        int quantity = integer(body, "quantity", 100);
        if (quantity < 1) {
            throw new IllegalArgumentException("Số lượng phải từ 1 đến 100.");
        }
        String options = body.has("options") ? string(body, "options", 400) : "";
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            AdminItems.Grant grant;
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    PlayerRow row = readPlayer(connection, id);
                    grant = AdminItems.plan(live, row.bag(), itemId, quantity, options);
                    try (PreparedStatement statement = connection.prepareStatement(
                            "UPDATE player SET items_bag = ? WHERE id = ?")) {
                        statement.setString(1, grant.serializedBag());
                        statement.setInt(2, id);
                        statement.executeUpdate();
                    }
                    connection.commit();
                } catch (SQLException | RuntimeException e) {
                    connection.rollback();
                    throw e;
                }
            }
            if (live != null) {
                grant.apply(live);
                InventoryService.gI().sendItemBagSlots(live);
                Service.gI().sendThongBao(live, "Bạn nhận được vật phẩm từ quản trị viên.");
            }
            audit("give item " + itemId + " x" + quantity + " to " + id);
            return live == null ? "Đã lưu vật phẩm vào túi. Nhân vật sẽ nhận khi đăng nhập."
                    : "Đã tặng và lưu vật phẩm cho nhân vật đang online.";
        }
    }

    static String stats(int id, JsonObject body) throws SQLException {
        if (body.entrySet().isEmpty() || !STATS.containsAll(body.keySet())) {
            throw new IllegalArgumentException("Hãy chọn ít nhất một chỉ số được hỗ trợ.");
        }
        Long gold = optional(body, "gold", Inventory.LIMIT_GOLD);
        Long gem = optional(body, "gem", Integer.MAX_VALUE);
        Long ruby = optional(body, "ruby", Integer.MAX_VALUE);
        Long power = optional(body, "power", MAX_POWER);
        Long potential = optional(body, "potential", Long.MAX_VALUE);
        Long eventPoint = optional(body, "eventPoint", Integer.MAX_VALUE);
        Long petPower = optional(body, "petPower", MAX_POWER);
        Long taskId = optional(body, "taskId", Byte.MAX_VALUE);
        Long taskIndex = optional(body, "taskIndex", Byte.MAX_VALUE);

        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            TaskMain updatedTask = null;
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    PlayerRow row = readPlayer(connection, id);
                    JsonArray inventory = null;
                    JsonArray points = null;
                    JsonArray task = null;
                    JsonArray pet = null;
                    if (gold != null || gem != null || ruby != null) {
                        inventory = array(row.inventory());
                        set(inventory, 0, gold);
                        set(inventory, 1, gem);
                        set(inventory, 2, ruby);
                    }
                    if (power != null || potential != null) {
                        points = array(row.points());
                        set(points, 1, power);
                        set(points, 2, potential);
                    }
                    if (petPower != null) {
                        pet = array(row.pet());
                        if (pet.size() < 2 || (live != null && live.pet == null)) {
                            throw new IllegalArgumentException("Nhân vật chưa có đệ tử.");
                        }
                        JsonArray petPoints = array(pet.get(1).getAsString());
                        set(petPoints, 1, petPower);
                        pet.set(1, new JsonPrimitive(petPoints.toString()));
                    }
                    if (taskId != null || taskIndex != null) {
                        task = array(row.task());
                        TaskMain current = live == null ? null : live.playerTask.taskMain;
                        int idToSet = taskId != null ? taskId.intValue()
                                : current != null ? current.id : task.get(0).getAsInt();
                        int indexToSet = taskIndex == null ? 0 : taskIndex.intValue();
                        TaskMain template = Manager.TASKS.stream()
                                .filter(candidate -> candidate.id == idToSet)
                                .findFirst()
                                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy nhiệm vụ chính."));
                        if (indexToSet >= template.subTasks.size()) {
                            throw new IllegalArgumentException("Bước nhiệm vụ không tồn tại.");
                        }
                        while (task.size() < 4) {
                            task.add(new JsonPrimitive(0));
                        }
                        task.set(0, new JsonPrimitive(idToSet));
                        task.set(1, new JsonPrimitive(indexToSet));
                        task.set(2, new JsonPrimitive(0));
                        long started = System.currentTimeMillis();
                        task.set(3, new JsonPrimitive(started));
                        if (live != null) {
                            updatedTask = TaskService.gI().getTaskMainById(live, idToSet);
                            updatedTask.index = indexToSet;
                            updatedTask.subTasks.get(indexToSet).count = 0;
                            updatedTask.lastTime = started;
                        }
                    }

                    try (PreparedStatement statement = connection.prepareStatement("""
                            UPDATE player SET data_inventory = COALESCE(?, data_inventory),
                              data_point = COALESCE(?, data_point), event_point = COALESCE(?, event_point),
                              pet = COALESCE(?, pet), data_task = COALESCE(?, data_task) WHERE id = ?
                            """)) {
                        statement.setString(1, inventory == null ? null : inventory.toString());
                        statement.setString(2, points == null ? null : points.toString());
                        if (eventPoint == null) {
                            statement.setNull(3, Types.INTEGER);
                        } else {
                            statement.setInt(3, eventPoint.intValue());
                        }
                        statement.setString(4, pet == null ? null : pet.toString());
                        statement.setString(5, task == null ? null : task.toString());
                        statement.setInt(6, id);
                        statement.executeUpdate();
                    }
                    connection.commit();
                } catch (SQLException | RuntimeException e) {
                    connection.rollback();
                    throw e;
                }
            }

            boolean powerRefresh = false;
            if (live != null) {
                if (gold != null) live.inventory.gold = gold;
                if (gem != null) live.inventory.gem = gem.intValue();
                if (ruby != null) live.inventory.ruby = ruby.intValue();
                if (power != null) {
                    long previous = live.nPoint.power;
                    live.nPoint.power = power;
                    powerRefresh = !sendPowerChange(live, previous, power);
                }
                if (potential != null) live.nPoint.tiemNang = potential;
                if (eventPoint != null) live.event.setEventPoint(eventPoint.intValue());
                if (petPower != null) live.pet.nPoint.power = petPower;
                if (updatedTask != null) {
                    live.playerTask.taskMain = updatedTask;
                    TaskService.gI().sendTaskMain(live);
                }
                if (gold != null || gem != null || ruby != null) {
                    Service.gI().sendMoney(live);
                }
                if (power != null || potential != null) {
                    Service.gI().point(live);
                }
                if (petPower != null) {
                    Service.gI().showInfoPet(live);
                }
                Service.gI().sendThongBao(live, "Quản trị viên đã cập nhật chỉ số của bạn.");
            }
            audit("update " + body.keySet() + " for " + id);
            if (live == null) return "Đã lưu chỉ số.";
            return powerRefresh ? "Đã lưu chỉ số. Hãy đăng nhập lại để đồng bộ hiển thị sức mạnh."
                    : "Đã lưu và cập nhật nhân vật đang online.";
        }
    }

    private static boolean sendPowerChange(Player player, long previous, long power) {
        // The game client receives signed 32-bit power deltas in command -3.
        if (previous < -MAX_POWER || previous > MAX_POWER) return false;
        long remaining = power - previous;
        while (remaining != 0) {
            int delta = (int) Math.max(Integer.MIN_VALUE, Math.min(remaining, Integer.MAX_VALUE));
            Message message = new Message(-3);
            try {
                message.writeByte(0);
                message.writeInt(delta);
                player.sendMessage(message);
            } catch (IOException e) {
                return false;
            } finally {
                message.cleanup();
            }
            remaining -= delta;
        }
        return true;
    }

    static String account(int id, JsonObject body) throws SQLException {
        String action = string(body, "action", 15);
        if (!Set.of("kick", "ban", "unban").contains(action)) {
            throw new IllegalArgumentException("Thao tác tài khoản không hợp lệ.");
        }
        synchronized (Client.PLAYER_STATE_LOCK) {
            if (!"kick".equals(action)) {
                try (Connection connection = LocalManager.getConnection()) {
                    int accountId;
                    try (PreparedStatement statement = connection.prepareStatement(
                            "SELECT account_id FROM player WHERE id = ?")) {
                        statement.setInt(1, id);
                        try (ResultSet rows = statement.executeQuery()) {
                            if (!rows.next() || (accountId = rows.getInt(1)) <= 0) throw unknownPlayer();
                        }
                    }
                    try (PreparedStatement statement = connection.prepareStatement("UPDATE account SET ban = ? WHERE id = ?")) {
                        statement.setBoolean(1, "ban".equals(action));
                        statement.setInt(2, accountId);
                        statement.executeUpdate();
                    }
                }
            }
            if (!"unban".equals(action)) {
                Player live = livePlayer(id);
                if (live != null) {
                    Client.gI().kickSession(live.getSession());
                } else if ("kick".equals(action)) {
                    throw new IllegalArgumentException("Nhân vật không online.");
                }
            }
            audit(action + " for " + id);
            return switch (action) {
                case "ban" -> "Đã khóa tài khoản.";
                case "unban" -> "Đã mở khóa tài khoản.";
                default -> "Đã ngắt kết nối nhân vật.";
            };
        }
    }

    static String announce(JsonObject body) {
        String message = string(body, "message", 500).strip();
        if (message.isEmpty()) {
            throw new IllegalArgumentException("Hãy nhập nội dung thông báo.");
        }
        synchronized (Client.PLAYER_STATE_LOCK) {
            Service.gI().sendThongBaoAllPlayer(message);
        }
        audit("send server announcement");
        return "Đã gửi thông báo cho người chơi online.";
    }

    private static Player livePlayer(int id) {
        Player live = Client.gI().getPlayer(id);
        if (live != null && (live.beforeDispose || live.getSession() == null)) {
            throw new IllegalArgumentException("Nhân vật đang ngắt kết nối. Hãy tải lại trạng thái rồi thử lại.");
        }
        return live;
    }

    private static PlayerRow readPlayer(Connection connection, int id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT items_bag, data_inventory, data_point, pet, data_task
                FROM player WHERE id = ? FOR UPDATE
                """)) {
            statement.setInt(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) throw unknownPlayer();
                return new PlayerRow(rows.getString("items_bag"), rows.getString("data_inventory"),
                        rows.getString("data_point"), rows.getString("pet"), rows.getString("data_task"));
            }
        }
    }

    private static IllegalArgumentException unknownPlayer() {
        return new IllegalArgumentException("Không tìm thấy nhân vật.");
    }

    private static JsonArray array(String json) {
        return new JsonParser().parse(json).getAsJsonArray();
    }

    private static void set(JsonArray values, int position, Long value) {
        if (value != null) values.set(position, new JsonPrimitive(value));
    }

    static String string(JsonObject body, String key, int max) {
        if (!body.has(key) || !body.get(key).isJsonPrimitive()) {
            throw new IllegalArgumentException("Thiếu trường " + key + ".");
        }
        String value = body.get(key).getAsString();
        if (value.length() > max) {
            throw new IllegalArgumentException("Trường " + key + " quá dài.");
        }
        return value;
    }

    private static Long optional(JsonObject body, String key, long max) {
        return body.has(key) ? number(body, key, max) : null;
    }

    static int integer(JsonObject body, String key, int max) {
        return (int) number(body, key, max);
    }

    private static long number(JsonObject body, String key, long max) {
        try {
            long value = Long.parseLong(string(body, key, 20).strip());
            if (value < 0 || value > max) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " phải là số nguyên từ 0 đến " + max + ".");
        }
    }

    private static void audit(String action) {
        Logger.log(Logger.YELLOW, "[Admin web] " + action + "\n");
    }

    private record PlayerRow(String bag, String inventory, String points, String pet, String task) {
    }
}
