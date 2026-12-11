package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import nro.models.data.LocalManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Locale;
import java.util.Set;

final class AdminAudit {
    private static final int PAGE_SIZE = 30;
    private static final String DELETE_ACTION = "inventory.delete";
    private static final ThreadLocal<String> OPERATOR = new ThreadLocal<>();
    private static final String COLUMNS = "id, created_at, actor, event_action, player_id, account_id, "
            + "character_name, reason, before_json, after_json, restored_by";
    private static volatile boolean storageReady;

    private AdminAudit() {}

    static void operator(String label) {
        if (label != null) {
            String sanitized = label.replaceAll("\\p{Cntrl}", "").strip();
            int length = Math.min(80, sanitized.codePointCount(0, sanitized.length()));
            if (length > 0) {
                OPERATOR.set(sanitized.substring(0, sanitized.offsetByCodePoints(0, length)));
                return;
            }
        }
        clearOperator();
    }

    static void clearOperator() {
        OPERATOR.remove();
    }

    static void ensureStorage() throws SQLException {
        if (storageReady) {
            return;
        }
        synchronized (AdminAudit.class) {
            if (storageReady) {
                return;
            }
            try (Connection connection = LocalManager.getConnection(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS nro_admin_audit (
                            id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                            created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                            actor VARCHAR(80) NOT NULL,
                            event_action VARCHAR(80) NOT NULL,
                            player_id INT NULL,
                            account_id INT NULL,
                            character_name VARCHAR(100) NULL,
                            reason TEXT NOT NULL,
                            before_json MEDIUMTEXT NULL,
                            after_json MEDIUMTEXT NULL,
                            restored_by BIGINT NULL,
                            INDEX (player_id, id),
                            INDEX (account_id, id)
                        ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                        """);
            }
            storageReady = true;
        }
    }

    static long record(Connection connection, String action, Integer playerId, Integer accountId, String character,
                       String reason, JsonElement before, JsonElement after) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO nro_admin_audit
                (actor, event_action, player_id, account_id, character_name, reason, before_json, after_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            String actor = OPERATOR.get();
            insert.setString(1, actor == null ? "Web cục bộ" : actor);
            insert.setString(2, action);
            integer(insert, 3, playerId);
            integer(insert, 4, accountId);
            insert.setString(5, character);
            insert.setString(6, reason == null ? "" : reason);
            insert.setString(7, before == null ? null : before.toString());
            insert.setString(8, after == null ? null : after.toString());
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("Missing admin audit ID");
        }
    }

    static long record(String action, Integer playerId, Integer accountId, String character, String reason,
                       JsonElement before, JsonElement after) throws SQLException {
        ensureStorage();
        try (Connection connection = LocalManager.getConnection()) {
            return record(connection, action, playerId, accountId, character, reason, before, after);
        }
    }

    static JsonObject history(String query, int page) throws SQLException {
        ensureStorage();
        String term = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (term.length() > 100) {
            throw new IllegalArgumentException("Từ khóa quá dài.");
        }
        String filter = term.isEmpty() ? "" : " WHERE LOCATE(?, LOWER(CONCAT_WS(' ', id, created_at, actor, event_action, "
                + "player_id, account_id, character_name, reason, before_json, after_json))) > 0";
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                long total;
                try (PreparedStatement count = connection.prepareStatement("SELECT COUNT(*) FROM nro_admin_audit" + filter)) {
                    if (!term.isEmpty()) count.setString(1, term);
                    try (ResultSet row = count.executeQuery()) {
                        row.next();
                        total = row.getLong(1);
                    }
                }
                long pageCount = Math.max(1L, (total + PAGE_SIZE - 1) / PAGE_SIZE);
                int selectedPage = (int) Math.min(pageCount, Math.max(1, page));
                JsonArray entries;
                try (PreparedStatement search = connection.prepareStatement(
                        "SELECT " + COLUMNS + " FROM nro_admin_audit" + filter + " ORDER BY id DESC LIMIT ? OFFSET ?")) {
                    int position = 1;
                    if (!term.isEmpty()) search.setString(position++, term);
                    search.setInt(position++, PAGE_SIZE);
                    search.setLong(position, (long) (selectedPage - 1) * PAGE_SIZE);
                    entries = entries(search);
                }
                connection.commit();
                JsonObject result = new JsonObject();
                result.add("entries", entries);
                result.addProperty("page", selectedPage);
                result.addProperty("pageCount", pageCount);
                result.addProperty("pageSize", PAGE_SIZE);
                result.addProperty("total", total);
                return result;
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        }
    }

    static JsonArray accountHistory(Connection connection, int accountId) throws SQLException {
        try (PreparedStatement search = connection.prepareStatement("SELECT " + COLUMNS
                + " FROM nro_admin_audit WHERE account_id = ? ORDER BY id DESC LIMIT 40")) {
            search.setInt(1, accountId);
            return entries(search);
        }
    }

    static JsonObject undo(JsonObject input) throws SQLException {
        if (input.keySet().stream().anyMatch(key -> !Set.of("id", "confirmDisconnect").contains(key))) {
            throw new IllegalArgumentException("Yêu cầu khôi phục không hợp lệ.");
        }
        String value = AdminOperations.string(input, "id", 19);
        long id;
        try {
            id = Long.parseLong(value);
            if (id < 1 || !value.matches("[0-9]+")) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Mã lịch sử không hợp lệ.");
        }
        boolean confirm = AdminInventory.confirmDisconnect(input);
        ensureStorage();
        return AdminInventory.restore(id, confirm);
    }

    static Deletion deletion(Connection connection, long id, boolean lock) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT event_action, player_id, account_id, before_json, restored_by FROM nro_admin_audit WHERE id = ?"
                        + (lock ? " FOR UPDATE" : ""))) {
            query.setLong(1, id);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next() || !DELETE_ACTION.equals(row.getString("event_action"))) {
                    throw new IllegalArgumentException("Lịch sử này không phải thao tác xóa vật phẩm.");
                }
                if (row.getObject("restored_by") != null) {
                    throw new AdminInventory.Conflict("Vật phẩm này đã được khôi phục.");
                }
                return new Deletion(id, row.getInt("player_id"), row.getInt("account_id"),
                        parse(row.getString("before_json")).getAsJsonObject());
            }
        }
    }

    static void markRestored(Connection connection, long id, long restoredBy) throws SQLException {
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE nro_admin_audit SET restored_by = ? WHERE id = ? AND restored_by IS NULL")) {
            update.setLong(1, restoredBy);
            update.setLong(2, id);
            if (update.executeUpdate() != 1) {
                throw new AdminInventory.Conflict("Vật phẩm này đã được khôi phục.");
            }
        }
    }

    private static JsonArray entries(PreparedStatement search) throws SQLException {
        try (ResultSet rows = search.executeQuery()) {
            JsonArray entries = new JsonArray();
            while (rows.next()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("id", Long.toString(rows.getLong("id")));
                entry.addProperty("time", rows.getTimestamp("created_at").toInstant().toString());
                entry.addProperty("actor", rows.getString("actor"));
                String action = rows.getString("event_action");
                entry.addProperty("action", action);
                Number playerId = (Number) rows.getObject("player_id");
                Number accountId = (Number) rows.getObject("account_id");
                if (playerId != null) entry.addProperty("playerId", playerId);
                if (accountId != null) entry.addProperty("accountId", accountId);
                if (rows.getString("character_name") != null) entry.addProperty("character", rows.getString("character_name"));
                entry.addProperty("reason", rows.getString("reason"));
                JsonElement before = parse(rows.getString("before_json"));
                if (DELETE_ACTION.equals(action) && before.isJsonObject()) {
                    before.getAsJsonObject().remove("serialized");
                }
                entry.add("before", before);
                entry.add("after", parse(rows.getString("after_json")));
                long restoredBy = rows.getLong("restored_by");
                entry.addProperty("canRestore", DELETE_ACTION.equals(action) && restoredBy == 0);
                if (restoredBy != 0) entry.addProperty("restoredBy", Long.toString(restoredBy));
                entries.add(entry);
            }
            return entries;
        }
    }

    private static JsonElement parse(String value) {
        return value == null ? JsonNull.INSTANCE : new JsonParser().parse(value);
    }

    private static void integer(PreparedStatement statement, int index, Integer number) throws SQLException {
        if (number == null) statement.setNull(index, Types.INTEGER);
        else statement.setInt(index, number);
    }

    record Deletion(long id, int playerId, int accountId, JsonObject slot) {}
}
