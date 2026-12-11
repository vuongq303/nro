package nro.models.managers;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import nro.models.data.LocalManager;
import nro.models.database.PlayerDAO;
import nro.models.item.Item;
import nro.models.map.service.ItemMapService;
import nro.models.player.Inventory;
import nro.models.player.Player;
import nro.models.player_system.GiftCode;
import nro.models.player_system.GiftCode.Reward;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services_func.TransactionService;

public final class GiftCodeManager {
    private static final GiftCodeManager INSTANCE = new GiftCodeManager();
    private static final String FIELDS = "id,code,count_left,datecreate,expired,detail";

    public static GiftCodeManager gI() {
        return INSTANCE;
    }

    public List<GiftCode> list() throws SQLException {
        try (Connection connection = LocalManager.getConnection();
                PreparedStatement query = connection.prepareStatement("SELECT " + FIELDS + " FROM giftcode ORDER BY id DESC");
                ResultSet rows = query.executeQuery()) {
            List<GiftCode> codes = new ArrayList<>();
            while (rows.next()) {
                codes.add(readCode(rows));
            }
            return codes;
        }
    }

    public synchronized void create(String code, int limit, long expiresAt, List<Reward> rewards) throws SQLException {
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement check = connection.prepareStatement("SELECT id FROM giftcode WHERE code = ? FOR UPDATE");
                    PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO giftcode (code,count_left,detail,datecreate,expired) VALUES (?,?,?,CURRENT_TIMESTAMP,?)")) {
                check.setString(1, code);
                try (ResultSet matches = check.executeQuery()) {
                    if (matches.next()) {
                        throw new IllegalArgumentException("Tên giftcode đã tồn tại.");
                    }
                }
                insert.setString(1, code);
                insert.setInt(2, limit);
                insert.setString(3, serializeRewards(rewards));
                insert.setTimestamp(4, new Timestamp(expiresAt));
                insert.executeUpdate();
                connection.commit();
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        }
    }

    public boolean stop(int id) throws SQLException {
        try (Connection connection = LocalManager.getConnection();
                PreparedStatement change = connection.prepareStatement(
                        "UPDATE giftcode SET count_left = ?, datecreate = datecreate WHERE id = ? AND count_left <> ?")) {
            change.setInt(1, GiftCode.STOPPED);
            change.setInt(2, id);
            change.setInt(3, GiftCode.STOPPED);
            return change.executeUpdate() == 1;
        }
    }

    public String redeem(Player player, String code) throws SQLException {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Hãy nhập giftcode.");
        }
        synchronized (Client.PLAYER_STATE_LOCK) {
            if (player.beforeDispose || player.inventory == null || player.giftCode == null
                    || TransactionService.gI().check(player)) {
                throw new IllegalArgumentException("Không thể đổi giftcode lúc này.");
            }
            List<Item> bag = player.inventory.itemsBag;
            synchronized (bag) {
                Redemption plan;
                try (Connection connection = LocalManager.getConnection()) {
                    connection.setAutoCommit(false);
                    try {
                        GiftCode gift = findAvailable(connection, code);
                        JsonArray redeemed = readRedemptions(connection, player.id);
                        if (player.giftCode.isUsedGiftCode(gift.code()) || containsCode(redeemed, gift.code())) {
                            throw new IllegalArgumentException("Nhân vật đã dùng giftcode này.");
                        }
                        plan = planRedemption(player, bag, gift);
                        redeemed.add(gift.code());
                        writeRedemption(connection, player, plan, redeemed);
                        if (gift.remaining() != GiftCode.UNLIMITED) {
                            decrement(connection, gift.id());
                        }
                        connection.commit();
                    } catch (SQLException | RuntimeException error) {
                        connection.rollback();
                        throw error;
                    }
                }
                applyToPlayer(player, bag, plan);
                player.giftCode.add(code);
                return plan.description();
            }
        }
    }

    private static GiftCode findAvailable(Connection connection, String code) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT " + FIELDS + " FROM giftcode WHERE BINARY code = BINARY ? ORDER BY id LIMIT 2 FOR UPDATE")) {
            query.setString(1, code);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("Giftcode không chính xác.");
                }
                GiftCode gift = readCode(rows);
                if (rows.next()) {
                    throw new IllegalArgumentException("Có nhiều giftcode trùng tên. Hãy báo quản trị viên.");
                }
                switch (gift.status(System.currentTimeMillis())) {
                    case "stopped" -> throw new IllegalArgumentException("Giftcode đã dừng.");
                    case "expired" -> throw new IllegalArgumentException("Giftcode đã hết hạn.");
                    case "exhausted" -> throw new IllegalArgumentException("Giftcode đã hết lượt.");
                }
                if (gift.rewards().isEmpty()) {
                    throw new IllegalArgumentException("Giftcode chưa có phần thưởng hợp lệ.");
                }
                return gift;
            }
        }
    }

    private static JsonArray readRedemptions(Connection connection, long id) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("SELECT giftcode FROM player WHERE id = ? FOR UPDATE")) {
            query.setLong(1, id);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("Không tìm thấy nhân vật.");
                }
                String value = row.getString(1);
                if (value == null || value.isBlank()) {
                    return new JsonArray();
                }
                try {
                    JsonElement history = new JsonParser().parse(value);
                    if (history.isJsonNull()) {
                        return new JsonArray();
                    }
                    return history.getAsJsonArray();
                } catch (RuntimeException error) {
                    throw new IllegalArgumentException("Dữ liệu giftcode của nhân vật không hợp lệ.");
                }
            }
        }
    }

    private static boolean containsCode(JsonArray rewards, String code) {
        for (JsonElement entry : rewards) {
            if (entry.isJsonPrimitive() && entry.getAsString().equals(code)) {
                return true;
            }
        }
        return false;
    }

    private static Redemption planRedemption(Player player, List<Item> bag, GiftCode code) {
        ItemService items = ItemService.gI();
        List<Item> planned = new ArrayList<>(bag.size());
        for (Item existing : bag) {
            planned.add(existing == null ? items.createItemNull() : items.copyItem(existing));
        }
        JsonArray wallet = new JsonParser().parse(PlayerDAO.serializeInventory(player)).getAsJsonArray();
        StringBuilder description = new StringBuilder("|0|Bạn vừa nhận được:\b");
        boolean walletChanged = false;
        for (Reward reward : code.rewards()) {
            if (reward.quantity() < 1) {
                throw new IllegalArgumentException("Số lượng phần thưởng giftcode không hợp lệ.");
            }
            ItemTemplate template = reward.id() < 0 ? null : requireItem(reward.id());
            int currency = currencyIndex(reward.id(), template);
            if (currency >= 0) {
                addCurrency(wallet, currency, reward.quantity());
                walletChanged = true;
            } else {
                addItems(planned, template, reward);
            }
            description.append("|1|x").append(reward.quantity()).append(' ')
                    .append(template == null ? currencyName(reward.id()) : template.name).append('\b');
        }
        return new Redemption(planned, wallet, walletChanged, description.toString());
    }

    private static void addItems(List<Item> bag, ItemTemplate template, Reward reward) {
        if (template == null || !supportsStoredReward(template)) {
            throw new IllegalArgumentException("Giftcode chứa vật phẩm chỉ dùng được trong hoạt động gốc.");
        }
        ItemService items = ItemService.gI();
        int stack = template.isUpToUp ? reward.quantity() : 1;
        int pieces = template.isUpToUp ? 1 : reward.quantity();
        for (int i = 0; i < pieces; i++) {
            Item item = items.createNewItem(template.id, stack);
            for (Item.ItemOption option : reward.options()) {
                item.itemOptions.add(new Item.ItemOption(option));
            }
            items.restoreMissingItemOptions(item);
            if (!InventoryService.gI().addItemList(bag, item)) {
                throw new IllegalArgumentException("Hành trang không đủ chỗ để nhận toàn bộ phần thưởng giftcode.");
            }
        }
        for (Item item : bag) {
            if (item.isNotNullItem() && item.template.id == template.id
                    && (item.quantity > 100_000_000 || item.hasOption(1, 65_536) || item.hasOption(31, 65_536))) {
                throw new IllegalArgumentException("Chỉ số tích lũy của phần thưởng vượt giới hạn.");
            }
        }
    }

    public static boolean supportsStoredReward(ItemTemplate template) {
        ItemMapService maps = ItemMapService.gI();
        int id = template.id;
        return template.type != 13 && id != 74 && id != 453 && id != 517 && id != 518
                && !maps.isBlackBall(id) && !maps.isNamecBall(id) && !maps.isNamecBallStone(id);
    }

    private static int currencyIndex(int id, ItemTemplate template) {
        if (template == null) {
            return id >= -3 && id <= -1 ? -id - 1 : -1;
        }
        return switch (template.type) {
            case 9 -> 0;
            case 10 -> 1;
            case 34 -> 2;
            default -> -1;
        };
    }

    private static String currencyName(int id) {
        return switch (id) {
            case -1 -> "vàng";
            case -2 -> "ngọc xanh";
            case -3 -> "hồng ngọc";
            default -> "vật phẩm";
        };
    }

    private static void addCurrency(JsonArray wallet, int index, int quantity) {
        long limit = index == 0 ? Inventory.LIMIT_GOLD : Integer.MAX_VALUE;
        long previous = wallet.get(index).getAsLong();
        if (previous < 0 || quantity > limit - previous) {
            throw new IllegalArgumentException("Số dư sau khi nhận giftcode vượt giới hạn.");
        }
        wallet.set(index, new com.google.gson.JsonPrimitive(previous + quantity));
    }

    private static void writeRedemption(Connection connection, Player player, Redemption redemption, JsonArray used)
            throws SQLException {
        String sql = redemption.walletChanged()
                ? "UPDATE player SET items_bag = ?, giftcode = ?, data_inventory = ? WHERE id = ?"
                : "UPDATE player SET items_bag = ?, giftcode = ? WHERE id = ?";
        try (PreparedStatement change = connection.prepareStatement(sql)) {
            change.setString(1, PlayerDAO.serializeItemSlots(redemption.bag()));
            change.setString(2, used.toString());
            int index = 3;
            if (redemption.walletChanged()) {
                change.setString(index++, redemption.wallet().toString());
            }
            change.setLong(index, player.id);
            change.executeUpdate();
        }
    }

    private static void decrement(Connection connection, int id) throws SQLException {
        try (PreparedStatement change = connection.prepareStatement(
                "UPDATE giftcode SET count_left = count_left - 1, datecreate = datecreate WHERE id = ? AND count_left > 0")) {
            change.setInt(1, id);
            if (change.executeUpdate() != 1) {
                throw new SQLException("Giftcode was unavailable during redemption");
            }
        }
    }

    private static void applyToPlayer(Player player, List<Item> bag, Redemption plan) {
        for (int index = 0; index < bag.size(); index++) {
            Item before = bag.get(index);
            Item after = plan.bag().get(index);
            if (PlayerDAO.serializeItemSlot(before).equals(PlayerDAO.serializeItemSlot(after))) {
                continue;
            }
            if (before != null && before.isNotNullItem() && before.template == after.template) {
                before.quantity = after.quantity;
                if (before.options == before.itemOptions) {
                    before.options = after.itemOptions;
                }
                before.itemOptions = after.itemOptions;
                before.info = before.getInfo();
            } else {
                bag.set(index, after);
            }
        }
        if (plan.walletChanged()) {
            player.inventory.gold = plan.wallet().get(0).getAsLong();
            player.inventory.gem = plan.wallet().get(1).getAsInt();
            player.inventory.ruby = plan.wallet().get(2).getAsInt();
        }
    }

    public static ItemTemplate requireItem(int id) {
        if (id < 0 || id >= Manager.ITEM_TEMPLATES.size() || Manager.ITEM_TEMPLATES.get(id).id != id) {
            throw new IllegalArgumentException("Mã vật phẩm giftcode không hợp lệ.");
        }
        return Manager.ITEM_TEMPLATES.get(id);
    }

    private static GiftCode readCode(ResultSet row) throws SQLException {
        List<Reward> rewards = new ArrayList<>();
        try {
            for (JsonElement value : new JsonParser().parse(row.getString("detail")).getAsJsonArray()) {
                JsonObject detail = value.getAsJsonObject();
                List<Item.ItemOption> options = new ArrayList<>();
                if (detail.has("options")) {
                    for (JsonElement item : detail.getAsJsonArray("options")) {
                        JsonObject option = item.getAsJsonObject();
                        int id = Integer.parseInt(option.get("id").getAsString());
                        if (id < 0 || id >= Manager.ITEM_OPTION_TEMPLATES.size()
                                || Manager.ITEM_OPTION_TEMPLATES.get(id).id != id) {
                            throw new IllegalArgumentException("Unknown giftcode option");
                        }
                        options.add(new Item.ItemOption(id, Integer.parseInt(option.get("param").getAsString())));
                    }
                }
                rewards.add(new Reward(Integer.parseInt(detail.get("id").getAsString()),
                        Integer.parseInt(detail.get("quantity").getAsString()), options));
            }
        } catch (RuntimeException malformed) {
            rewards.clear();
        }
        return new GiftCode(row.getInt("id"), row.getString("code"), row.getInt("count_left"),
                row.getTimestamp("datecreate").getTime(), row.getTimestamp("expired").getTime(), List.copyOf(rewards));
    }

    private static String serializeRewards(List<Reward> rewards) {
        JsonArray array = new JsonArray();
        for (Reward reward : rewards) {
            JsonObject value = new JsonObject();
            value.addProperty("id", reward.id());
            value.addProperty("quantity", reward.quantity());
            JsonArray options = new JsonArray();
            for (Item.ItemOption option : reward.options()) {
                JsonObject encoded = new JsonObject();
                encoded.addProperty("id", option.optionTemplate.id);
                encoded.addProperty("param", option.param);
                options.add(encoded);
            }
            value.add("options", options);
            array.add(value);
        }
        return array.toString();
    }

    private record Redemption(List<Item> bag, JsonArray wallet, boolean walletChanged, String description) {}
}
