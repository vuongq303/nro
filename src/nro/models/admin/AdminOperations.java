package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import nro.models.data.LocalManager;
import nro.models.database.PlayerDAO;
import nro.models.item.Item;
import nro.models.map.service.ItemMapService;
import nro.models.network.Message;
import nro.models.player.Inventory;
import nro.models.player.NPoint;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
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
import java.util.List;
import java.util.Set;

public final class AdminOperations {

    private static final Set<String> STATS = Set.of(
            "gold", "gem", "ruby", "power", "potential", "eventPoint", "petPower", "taskId", "taskIndex",
            "expectedTaskId", "expectedTaskIndex");

    private AdminOperations() {
    }

    static String give(int id, JsonObject body) throws SQLException {
        int itemId = integer(body, "itemId", Short.MAX_VALUE);
        int quantity = integer(body, "quantity", 100);
        String source = body.has("source") ? string(body, "source", 70) : "";
        return give(id, itemId, quantity, body.get("options"), source);
    }

    public static String give(int id, int itemId, int quantity, String options) throws SQLException {
        return give(id, itemId, quantity, options == null ? null : new JsonPrimitive(options), "");
    }

    private static String give(int id, int itemId, int quantity, JsonElement input, String source) throws SQLException {
        if (quantity < 1 || quantity > 100) {
            throw new IllegalArgumentException("Số lượng phải từ 1 đến 100.");
        }
        var template = AdminItems.requireTemplate(itemId);
        int type = template.type;
        String restriction = giftRestriction(itemId, type);
        if (restriction != null) {
            throw new IllegalArgumentException(restriction);
        }
        boolean effect = isEffectGift(itemId, type);
        if (effect) {
            if (!source.isBlank()) {
                throw new IllegalArgumentException("Vật phẩm dùng ngay không có lựa chọn nguồn.");
            }
            if (input != null && !(input.isJsonPrimitive() && input.getAsString().isBlank())
                    && !(input.isJsonArray() && input.getAsJsonArray().size() == 0)) {
                throw new IllegalArgumentException("Vật phẩm này có hiệu ứng trực tiếp. Hãy để trống ô chỉ số.");
            }
        }
        List<Item.ItemOption> options = AdminItems.giftOptions(template, input);
        AdminAudit.ensureStorage();
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            String result;
            switch (type) {
                case 9 -> result = giveCurrency(id, live, quantity, Currency.GOLD);
                case 10 -> result = giveCurrency(id, live, quantity, Currency.GEM);
                case 34 -> result = giveCurrency(id, live, quantity, Currency.RUBY);
                default -> {
                    if (effect) {
                        result = giveSpecialItem(id, live, itemId, quantity);
                    } else {
                        Object bagLock = live == null ? Client.PLAYER_STATE_LOCK : live.inventory.itemsBag;
                        synchronized (bagLock) {
                            result = giveStoredItem(id, live, itemId, quantity, options, source);
                        }
                    }
                }
            }
            audit("give item " + itemId + " x" + quantity + " to " + id);
            return result;
        }
    }

    static String giftRestriction(int itemId, int type) {
        ItemMapService itemMaps = ItemMapService.gI();
        if (itemMaps.isBlackBall(itemId) || itemMaps.isNamecBall(itemId) || itemMaps.isNamecBallStone(itemId)) {
            return "Nhân vật phải nhặt ngọc rồng này trong sự kiện gốc.";
        }
        if (type == 13) {
            return "Hãy mua bùa tại Bà Hạt Mít để chọn thời hạn có hiệu lực.";
        }
        return null;
    }

    static boolean isEffectGift(int itemId, int type) {
        return type == 9 || type == 10 || type == 34 || itemId == 74 || itemId == 453 || itemId == 517 || itemId == 518;
    }

    private static String giveStoredItem(int id, Player live, int itemId, int quantity, List<Item.ItemOption> options,
                                         String source) throws SQLException {
        AdminItems.Grant grant;
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                PlayerRow row = readPlayer(connection, id);
                JsonArray before = array(live == null ? row.bag() : AdminItems.serializeItems(live.inventory.itemsBag));
                grant = AdminItems.plan(live, row.bag(), itemId, quantity, options, source, row.gender());
                writeField(connection, id, "UPDATE player SET items_bag = ? WHERE id = ?", grant.serializedBag());
                String reason = "Tặng " + quantity + " × " + AdminItems.requireTemplate(itemId).name;
                recordPlayer(connection, id, row, "item.give", reason,
                        giftSlots(grant.slots().keySet(), before),
                        giftSlots(grant.slots().keySet(), array(grant.serializedBag())));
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
        return live == null ? "Đã lưu vật phẩm vào túi. Nhân vật sẽ nhận khi đăng nhập."
                : "Đã tặng và lưu vật phẩm cho nhân vật đang online.";
    }

    private enum Currency {
        GOLD(0, Inventory.LIMIT_GOLD, "vàng"), GEM(1, Integer.MAX_VALUE, "ngọc xanh"),
        RUBY(2, Integer.MAX_VALUE, "hồng ngọc");

        final int index;
        final long max;
        final String label;

        Currency(int index, long max, String label) {
            this.index = index;
            this.max = max;
            this.label = label;
        }
    }

    private static String giveCurrency(int id, Player live, int quantity, Currency currency) throws SQLException {
        long credited;
        long balance;
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                PlayerRow row = readPlayer(connection, id);
                JsonArray inventory = array(live == null ? row.inventory() : PlayerDAO.serializeInventory(live));
                long previous = inventory.get(currency.index).getAsLong();
                if (currency == Currency.GOLD && previous > currency.max - quantity) {
                    throw new IllegalArgumentException("Vàng sau khi nhận vượt giới hạn.");
                }
                balance = Math.min(currency.max, previous + quantity);
                credited = balance - previous;
                if (credited <= 0) {
                    throw new IllegalArgumentException("Nhân vật đã đạt giới hạn " + currency.label + ".");
                }
                set(inventory, currency.index, balance);
                writeField(connection, id, "UPDATE player SET data_inventory = ? WHERE id = ?", inventory.toString());
                recordPlayer(connection, id, row, "item.give", "Cộng " + credited + " " + currency.label,
                        new JsonPrimitive(Long.toString(previous)), new JsonPrimitive(Long.toString(balance)));
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
        if (live != null) {
            switch (currency) {
                case GOLD -> live.inventory.gold = balance;
                case GEM -> live.inventory.gem = (int) balance;
                case RUBY -> live.inventory.ruby = (int) balance;
            }
            Service.gI().sendMoney(live);
        }
        return "Đã cộng " + credited + " " + currency.label + " vào số dư.";
    }

    private static String giveSpecialItem(int id, Player live, int itemId, int quantity) throws SQLException {
        if (itemId == 74) {
            if (live == null || live.isDie() || quantity != 1) {
                throw new IllegalArgumentException("Chọn số lượng 1 và nhân vật đang sống, online để hồi đầy HP và KI.");
            }
            JsonObject before = hpKi(live);
            InventoryService.gI().addItemBag(live, ItemService.gI().createNewItem((short) itemId));
            recordExternal("item.give", id, (int) live.getSession().userId, live.name, "Hồi đầy HP và KI", before, hpKi(live));
            return "Đã hồi đầy HP và KI.";
        }
        if (itemId == 453) {
            if (quantity != 1) throw new IllegalArgumentException("Tàu Tennis chỉ cần tặng một lần.");
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    PlayerRow row = readPlayer(connection, id);
                    try (PreparedStatement statement = connection.prepareStatement(
                            "UPDATE player SET have_tennis_space_ship = 1 WHERE id = ?")) {
                        statement.setInt(1, id);
                        statement.executeUpdate();
                    }
                    recordPlayer(connection, id, row, "item.give", "Mở tàu Tennis",
                            new JsonPrimitive(row.tennis()), new JsonPrimitive(true));
                    connection.commit();
                } catch (SQLException | RuntimeException e) {
                    connection.rollback();
                    throw e;
                }
            }
            if (live != null) {
                InventoryService.gI().addItemBag(live, ItemService.gI().createNewItem((short) itemId));
            }
            return "Đã mở tàu Tennis cho nhân vật.";
        }

        boolean bag = itemId == 517;
        List<Item> items = live == null ? null : bag ? live.inventory.itemsBag : live.inventory.itemsBox;
        Object itemsLock = items == null ? Client.PLAYER_STATE_LOCK : items;
        synchronized (itemsLock) {
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    PlayerRow row = readPlayer(connection, id);
                    JsonArray slots = array(items == null ? (bag ? row.bag() : row.box()) : AdminItems.serializeItems(items));
                    int previousCapacity = slots.size();
                    int max = bag ? Inventory.MAX_ITEMS_BAG : Inventory.MAX_ITEMS_BOX;
                    if (quantity > max - slots.size()) {
                        throw new IllegalArgumentException("Số ô mở rộng vượt giới hạn " + max + " ô.");
                    }
                    for (int i = 0; i < quantity; i++) {
                        slots.add("[-1,0,\"[]\",0]");
                    }
                    String sql = bag ? "UPDATE player SET items_bag = ? WHERE id = ?" : "UPDATE player SET items_box = ? WHERE id = ?";
                    writeField(connection, id, sql, slots.toString());
                    recordPlayer(connection, id, row, "item.give", bag ? "Mở thêm ô hành trang" : "Mở thêm ô rương đồ",
                            new JsonPrimitive(previousCapacity), new JsonPrimitive(slots.size()));
                    connection.commit();
                } catch (SQLException | RuntimeException e) {
                    connection.rollback();
                    throw e;
                }
            }
            if (items != null) {
                for (int i = 0; i < quantity; i++) {
                    InventoryService.gI().addItemBag(live, ItemService.gI().createNewItem((short) itemId));
                }
                if (bag) InventoryService.gI().sendItemBagSlots(live);
            }
        }
        return "Đã mở thêm " + quantity + (bag ? " ô hành trang." : " ô rương đồ.");
    }

    private static JsonArray giftSlots(Set<Integer> changed, JsonArray saved) {
        JsonArray slots = new JsonArray();
        for (int index : changed.stream().sorted().toList()) {
            Item item = AdminItems.readStoredItem(saved.get(index), false);
            JsonObject slot = new JsonObject();
            slot.addProperty("slot", index + 1);
            if (item.isNotNullItem()) {
                slot.addProperty("item", item.template.name);
                slot.addProperty("id", item.template.id);
                slot.addProperty("quantity", item.quantity);
                JsonArray options = new JsonArray();
                for (Item.ItemOption option : item.itemOptions) {
                    options.add(option.getOptionString());
                }
                slot.add("options", options);
            }
            slots.add(slot);
        }
        return slots;
    }

    private static JsonObject hpKi(Player player) {
        JsonObject values = new JsonObject();
        values.addProperty("hp", player.nPoint.hp);
        values.addProperty("ki", player.nPoint.mp);
        return values;
    }

    private static void recordPlayer(Connection connection, int id, PlayerRow row, String action, String reason,
                                     JsonElement before, JsonElement after) throws SQLException {
        AdminAudit.record(connection, action, id, row.accountId() > 0 ? row.accountId() : null, row.name(), reason, before, after);
    }

    static void recordExternal(String action, Integer id, Integer accountId, String name, String reason,
                               JsonElement before, JsonElement after) {
        try {
            AdminAudit.record(action, id, accountId, name, reason, before, after);
        } catch (SQLException e) {
            Logger.logException(AdminOperations.class, e, "Lỗi lưu nhật ký " + action);
        }
    }

    private static void writeField(Connection connection, int id, String sql, String json) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, json);
            statement.setInt(2, id);
            statement.executeUpdate();
        }
    }

    static String stats(int id, JsonObject body) throws SQLException {
        if (body.entrySet().isEmpty() || !STATS.containsAll(body.keySet())) {
            throw new IllegalArgumentException("Hãy chọn ít nhất một chỉ số được hỗ trợ.");
        }
        Long gold = optional(body, "gold", Inventory.LIMIT_GOLD);
        Long gem = optional(body, "gem", Integer.MAX_VALUE);
        Long ruby = optional(body, "ruby", Integer.MAX_VALUE);
        Long power = optional(body, "power", NPoint.MAX_POWER);
        Long potential = optional(body, "potential", Long.MAX_VALUE);
        Long eventPoint = optional(body, "eventPoint", Integer.MAX_VALUE);
        Long petPower = optional(body, "petPower", NPoint.MAX_POWER);
        Long taskId = optional(body, "taskId", Byte.MAX_VALUE);
        Long taskIndex = optional(body, "taskIndex", Byte.MAX_VALUE);
        Long expectedTaskId = optional(body, "expectedTaskId", Byte.MAX_VALUE);
        Long expectedTaskIndex = optional(body, "expectedTaskIndex", Byte.MAX_VALUE);
        boolean editTask = taskId != null || taskIndex != null;
        if ((expectedTaskId != null || expectedTaskIndex != null)
                && (!editTask || expectedTaskId == null || expectedTaskIndex == null)) {
            throw new IllegalArgumentException("Cần cả nhiệm vụ và bước hiện tại khi xác nhận chuyển nhiệm vụ.");
        }
        AdminAudit.ensureStorage();

        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            TaskMain updatedTask = null;
            boolean movedTask = false;
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    PlayerRow row = readPlayer(connection, id);
                    JsonArray inventory = null;
                    JsonArray points = null;
                    JsonArray task = null;
                    JsonArray pet = null;
                    JsonObject before = new JsonObject();
                    JsonObject after = new JsonObject();
                    AdminTaskCatalog.Position originalTask = null;
                    if (gold != null || gem != null || ruby != null) {
                        inventory = array(live == null ? row.inventory() : PlayerDAO.serializeInventory(live));
                        diffValue(before, after, "gold", inventory.get(0).getAsLong(), gold);
                        diffValue(before, after, "gem", inventory.get(1).getAsLong(), gem);
                        diffValue(before, after, "ruby", inventory.get(2).getAsLong(), ruby);
                        set(inventory, 0, gold);
                        set(inventory, 1, gem);
                        set(inventory, 2, ruby);
                    }
                    if (power != null || potential != null) {
                        points = array(live == null ? row.points() : PlayerDAO.serializePoints(live));
                        diffValue(before, after, "power", points.get(1).getAsLong(), power);
                        diffValue(before, after, "potential", points.get(2).getAsLong(), potential);
                        set(points, 1, power);
                        set(points, 2, potential);
                    }
                    if (petPower != null) {
                        pet = array(live == null ? row.pet() : PlayerDAO.serializePet(live));
                        if (pet.size() < 2) {
                            throw new IllegalArgumentException("Nhân vật chưa có đệ tử.");
                        }
                        AdminDiscipleStats.validateLegacyPower(pet, live == null ? null : live.pet, petPower);
                        JsonArray petPoints = array(pet.get(1).getAsString());
                        diffValue(before, after, "petPower", petPoints.get(1).getAsLong(), petPower);
                        set(petPoints, 1, petPower);
                        pet.set(1, new JsonPrimitive(petPoints.toString()));
                    }
                    if (editTask) {
                        originalTask = AdminTaskCatalog.position(live, row.task());
                        int currentId = originalTask.id();
                        int currentIndex = originalTask.index();
                        if (expectedTaskId != null && (expectedTaskId != currentId || expectedTaskIndex != currentIndex)) {
                            throw taskChanged();
                        }
                        int idToSet = taskId != null ? taskId.intValue() : currentId;
                        int indexToSet = taskIndex != null ? taskIndex.intValue() : idToSet == currentId ? currentIndex : 0;
                        byte gender = live == null ? row.gender() : live.gender;
                        TaskMain template = TaskService.gI().findTaskMainById(idToSet, gender);
                        if (template == null) {
                            throw new IllegalArgumentException("Không tìm thấy nhiệm vụ chính.");
                        }
                        if (indexToSet < 0 || indexToSet >= template.subTasks.size()) {
                            throw new IllegalArgumentException("Bước nhiệm vụ không tồn tại.");
                        }
                        movedTask = idToSet != currentId || indexToSet != currentIndex;
                        if (movedTask && !AdminTaskCatalog.inStory(idToSet, gender)) {
                            throw new IllegalArgumentException("Nhiệm vụ này thuộc hành tinh khác với nhân vật.");
                        }
                        if (movedTask) {
                            long started = System.currentTimeMillis();
                            task = new AdminTaskCatalog.Position(idToSet, indexToSet, 0, started).serialize();
                            before.add("task", originalTask.serialize());
                            after.add("task", task);
                            if (live != null) {
                                updatedTask = template;
                                updatedTask.index = indexToSet;
                                updatedTask.subTasks.get(indexToSet).count = 0;
                                updatedTask.lastTime = started;
                            }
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
                        if (originalTask != null && live != null) {
                            AdminTaskCatalog.Position latest = AdminTaskCatalog.position(live, row.task());
                            if (latest.id() != originalTask.id() || latest.index() != originalTask.index()) {
                                throw taskChanged();
                            }
                            if (!movedTask) {
                                task = latest.serialize();
                            }
                        }
                        statement.setString(4, pet == null ? null : pet.toString());
                        statement.setString(5, task == null ? null : task.toString());
                        statement.setInt(6, id);
                        statement.executeUpdate();
                    }
                    if (eventPoint != null) {
                        long previous = live == null ? row.eventPoint() : live.event.getEventPoint();
                        diffValue(before, after, "eventPoint", previous, eventPoint);
                    }
                    if (before.size() != 0) {
                        recordPlayer(connection, id, row, "player.stats", movedTask ? "Chuyển nhiệm vụ" : "Sửa chỉ số", before, after);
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
                Service.gI().sendThongBao(live, movedTask ? "Quản trị viên đã chuyển nhiệm vụ của bạn."
                        : "Quản trị viên đã cập nhật chỉ số của bạn.");
            }
            audit("update " + body.keySet() + " for " + id);
            String result = movedTask ? "Đã chuyển đến bước nhiệm vụ đã chọn. Số đếm của bước bắt đầu lại từ 0."
                    : live == null ? "Đã lưu chỉ số." : "Đã lưu và cập nhật nhân vật đang online.";
            return powerRefresh ? result + " Hãy đăng nhập lại để đồng bộ hiển thị sức mạnh." : result;
        }
    }

    private static IllegalArgumentException taskChanged() {
        return new IllegalArgumentException("Tiến độ nhiệm vụ đã thay đổi. Hãy tải lại trước khi chọn bước.");
    }

    private static void diffValue(JsonObject before, JsonObject after, String key, long previous, Long value) {
        if (value != null && previous != value) {
            before.addProperty(key, Long.toString(previous));
            after.addProperty(key, Long.toString(value));
        }
    }

    private static boolean sendPowerChange(Player player, long previous, long power) {
        // The game client receives signed 32-bit power deltas in command -3.
        if (previous < -NPoint.MAX_POWER || previous > NPoint.MAX_POWER) return false;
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
            if ("kick".equals(action)) {
                Player live = livePlayer(id);
                if (live == null) throw new IllegalArgumentException("Nhân vật không online.");
                Client.gI().kickSession(live.getSession());
                audit(action + " for " + id);
                return "Đã ngắt kết nối nhân vật.";
            }

            boolean ban = "ban".equals(action);
            int accountId = AdminAccounts.legacyBanPlayer(id, ban);
            if (ban) {
                AdminAccounts.disconnect(accountId);
            }
            audit(action + " for " + id);
            return ban ? "Đã khóa tài khoản." : "Đã mở khóa tài khoản.";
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
        recordExternal("server.announce", null, null, null, "Thông báo toàn máy chủ", null, new JsonPrimitive(message));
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
                SELECT items_bag, items_box, data_inventory, data_point, pet, data_task, gender,
                       account_id, name, event_point, have_tennis_space_ship
                FROM player WHERE id = ? FOR UPDATE
                """)) {
            statement.setInt(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) throw unknownPlayer();
                return new PlayerRow(rows.getString("items_bag"), rows.getString("items_box"), rows.getString("data_inventory"),
                        rows.getString("data_point"), rows.getString("pet"), rows.getString("data_task"), rows.getByte("gender"),
                        rows.getInt("account_id"), rows.getString("name"), rows.getLong("event_point"), rows.getBoolean("have_tennis_space_ship"));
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

    private record PlayerRow(String bag, String box, String inventory, String points, String pet, String task, byte gender,
                             int accountId, String name, long eventPoint, boolean tennis) {
    }
}
