package nro.models.admin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import nro.models.data.DataGame;
import nro.models.data.LocalManager;
import nro.models.utils.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

public final class AdminBalanceStore {

    private static final String VERSIONS = "catalog_versions";
    private static volatile boolean ready;

    private AdminBalanceStore() {}

    public static void initialize() {
        try {
            Map<Integer, JsonObject> versions = load(VERSIONS);
            synchronized (DataGame.CATALOG_LOCK) {
                publishVersion("item", storedVersion(versions.get(Catalog.ITEM.key), Catalog.ITEM.initialVersion));
                publishVersion("skill", storedVersion(versions.get(Catalog.SKILL.key), Catalog.SKILL.initialVersion));
            }
        } catch (SQLException | RuntimeException failure) {
            Logger.logException(AdminBalanceStore.class, failure, "Lỗi tải phiên bản danh mục game");
        }
        try {
            AdminSkillBalance.initialize();
        } catch (SQLException | RuntimeException failure) {
            Logger.logException(AdminBalanceStore.class, failure, "Lỗi tải cấu hình kỹ năng");
        }
        try {
            AdminItemBalance.initialize();
        } catch (SQLException | RuntimeException failure) {
            Logger.logException(AdminBalanceStore.class, failure, "Lỗi tải cấu hình vật phẩm");
        }
        try {
            AdminBossBalance.initialize();
        } catch (SQLException | RuntimeException failure) {
            Logger.logException(AdminBalanceStore.class, failure, "Lỗi tải cấu hình boss");
        }
    }

    private static int storedVersion(JsonObject stored, int initial) {
        int version = stored == null || !stored.has("value") ? initial : stored.get("value").getAsInt();
        return version > 0 && version <= 255 ? version : initial;
    }

    static void ensureStorage() throws SQLException {
        if (ready) return;
        synchronized (AdminBalanceStore.class) {
            if (ready) return;
            try (Connection connection = LocalManager.getConnection(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS nro_admin_balance (
                            domain VARCHAR(24) CHARACTER SET ascii NOT NULL,
                            template_id INT NOT NULL,
                            value_json MEDIUMTEXT NOT NULL,
                            PRIMARY KEY (domain, template_id)
                        ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                        """);
            }
            ready = true;
        }
    }

    static Map<Integer, JsonObject> load(String domain) throws SQLException {
        ensureStorage();
        try (Connection connection = LocalManager.getConnection();
             PreparedStatement query = connection.prepareStatement(
                     "SELECT template_id, value_json FROM nro_admin_balance WHERE domain = ?")) {
            query.setString(1, domain);
            Map<Integer, JsonObject> values = new HashMap<>();
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    int id = rows.getInt(1);
                    try {
                        values.put(id, new JsonParser().parse(rows.getString(2)).getAsJsonObject());
                    } catch (RuntimeException invalid) {
                        Logger.logException(AdminBalanceStore.class, invalid, "Cấu hình game lỗi " + domain + " #" + id);
                    }
                }
            }
            return values;
        }
    }

    static int save(String domain, int id, JsonObject value, JsonElement before, JsonElement after, String reason)
            throws SQLException {
        ensureStorage();
        AdminAudit.ensureStorage();
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                write(connection, domain, id, value);
                int version = "boss".equals(domain) ? 0 : nextVersion(connection, domain);
                AdminAudit.record(connection, "balance." + domain + ".update", null, null, null, reason, before, after);
                connection.commit();
                return version;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    static void write(Connection connection, String domain, int id, JsonObject value) throws SQLException {
        if (value == null) {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM nro_admin_balance WHERE domain = ? AND template_id = ?")) {
                delete.setString(1, domain);
                delete.setInt(2, id);
                delete.executeUpdate();
            }
            return;
        }
        try (PreparedStatement upsert = connection.prepareStatement("""
                INSERT INTO nro_admin_balance (domain, template_id, value_json) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE value_json = ?
                """)) {
            String json = value.toString();
            upsert.setString(1, domain);
            upsert.setInt(2, id);
            upsert.setString(3, json);
            upsert.setString(4, json);
            upsert.executeUpdate();
        }
    }

    static int nextVersion(Connection connection, String domain) throws SQLException {
        Catalog catalog = switch (domain) {
            case "item" -> Catalog.ITEM;
            case "skill" -> Catalog.SKILL;
            default -> throw new IllegalArgumentException("Danh mục game không hợp lệ.");
        };
        JsonObject initial = new JsonObject();
        initial.addProperty("value", catalog.initialVersion);
        try (PreparedStatement seed = connection.prepareStatement("""
                INSERT INTO nro_admin_balance (domain, template_id, value_json) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE template_id = template_id
                """)) {
            seed.setString(1, VERSIONS);
            seed.setInt(2, catalog.key);
            seed.setString(3, initial.toString());
            seed.executeUpdate();
        }
        int next;
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT value_json FROM nro_admin_balance WHERE domain = ? AND template_id = ? FOR UPDATE")) {
            query.setString(1, VERSIONS);
            query.setInt(2, catalog.key);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) throw new SQLException("Missing game catalog version");
                var value = new JsonParser().parse(row.getString(1)).getAsJsonObject();
                next = storedVersion(value, catalog.initialVersion) % 255 + 1;
            }
        }
        JsonObject version = new JsonObject();
        version.addProperty("value", next);
        write(connection, VERSIONS, catalog.key, version);
        return next;
    }

    static void publishVersion(String domain, int version) {
        switch (domain) {
            case "item" -> DataGame.vsItem = (byte) version;
            case "skill" -> DataGame.vsSkill = (byte) version;
            default -> throw new IllegalArgumentException("Danh mục game không hợp lệ.");
        }
    }

    private enum Catalog {
        ITEM(0, 11), SKILL(1, 1);

        final int key;
        final int initialVersion;

        Catalog(int key, int initialVersion) {
            this.key = key;
            this.initialVersion = initialVersion;
        }
    }
}
