package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import nro.models.data.LocalManager;
import nro.models.interfaces.ISession;
import nro.models.network.MySession;
import nro.models.network.SessionManager;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.utils.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class AdminAccounts {
    private static final String ACCOUNT_COLUMNS =
            "a.id, a.username, a.is_admin, a.active, a.ban, a.last_time_login, a.last_time_logout";
    private static final Set<String> ACTIONS = Set.of("kick", "ban", "unban", "setAdmin", "setActive");
    private static volatile Storage storage = Storage.UNKNOWN;

    private AdminAccounts() {}

    public static synchronized void initialize() {
        if (storage == Storage.READY) return;
        boolean missingTable = false;
        try (Connection connection = LocalManager.getConnection(); Statement statement = connection.createStatement()) {
            try (ResultSet ignored = statement.executeQuery("""
                    SELECT account_id, until_ms, reason FROM nro_admin_account_restriction LIMIT 0
                    """)) {
                storage = Storage.READY;
                return;
            } catch (SQLException missing) {
                if (!"42S02".equals(missing.getSQLState())) throw missing;
                missingTable = true;
            }
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS nro_admin_account_restriction (
                        account_id INT NOT NULL PRIMARY KEY,
                        until_ms BIGINT NULL,
                        reason VARCHAR(240) NOT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
            storage = Storage.READY;
        } catch (SQLException error) {
            storage = missingTable ? Storage.UNAVAILABLE : Storage.FAILED;
            Logger.error("Admin web: không thể mở kho dữ liệu khóa tài khoản có thời hạn ("
                    + error.getSQLState() + ").\n");
        }
    }

    private static boolean restrictionsAvailable() {
        if (storage == Storage.UNKNOWN) initialize();
        return storage == Storage.READY;
    }

    public static boolean isTimedBanned(int accountId) throws SQLException {
        if (!restrictionsAvailable()) {
            if (storage == Storage.FAILED) throw new SQLException("Không thể kiểm tra khóa tài khoản.");
            return false;
        }
        try (Connection connection = LocalManager.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT 1 FROM nro_admin_account_restriction WHERE account_id = ? AND until_ms > ?
                     """)) {
            statement.setInt(1, accountId);
            statement.setLong(2, System.currentTimeMillis());
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    static String characterBanExpression() {
        return restrictionsAvailable() ? """
                (a.ban OR EXISTS (SELECT 1 FROM nro_admin_account_restriction r
                   WHERE r.account_id = a.id AND r.until_ms > UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3)) * 1000))
                """ : "a.ban";
    }

    static JsonObject search(String query) throws SQLException {
        String value = query == null ? "" : query.strip();
        synchronized (Client.PLAYER_STATE_LOCK) {
            boolean restrictions = restrictionsAvailable();
            try (Connection connection = LocalManager.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT " + ACCOUNT_COLUMNS + restrictionFields(restrictions) + ", p.id AS player_id, p.name "
                                 + "FROM (SELECT id, username, is_admin, active, ban, last_time_login, last_time_logout "
                                 + "FROM account WHERE ? = '' OR id = ? OR LOCATE(?, username) > 0 "
                                 + "ORDER BY id DESC LIMIT 60) a " + restrictionJoin(restrictions)
                                 + "LEFT JOIN player p ON p.account_id = a.id ORDER BY a.id DESC, p.id")) {
                statement.setString(1, value);
                try {
                    statement.setInt(2, Integer.parseInt(value));
                } catch (NumberFormatException error) {
                    statement.setNull(2, Types.INTEGER);
                }
                statement.setString(3, value);
                Map<Integer, JsonObject> accounts = new LinkedHashMap<>();
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        int id = rows.getInt("id");
                        JsonObject account = accounts.get(id);
                        if (account == null) {
                            account = describe(readState(rows), activeSession(id) != null);
                            accounts.put(id, account);
                        }
                        int playerId = rows.getInt("player_id");
                        if (!rows.wasNull()) addCharacter(account, playerId, rows.getString("name"));
                    }
                }
                JsonArray results = new JsonArray();
                accounts.values().forEach(results::add);
                JsonObject output = new JsonObject();
                output.add("accounts", results);
                return output;
            }
        }
    }

    static JsonObject view(int accountId) throws SQLException {
        boolean history = ensureHistory(false);
        synchronized (Client.PLAYER_STATE_LOCK) {
            try (Connection connection = LocalManager.getConnection()) {
                return detail(connection, accountId, history);
            }
        }
    }

    static JsonObject update(int accountId, JsonObject input) throws SQLException {
        Request request = parse(input);
        boolean restrictions = restrictionsAvailable();
        if (("ban".equals(request.action()) || "unban".equals(request.action())) && !restrictions) {
            throw new IllegalStateException("Máy chủ chưa mở được kho dữ liệu khóa tài khoản.");
        }
        ensureHistory(true);
        synchronized (Client.PLAYER_STATE_LOCK) {
            boolean changed;
            try (Connection connection = LocalManager.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    State before = read(connection, accountId, restrictions, true);
                    State after = apply(connection, before, request, restrictions);
                    changed = !before.equals(after) || "kick".equals(request.action());
                    if (changed) {
                        boolean online = activeSession(accountId) != null;
                        AdminAudit.record(connection, "account." + request.action(), null, accountId, null,
                                request.reason(), describe(before, online),
                                describe(after, online && "unban".equals(request.action())));
                    }
                    connection.commit();
                } catch (SQLException | RuntimeException failure) {
                    connection.rollback();
                    throw failure;
                }
            }
            boolean disconnected = changed && !"unban".equals(request.action()) && disconnect(accountId);
            try (Connection connection = LocalManager.getConnection()) {
                JsonObject result = detail(connection, accountId, true);
                result.addProperty("changed", changed);
                result.addProperty("disconnected", disconnected);
                result.addProperty("message", !changed ? "Tài khoản không thay đổi." : disconnected
                        ? "Đã lưu thay đổi và ngắt phiên hiện tại." : "Đã lưu thay đổi tài khoản.");
                return result;
            }
        }
    }

    static int legacyBanPlayer(int playerId, boolean ban) throws SQLException {
        boolean restrictions = restrictionsAvailable();
        boolean history = ensureHistory(false);
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int accountId;
                String name;
                try (PreparedStatement statement = connection.prepareStatement("""
                        SELECT account_id, name FROM player WHERE id = ? FOR UPDATE
                        """)) {
                    statement.setInt(1, playerId);
                    try (ResultSet row = statement.executeQuery()) {
                        if (!row.next()) throw new IllegalArgumentException("Không tìm thấy tài khoản của nhân vật.");
                        name = row.getString("name");
                        accountId = row.getInt("account_id");
                        if (row.wasNull()) throw new IllegalArgumentException("Không tìm thấy tài khoản của nhân vật.");
                    }
                }
                State before = read(connection, accountId, restrictions, true);
                Request request = new Request(ban ? "ban" : "unban", null, null,
                        ban ? "Khóa từ trang nhân vật" : "Mở khóa từ trang nhân vật");
                State after = apply(connection, before, request, restrictions);
                if (history && !before.equals(after)) {
                    AdminAudit.record(connection, "account." + request.action(), playerId, accountId,
                            name, request.reason(), describe(before, false), describe(after, false));
                }
                connection.commit();
                return accountId;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    static boolean disconnect(int accountId) {
        boolean disconnected = false;
        Player live = Client.gI().getPlayerByUser(accountId);
        if (live != null && live.getSession() != null) {
            Client.gI().kickSession(live.getSession());
            disconnected = true;
        }
        for (ISession session : SessionManager.gI().getSessions()) {
            if (session instanceof MySession login && login.isConnected() && login.userId == accountId) {
                Client.gI().kickSession(login);
                disconnected = true;
            }
        }
        return disconnected;
    }

    private static MySession activeSession(int accountId) {
        Player live = Client.gI().getPlayerByUser(accountId);
        if (live != null && live.getSession() != null && live.getSession().isConnected()) return live.getSession();
        for (ISession session : SessionManager.gI().getSessions()) {
            if (session instanceof MySession login && login.isConnected() && login.userId == accountId) return login;
        }
        return null;
    }

    private static boolean ensureHistory(boolean required) throws SQLException {
        try {
            AdminAudit.ensureStorage();
            return true;
        } catch (SQLException error) {
            if (required) throw error;
            return false;
        }
    }

    private static Request parse(JsonObject input) {
        String action = AdminOperations.string(input, "action", 14);
        if (!ACTIONS.contains(action)) throw new IllegalArgumentException("Thao tác tài khoản không hợp lệ.");
        Set<String> allowed = switch (action) {
            case "ban" -> Set.of("action", "durationMinutes", "reason");
            case "setAdmin" -> Set.of("action", "isAdmin", "reason");
            case "setActive" -> Set.of("action", "active", "reason");
            default -> Set.of("action", "reason");
        };
        if (!allowed.containsAll(input.keySet())) throw new IllegalArgumentException("Dữ liệu tài khoản không hợp lệ.");
        String reason = input.has("reason") ? AdminOperations.string(input, "reason", 240).strip() : "";
        if ("ban".equals(action) && reason.isBlank()) {
            throw new IllegalArgumentException("Hãy nhập lý do khóa tài khoản.");
        }
        Integer minutes = input.has("durationMinutes")
                ? AdminOperations.integer(input, "durationMinutes", Integer.MAX_VALUE) : null;
        if (minutes != null && minutes < 1) {
            throw new IllegalArgumentException("Thời hạn khóa phải từ 1 phút.");
        }
        Boolean flag = switch (action) {
            case "setAdmin" -> booleanValue(input, "isAdmin");
            case "setActive" -> booleanValue(input, "active");
            default -> null;
        };
        Long until = minutes == null ? null : System.currentTimeMillis() + minutes.longValue() * 60_000;
        return new Request(action, flag, until, reason);
    }

    private static boolean booleanValue(JsonObject input, String key) {
        if (!input.has(key) || !input.get(key).isJsonPrimitive() || !input.getAsJsonPrimitive(key).isBoolean()) {
            throw new IllegalArgumentException("Hãy chọn trạng thái tài khoản.");
        }
        return input.get(key).getAsBoolean();
    }

    private static State apply(Connection connection, State before, Request request, boolean restrictions)
            throws SQLException {
        int accountId = before.id();
        switch (request.action()) {
            case "kick" -> {
                if (activeSession(accountId) == null) throw new IllegalArgumentException("Tài khoản không online.");
                return before;
            }
            case "setAdmin" -> {
                if (request.flag() != before.admin()) setFlag(connection, accountId, "is_admin", request.flag());
            }
            case "setActive" -> {
                if (request.flag() != before.active()) setFlag(connection, accountId, "active", request.flag());
            }
            case "ban" -> {
                setFlag(connection, accountId, "ban", request.until() == null);
                if (restrictions) saveRestriction(connection, accountId, request.until(), request.reason());
            }
            case "unban" -> {
                if (before.permanent()) setFlag(connection, accountId, "ban", false);
                if (restrictions) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM nro_admin_account_restriction WHERE account_id = ?")) {
                        statement.setInt(1, accountId);
                        statement.executeUpdate();
                    }
                }
            }
        }
        return read(connection, accountId, restrictions, false);
    }

    private static void setFlag(Connection connection, int accountId, String column, boolean enabled)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("UPDATE account SET " + column + " = ? WHERE id = ?")) {
            statement.setBoolean(1, enabled);
            statement.setInt(2, accountId);
            statement.executeUpdate();
        }
    }

    private static void saveRestriction(Connection connection, int accountId, Long until, String reason)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO nro_admin_account_restriction (account_id, until_ms, reason)
                VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE until_ms = ?, reason = ?
                """)) {
            statement.setInt(1, accountId);
            if (until == null) statement.setNull(2, Types.BIGINT);
            else statement.setLong(2, until);
            statement.setString(3, reason);
            if (until == null) statement.setNull(4, Types.BIGINT);
            else statement.setLong(4, until);
            statement.setString(5, reason);
            statement.executeUpdate();
        }
    }

    private static String restrictionFields(boolean restrictions) {
        return restrictions ? ", r.until_ms, r.reason" : ", NULL AS until_ms, NULL AS reason";
    }

    private static String restrictionJoin(boolean restrictions) {
        return restrictions ? "LEFT JOIN nro_admin_account_restriction r ON r.account_id = a.id " : "";
    }

    private static State read(Connection connection, int id, boolean restrictions, boolean lock) throws SQLException {
        String sql = "SELECT " + ACCOUNT_COLUMNS + restrictionFields(restrictions) + " FROM account a "
                + restrictionJoin(restrictions) + "WHERE a.id = ?" + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) throw new IllegalArgumentException("Không tìm thấy tài khoản.");
                return readState(row);
            }
        }
    }

    private static State readState(ResultSet row) throws SQLException {
        long until = row.getLong("until_ms");
        Long untilMillis = row.wasNull() ? null : until;
        return new State(row.getInt("id"), row.getString("username"), row.getBoolean("is_admin"),
                row.getBoolean("active"), row.getBoolean("ban"), untilMillis, row.getString("reason"),
                row.getTimestamp("last_time_login"), row.getTimestamp("last_time_logout"));
    }

    private static JsonObject detail(Connection connection, int id, boolean history) throws SQLException {
        JsonObject detail = describe(read(connection, id, restrictionsAvailable(), false), activeSession(id) != null);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, name FROM player WHERE account_id = ? ORDER BY id")) {
            statement.setInt(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) addCharacter(detail, rows.getInt("id"), rows.getString("name"));
            }
        }
        JsonArray events = new JsonArray();
        if (history) {
            for (JsonElement element : AdminAudit.accountHistory(connection, id)) {
                JsonObject entry = element.getAsJsonObject();
                if (!entry.get("action").getAsString().startsWith("account.")) continue;
                JsonObject item = new JsonObject();
                item.add("action", entry.get("action"));
                item.add("reason", entry.get("reason"));
                item.add("at", entry.get("time"));
                JsonElement after = entry.get("after");
                item.add("until", after != null && after.isJsonObject() && after.getAsJsonObject().has("banUntil")
                        ? after.getAsJsonObject().get("banUntil") : JsonNull.INSTANCE);
                events.add(item);
            }
        }
        detail.add("history", events);
        detail.addProperty("historyAvailable", history);
        detail.addProperty("timedBansAvailable", restrictionsAvailable());
        return detail;
    }

    private static JsonObject describe(State state, boolean online) {
        boolean timed = state.until() != null && state.until() > System.currentTimeMillis();
        boolean banned = state.permanent() || timed;
        JsonObject account = new JsonObject();
        account.addProperty("id", state.id());
        account.addProperty("username", state.username());
        account.addProperty("isAdmin", state.admin());
        account.addProperty("active", state.active());
        account.addProperty("banned", banned);
        account.addProperty("banUntil", timed && !state.permanent()
                ? Instant.ofEpochMilli(state.until()).toString() : null);
        account.addProperty("banReason", banned ? state.reason() : null);
        account.addProperty("lastLogin", instant(state.lastLogin()));
        account.addProperty("lastLogout", instant(state.lastLogout()));
        account.addProperty("online", online);
        account.add("characters", new JsonArray());
        return account;
    }

    private static String instant(Timestamp time) {
        return time == null ? null : time.toInstant().toString();
    }

    private static void addCharacter(JsonObject account, int id, String name) {
        JsonObject character = new JsonObject();
        character.addProperty("id", id);
        character.addProperty("name", name);
        account.getAsJsonArray("characters").add(character);
    }

    private enum Storage { UNKNOWN, READY, UNAVAILABLE, FAILED }

    private record Request(String action, Boolean flag, Long until, String reason) {}

    private record State(int id, String username, boolean admin, boolean active, boolean permanent, Long until,
                         String reason, Timestamp lastLogin, Timestamp lastLogout) {}
}
