package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import nro.models.consts.ConstPlayer;
import nro.models.data.LocalManager;
import nro.models.database.MrBlue;
import nro.models.database.PlayerDAO;
import nro.models.player.Pet;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.services.Service;
import nro.models.utils.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;

final class AdminDisciple {

    private AdminDisciple() {
    }

    static JsonObject view(int playerId) throws SQLException {
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player online = livePlayer(playerId);
            try (Connection connection = LocalManager.getConnection()) {
                JsonArray encoded = readPet(connection, playerId, false, online);
                return describe(encoded, online == null ? null : online.pet);
            }
        }
    }

    static JsonObject update(int playerId, JsonObject input) throws SQLException {
        if (input.size() == 0 || !Set.of("stats", "skills").containsAll(input.keySet())
                || (input.has("stats") && !input.get("stats").isJsonObject())
                || (input.has("skills") && !input.get("skills").isJsonArray())) {
            throw new IllegalArgumentException("Chỉ nhận dữ liệu chỉ số hoặc kỹ năng đệ tử.");
        }
        JsonObject stats = input.has("stats") ? input.getAsJsonObject("stats") : null;
        JsonArray skills = input.has("skills") ? input.getAsJsonArray("skills") : new JsonArray();
        if (skills.size() > 5 || ((stats == null || stats.size() == 0) && skills.size() == 0)) {
            throw new IllegalArgumentException("Hãy chọn chỉ số hoặc tối đa 5 ô kỹ năng đệ tử.");
        }
        AdminAudit.ensureStorage();

        synchronized (Client.PLAYER_STATE_LOCK) {
            Player online = livePlayer(playerId);
            Attempt attempt = edit(playerId, online, stats, skills);
            String disconnected = attempt.skillEdit().disconnectReason();
            if (disconnected != null) {
                // Logging out saves the old live state. The first transaction has released its row lock.
                Client.gI().kickSession(online.getSession());
                attempt = edit(playerId, null, stats, skills);
                online = null;
            }

            Pet pet = online == null ? null : online.pet;
            if (pet != null && attempt.changed()) {
                attempt.skillEdit().apply(pet);
                if (attempt.statEdit() != null) {
                    attempt.statEdit().apply();
                }
                boolean fusedStats = attempt.statEdit() != null && online.fusion.typeFusion != ConstPlayer.NON_FUSION;
                if (fusedStats) {
                    Service.gI().point(online);
                }
                Service.gI().showInfoPet(online, attempt.statEdit() != null && !fusedStats);
                if (attempt.statEdit() != null && pet.zone != null) {
                    Service.gI().Send_Info_NV(pet);
                }
            }
            if (attempt.changed()) {
                Logger.log(Logger.YELLOW, "[Admin web] update disciple of player " + playerId + "\n");
            }
            JsonObject result = describe(attempt.encoded(), pet);
            result.addProperty("disconnected", disconnected != null);
            result.addProperty("message", disconnected != null ? "Đã lưu thay đổi. " + disconnected
                    : "Đã lưu thay đổi đệ tử.");
            if (disconnected != null) {
                result.addProperty("disconnectReason", disconnected);
            }
            return result;
        }
    }

    private static Attempt edit(int playerId, Player online, JsonObject stats, JsonArray skills) throws SQLException {
        Player offline = stats != null && online == null && AdminDiscipleStats.requiresOfflineContext(stats)
                ? MrBlue.loadById(playerId) : null;
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                JsonArray encoded = readPet(connection, playerId, true, online);
                if (encoded.size() == 0) {
                    throw new IllegalArgumentException("Nhân vật chưa có đệ tử.");
                }
                String original = encoded.toString();
                JsonArray info = array(encoded.get(0));
                Pet live = online == null ? null : online.pet;
                Pet context = live != null ? live : offline == null ? null : offline.pet;
                long originalPower = power(encoded);
                AdminDiscipleStats.Edit statsEdit = stats == null || stats.size() == 0
                        ? null : AdminDiscipleStats.plan(encoded, live, context, stats);
                AdminDiscipleSkills.Edit skillEdit = skills.size() == 0
                        ? new AdminDiscipleSkills.Edit(Map.of(), null)
                        : AdminDiscipleSkills.plan(encoded, live, skills, info.get(0).getAsInt(),
                                info.get(1).getAsInt(), Math.min(originalPower, power(encoded)));
                if (skillEdit.disconnectReason() != null) {
                    connection.rollback();
                    return new Attempt(encoded, statsEdit, skillEdit, false);
                }

                boolean changed = !original.equals(encoded.toString());
                if (changed) {
                    try (PreparedStatement statement = connection.prepareStatement("UPDATE player SET pet = ? WHERE id = ?")) {
                        statement.setString(1, encoded.toString());
                        statement.setInt(2, playerId);
                        statement.executeUpdate();
                    }
                    AdminAudit.record(connection, "disciple.update", playerId,
                            online == null ? null : (int) online.getSession().userId,
                            online == null ? null : online.name, "Chỉnh chỉ số hoặc kỹ năng đệ tử",
                            new JsonParser().parse(original), encoded);
                }
                connection.commit();
                return new Attempt(encoded, statsEdit, skillEdit, changed);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        } finally {
            if (offline != null) {
                offline.dispose();
            }
        }
    }

    private static Player livePlayer(int id) {
        Player online = Client.gI().getPlayer(id);
        if (online != null && (online.beforeDispose || online.getSession() == null)) {
            throw new IllegalArgumentException("Nhân vật đang ngắt kết nối. Hãy tải lại rồi thử lại.");
        }
        return online;
    }

    private static JsonArray readPet(Connection connection, int id, boolean lock, Player online) throws SQLException {
        String sql = "SELECT pet FROM player WHERE id = ?";
        if (lock) {
            sql += " FOR UPDATE";
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException("Không tìm thấy nhân vật.");
                }
                String saved = online == null ? result.getString(1) : PlayerDAO.serializePet(online);
                return array(new JsonParser().parse(saved));
            }
        }
    }

    private static JsonObject describe(JsonArray encoded, Pet live) {
        JsonObject result = AdminDiscipleStats.read(encoded, live);
        result.addProperty("hasDisciple", encoded.size() != 0);
        if (encoded.size() == 0) {
            result.add("skills", new JsonArray());
            return result;
        }
        JsonArray info = array(encoded.get(0));
        int type = info.get(0).getAsInt();
        int gender = info.get(1).getAsInt();
        String name = info.get(2).getAsString();
        result.addProperty("type", type);
        result.addProperty("gender", gender);
        result.addProperty("name", name.startsWith("$") ? name.substring(1) : name);
        result.add("skills", AdminDiscipleSkills.view(encoded, type, gender, power(encoded)));
        return result;
    }

    private static long power(JsonArray encoded) {
        return array(encoded.get(1)).get(1).getAsLong();
    }

    static JsonArray array(JsonElement value) {
        JsonElement parsed = value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? new JsonParser().parse(value.getAsString()) : value;
        if (!parsed.isJsonArray()) {
            throw new IllegalArgumentException("Dữ liệu đệ tử không đúng định dạng.");
        }
        return parsed.getAsJsonArray();
    }

    private record Attempt(JsonArray encoded, AdminDiscipleStats.Edit statEdit, AdminDiscipleSkills.Edit skillEdit,
                           boolean changed) {
    }
}
