package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import nro.models.consts.ConstPlayer;
import nro.models.data.LocalManager;
import nro.models.player.Inventory;
import nro.models.player.NPoint;
import nro.models.player.Pet;
import nro.models.player.Player;
import nro.models.player.PlayerEvent;
import nro.models.server.Client;
import nro.models.server.ServerManager;
import nro.models.task.TaskMain;
import nro.models.task.TaskPlayer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Locale;
import java.util.Set;

public final class AdminQueries {

    private static final int ITEM_PAGE_SIZE = 50;
    private static final String ITEM_FILTER = " FROM item_template"
            + " WHERE ? = '' OR id = ? OR LOCATE(?, name) > 0 OR LOCATE(?, description) > 0";
    private static final String COSTUME_DESCRIPTION_PREFIX = "cải trang ";
    private static final Set<String> GENERIC_ITEM_NAMES = Set.of(
            "cải trang", "cải trang vip", "avatar", "avatar vip", "vật phẩm");

    private AdminQueries() {
    }

    public static JsonObject overview() throws SQLException {
        JsonObject result = new JsonObject();
        try (Connection connection = LocalManager.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM player");
             ResultSet rows = statement.executeQuery()) {
            rows.next();
            result.addProperty("characters", rows.getLong(1));
        }
        result.addProperty("online", Client.gI().getPlayers().size());
        result.addProperty("server", ServerManager.NAME);
        return result;
    }

    public static JsonObject players(String query) throws SQLException {
        String search = query == null ? "" : query.strip();
        JsonArray players = new JsonArray();
        String sql = """
                SELECT p.id, p.account_id, p.name, p.data_inventory, p.data_point, p.data_task,
                       p.pet, p.event_point, %s AS ban, a.active
                FROM player AS p LEFT JOIN account AS a ON a.id = p.account_id
                WHERE ? = '' OR p.id = ? OR p.account_id = ? OR LOCATE(?, p.name) > 0
                ORDER BY p.id DESC
                LIMIT 60
                """.formatted(AdminAccounts.characterBanExpression());
        try (Connection connection = LocalManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, search);
            Integer id = parseId(search);
            bindId(statement, 2, id);
            bindId(statement, 3, id);
            statement.setString(4, search);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    players.add(readPlayer(rows));
                }
            }
        }
        JsonObject result = new JsonObject();
        result.add("players", players);
        return result;
    }

    public static JsonObject items(String query, int requestedPage) throws SQLException {
        String search = query == null ? "" : query.strip();
        boolean numeric = search.matches("[+-]?[0-9]+");
        Integer id = numeric ? parseId(search) : null;
        JsonArray items = new JsonArray();
        long total;
        int page;
        try (Connection connection = LocalManager.getConnection()) {
            // Keep the total and page rows from the same catalog snapshot.
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try (PreparedStatement count = connection.prepareStatement("SELECT COUNT(*)" + ITEM_FILTER)) {
                bindItemFilter(count, search, numeric, id);
                try (ResultSet rows = count.executeQuery()) {
                    rows.next();
                    total = rows.getLong(1);
                }
            }
            long lastPage = Math.max(1, (total + ITEM_PAGE_SIZE - 1) / ITEM_PAGE_SIZE);
            page = (int) Math.min(lastPage, Math.max(1, requestedPage));
            if (total > 0) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT id, name, description, gender, type, icon_id, power_require"
                                + ITEM_FILTER + " ORDER BY id LIMIT ? OFFSET ?")) {
                    bindItemFilter(statement, search, numeric, id);
                    statement.setInt(5, ITEM_PAGE_SIZE);
                    statement.setLong(6, (long) (page - 1) * ITEM_PAGE_SIZE);
                    try (ResultSet rows = statement.executeQuery()) {
                        while (rows.next()) {
                            items.add(readItem(rows));
                        }
                    }
                }
            }
            connection.commit();
        }
        JsonObject result = new JsonObject();
        result.add("items", items);
        result.addProperty("total", total);
        result.addProperty("page", page);
        result.addProperty("pageSize", ITEM_PAGE_SIZE);
        return result;
    }

    private static void bindItemFilter(PreparedStatement statement, String search, boolean numeric, Integer id)
            throws SQLException {
        statement.setString(1, search);
        bindId(statement, 2, id);
        statement.setString(3, numeric ? null : search);
        statement.setString(4, numeric ? null : search);
    }

    private static JsonObject readItem(ResultSet rows) throws SQLException {
        int id = rows.getInt("id");
        String originalName = cleanText(rows.getString("name"));
        String description = cleanText(rows.getString("description"));
        int gender = rows.getInt("gender");
        ItemName displayName = itemName(id, originalName, description, gender);
        int icon = rows.getInt("icon_id");

        JsonObject item = new JsonObject();
        item.addProperty("id", id);
        item.addProperty("name", displayName.value());
        item.addProperty("nameSource", displayName.source());
        if (!originalName.isEmpty() && !originalName.equals(displayName.value())) {
            item.addProperty("originalName", originalName);
        }
        item.addProperty("description", description);
        item.addProperty("gender", gender);
        int type = rows.getInt("type");
        item.addProperty("type", type);
        item.addProperty("giftRestriction", AdminOperations.giftRestriction(id, type));
        item.addProperty("giftEffect", AdminOperations.isEffectGift(id, type));
        item.addProperty("useNote", AdminItems.useNote(id));
        item.addProperty("iconId", icon < 0 || (icon == 0 && originalName.isEmpty() && description.isEmpty())
                ? null : Integer.valueOf(icon));
        item.addProperty("powerRequire", rows.getInt("power_require"));
        JsonArray variants = AdminItems.previewVariants(id);
        item.add("variants", variants);
        item.add("options", variants.size() == 0 ? new JsonArray()
                : variants.get(0).getAsJsonObject().getAsJsonArray("options").deepCopy());
        return item;
    }

    private static ItemName itemName(int id, String name, String description, int gender) {
        if (!name.isEmpty() && !GENERIC_ITEM_NAMES.contains(name.toLowerCase(Locale.ROOT))) {
            return new ItemName(name, "template");
        }
        if (description.regionMatches(true, 0, COSTUME_DESCRIPTION_PREFIX, 0, COSTUME_DESCRIPTION_PREFIX.length())) {
            String firstClause = description.split("[,;\\r\\n]", 2)[0].strip();
            String key = firstClause.toLowerCase(Locale.ROOT);
            if (!GENERIC_ITEM_NAMES.contains(key) && !key.equals("cải trang thành")) {
                return new ItemName(firstClause, "description");
            }
        }
        if (name.isEmpty()) return new ItemName("Vật phẩm #" + id, "unresolved");
        String planet = switch (gender) {
            case ConstPlayer.TRAI_DAT -> "Trái Đất";
            case ConstPlayer.NAMEC -> "Namếc";
            case ConstPlayer.XAYDA -> "Xayda";
            default -> "";
        };
        return new ItemName(planet.isEmpty() ? name + " #" + id : name + " (" + planet + ")", "unresolved");
    }

    private static String cleanText(String value) {
        return value == null ? "" : value.strip();
    }

    private record ItemName(String value, String source) {
    }

    private static JsonObject readPlayer(ResultSet rows) throws SQLException {
        int id = rows.getInt("id");
        Player live = Client.gI().getPlayer(id);
        JsonArray inventory = parseArray(rows.getString("data_inventory"));
        JsonArray points = parseArray(rows.getString("data_point"));
        JsonArray task = parseArray(rows.getString("data_task"));
        JsonArray pet = parseArray(rows.getString("pet"));
        JsonArray petPoints = pet.size() >= 2 && pet.get(1).isJsonPrimitive()
                ? parseArray(pet.get(1).getAsString()) : new JsonArray();

        Inventory liveInventory = live == null ? null : live.inventory;
        NPoint livePoints = live == null ? null : live.nPoint;
        PlayerEvent liveEvent = live == null ? null : live.event;
        Pet livePet = live == null ? null : live.pet;
        NPoint livePetPoints = livePet == null ? null : livePet.nPoint;
        TaskPlayer liveTasks = live == null ? null : live.playerTask;
        TaskMain liveTask = liveTasks == null ? null : liveTasks.taskMain;
        Number accountId = (Number) rows.getObject("account_id");

        JsonObject player = new JsonObject();
        player.addProperty("id", id);
        player.addProperty("accountId", accountId);
        player.addProperty("name", rows.getString("name"));
        player.addProperty("online", live != null);
        player.addProperty("gold", Long.toString(liveInventory == null ? numberAt(inventory, 0) : liveInventory.gold));
        player.addProperty("gem", liveInventory == null ? numberAt(inventory, 1) : liveInventory.gem);
        player.addProperty("ruby", liveInventory == null ? numberAt(inventory, 2) : liveInventory.ruby);
        player.addProperty("power", Long.toString(livePoints == null ? numberAt(points, 1) : livePoints.power));
        player.addProperty("potential", Long.toString(livePoints == null ? numberAt(points, 2) : livePoints.tiemNang));
        player.addProperty("eventPoint", liveEvent == null ? rows.getInt("event_point") : liveEvent.getEventPoint());
        if (livePetPoints != null) {
            player.addProperty("petPower", Long.toString(livePetPoints.power));
        } else if (live == null && petPoints.size() >= 2) {
            player.addProperty("petPower", Long.toString(numberAt(petPoints, 1)));
        } else {
            player.add("petPower", JsonNull.INSTANCE);
        }
        player.addProperty("taskId", liveTask == null ? numberAt(task, 0) : liveTask.id);
        player.addProperty("taskIndex", liveTask == null ? numberAt(task, 1) : liveTask.index);
        player.addProperty("banned", rows.getBoolean("ban"));
        player.addProperty("active", rows.getBoolean("active"));
        return player;
    }

    private static Integer parseId(String search) {
        try {
            return Integer.valueOf(search);
        } catch (NumberFormatException invalidId) {
            return null;
        }
    }

    private static void bindId(PreparedStatement statement, int index, Integer id) throws SQLException {
        if (id == null) {
            statement.setNull(index, Types.INTEGER);
        } else {
            statement.setInt(index, id);
        }
    }

    private static JsonArray parseArray(String document) {
        if (document != null) {
            try {
                JsonElement value = new JsonParser().parse(document);
                if (value.isJsonArray()) {
                    return value.getAsJsonArray();
                }
            } catch (JsonParseException ignored) {
            }
        }
        return new JsonArray();
    }

    private static long numberAt(JsonArray values, int index) {
        if (index < values.size() && values.get(index).isJsonPrimitive()) {
            try {
                return Long.parseLong(values.get(index).getAsString());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }
}
