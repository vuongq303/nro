package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import nro.models.data.LocalManager;
import nro.models.database.PlayerDAO;
import nro.models.intrinsic.Intrinsic;
import nro.models.player.NPoint;
import nro.models.player.Player;
import nro.models.player_system.Template.SkillTemplate;
import nro.models.server.Client;
import nro.models.services.IntrinsicService;
import nro.models.services.ItemTimeService;
import nro.models.services.Service;
import nro.models.skill.Skill;
import nro.models.utils.SkillUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

final class AdminCharacter {
    private static final int OPEN_POWER_TIMER = 10;
    private static final int OPEN_POWER_ICON = 3783;
    private static final int[][] NORMAL_SKILLS = {
        {0, 1, 6, 9, 10, 20, 22, 19},
        {2, 3, 7, 11, 12, 17, 18, 19},
        {4, 5, 8, 13, 14, 21, 23, 19}
    };
    private static final Set<String> INPUT_FIELDS = Set.of(
            "stats", "limitPower", "skills", "intrinsic", "confirmDisconnect", "reason");

    private AdminCharacter() {}

    static JsonObject view(int id) throws SQLException {
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            try (Connection connection = LocalManager.getConnection()) {
                return describe(read(connection, id, live, false), live != null);
            }
        }
    }

    static JsonObject update(int id, JsonObject input) throws SQLException {
        validateInput(input);
        String reason = input.has("reason") ? AdminOperations.string(input, "reason", 240).strip() : null;
        AdminAudit.ensureStorage();
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = livePlayer(id);
            boolean disconnected = false;
            if (live != null && (input.has("skills") || input.has("intrinsic"))) {
                try (Connection connection = LocalManager.getConnection()) {
                    State current = read(connection, id, live, false);
                    Change preview = plan(current, input);
                    if (preview.skillsChanged() || preview.intrinsicChanged()) {
                        if (!input.has("confirmDisconnect") || !input.get("confirmDisconnect").getAsBoolean()) {
                            throw new AdminInventory.Conflict("Hãy xác nhận ngắt kết nối để thay đổi kỹ năng hoặc nội tại.");
                        }
                        disconnected = true;
                    }
                }
                if (disconnected) {
                    // The native logout path saves the game state before any SQL row is locked.
                    Client.gI().kickSession(live.getSession());
                    live = null;
                }
            }
            Object stateLock = live == null ? Client.PLAYER_STATE_LOCK : live.nPoint;
            synchronized (stateLock) {
                return persist(id, input, reason, live, disconnected);
            }
        }
    }

    private static void validateInput(JsonObject input) {
        if (!INPUT_FIELDS.containsAll(input.keySet())
                || !input.has("stats") && !input.has("limitPower") && !input.has("skills") && !input.has("intrinsic")
                || input.has("stats") && !input.get("stats").isJsonObject()
                || input.has("skills") && !input.get("skills").isJsonArray()
                || input.has("intrinsic") && !input.get("intrinsic").isJsonObject()
                || input.has("confirmDisconnect") && (!input.get("confirmDisconnect").isJsonPrimitive()
                    || !input.getAsJsonPrimitive("confirmDisconnect").isBoolean())) {
            throw new IllegalArgumentException("Dữ liệu chỉnh nhân vật không hợp lệ.");
        }
    }

    private static Player livePlayer(int id) {
        Player live = Client.gI().getPlayer(id);
        if (live != null && (live.beforeDispose || live.getSession() == null || live.nPoint == null)) {
            throw new AdminInventory.Conflict("Nhân vật đang ngắt kết nối. Hãy tải lại thông tin.");
        }
        return live;
    }

    private static JsonObject persist(int id, JsonObject input, String reason, Player live, boolean disconnected)
            throws SQLException {
        State current;
        Change change;
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                current = read(connection, id, live, true);
                change = plan(current, input);
                if (change.changed()) {
                    write(connection, id, change);
                    AdminAudit.record(connection, "character.update", id, current.accountId(), current.name(),
                            reason, details(current), details(change.state()));
                }
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
        if (live != null && change.pointsChanged()) {
            applyLive(live, change);
        }
        JsonObject response = describe(change.state(), live != null);
        response.addProperty("changed", change.changed());
        response.addProperty("disconnected", disconnected);
        response.addProperty("message", !change.changed() ? "Chỉ số nhân vật không thay đổi."
                : disconnected ? "Đã lưu. Nhân vật cần đăng nhập lại để nhận thay đổi."
                : "Đã lưu thông tin nhân vật.");
        return response;
    }

    private static State read(Connection connection, int id, Player live, boolean lock) throws SQLException {
        String sql = """
                SELECT name, account_id, gender, data_point, skills, data_intrinsic, data_item_time
                FROM player WHERE id = ?
                """;
        if (lock) sql += " FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) throw new IllegalArgumentException("Không tìm thấy nhân vật.");
                int gender = row.getInt("gender");
                if (gender < 0 || gender >= NORMAL_SKILLS.length) {
                    throw new IllegalArgumentException("Hành tinh của nhân vật không hợp lệ.");
                }
                return new State(id, row.getInt("account_id"), row.getString("name"), gender,
                        parse(live == null ? row.getString("data_point") : PlayerDAO.serializePoints(live)),
                        live == null ? parse(row.getString("skills")) : liveSkills(live),
                        live == null ? parse(row.getString("data_intrinsic")) : liveIntrinsic(live),
                        parse(row.getString("data_item_time")));
            }
        }
    }

    private static JsonArray parse(String stored) {
        return array(new JsonParser().parse(stored));
    }

    private static JsonArray array(JsonElement stored) {
        if (stored.isJsonPrimitive() && stored.getAsJsonPrimitive().isString()) {
            stored = new JsonParser().parse(stored.getAsString());
        }
        if (!stored.isJsonArray()) throw new IllegalArgumentException("Dữ liệu nhân vật không hợp lệ.");
        return stored.getAsJsonArray();
    }

    private static JsonArray liveSkills(Player player) {
        JsonArray encoded = new JsonArray();
        for (Skill skill : player.playerSkill.skills) {
            JsonArray values = new JsonArray();
            values.add(skill.template.id);
            values.add(skill.point);
            values.add(skill.lastTimeUseThisSkill);
            values.add(skill.currLevel);
            encoded.add(values.toString());
        }
        return encoded;
    }

    private static JsonArray liveIntrinsic(Player player) {
        Intrinsic intrinsic = player.playerIntrinsic.intrinsic;
        JsonArray encoded = new JsonArray();
        encoded.add(intrinsic == null ? 0 : intrinsic.id);
        encoded.add(intrinsic == null ? 0 : intrinsic.param1);
        encoded.add(intrinsic == null ? 0 : intrinsic.param2);
        encoded.add(player.playerIntrinsic.countOpen);
        encoded.add(player.effectSkill.isIntrinsic);
        encoded.add(player.effectSkill.skillID);
        encoded.add(player.effectSkill.cooldown);
        encoded.add(player.effectSkill.lastTimeUseSkill);
        return encoded;
    }

    private static Change plan(State current, JsonObject input) {
        JsonArray points = current.points().deepCopy();
        JsonArray skills = current.skills().deepCopy();
        JsonArray intrinsic = current.intrinsic().deepCopy();
        JsonArray timers = current.timers().deepCopy();
        int previousTier = points.get(0).getAsInt();
        int tier = input.has("limitPower") ? AdminOperations.integer(input, "limitPower", NPoint.MAX_LIMIT)
                : previousTier;
        if (tier < 0 || tier > NPoint.MAX_LIMIT) {
            throw new IllegalArgumentException("Bậc giới hạn sức mạnh không hợp lệ.");
        }
        if (tier < previousTier && points.get(1).getAsLong() > NPoint.powerLimitAt(tier)) {
            throw new IllegalArgumentException("Hãy giảm sức mạnh hiện tại trước khi hạ bậc giới hạn.");
        }
        setNumber(points, 0, tier);
        if (input.has("stats")) editStats(points, input.getAsJsonObject("stats"), tier);
        if (tier < previousTier) {
            for (BaseStat stat : BaseStat.values()) stat.requireValue(points.get(stat.index).getAsInt(), tier);
        }
        if (input.has("skills")) editSkills(skills, input.getAsJsonArray("skills"), current.gender());
        if (input.has("intrinsic")) editIntrinsic(intrinsic, input.getAsJsonObject("intrinsic"), current.gender());
        boolean tierChanged = tier != previousTier;
        if (tierChanged && timers.size() > OPEN_POWER_TIMER) setNumber(timers, OPEN_POWER_TIMER, 0);
        State next = new State(current.id(), current.accountId(), current.name(), current.gender(),
                points, skills, intrinsic, timers);
        return new Change(next, !points.equals(current.points()), !skills.equals(current.skills()),
                !intrinsic.equals(current.intrinsic()), tierChanged);
    }

    private static void editStats(JsonArray points, JsonObject input, int tier) {
        int edited = 0;
        for (BaseStat stat : BaseStat.values()) {
            if (input.has(stat.key)) {
                int value = AdminOperations.integer(input, stat.key, stat.max(tier));
                stat.requireValue(value, tier);
                setNumber(points, stat.index, value);
                edited++;
            }
        }
        if (edited == 0 || edited != input.size()) {
            throw new IllegalArgumentException("Hãy chọn chỉ số gốc hợp lệ.");
        }
    }

    private static void editSkills(JsonArray skills, JsonArray input, int gender) {
        if (input.size() == 0 || input.size() > NORMAL_SKILLS[gender].length) {
            throw new IllegalArgumentException("Số kỹ năng cần chỉnh không hợp lệ.");
        }
        Set<Integer> seen = new HashSet<>();
        for (JsonElement element : input) {
            if (!element.isJsonObject() || !Set.of("id", "level").equals(element.getAsJsonObject().keySet())) {
                throw new IllegalArgumentException("Mỗi kỹ năng cần có mã và cấp.");
            }
            JsonObject entry = element.getAsJsonObject();
            int id = AdminOperations.integer(entry, "id", Byte.MAX_VALUE);
            SkillTemplate template = normalTemplate(gender, id);
            if (template == null || !seen.add(id)) {
                throw new IllegalArgumentException("Kỹ năng không thuộc nhóm kỹ năng chính hoặc bị nhập trùng.");
            }
            int level = AdminOperations.integer(entry, "level", maxLevel(template));
            if (level == 0 && id == NORMAL_SKILLS[gender][0]) {
                throw new IllegalArgumentException("Chiêu đánh cơ bản phải có ít nhất cấp 1.");
            }
            if (level > 0 && SkillUtil.createSkill(id, level) == null) {
                throw new IllegalArgumentException("Máy chủ chưa có dữ liệu cấp kỹ năng đã chọn.");
            }
            int index = skillIndex(skills, id);
            JsonArray stored;
            if (index < 0) {
                if (level == 0) continue;
                stored = new JsonArray();
                stored.add(id);
                stored.add(level);
                stored.add(0);
                stored.add(0);
                skills.add(stored.toString());
            } else {
                stored = array(skills.get(index));
                if (stored.get(1).getAsInt() == level) continue;
                setNumber(stored, 1, level);
                skills.set(index, new JsonPrimitive(stored.toString()));
            }
        }
    }

    private static int skillIndex(JsonArray skills, int id) {
        int found = -1;
        for (int i = 0; i < skills.size(); i++) {
            if (array(skills.get(i)).get(0).getAsInt() == id) {
                if (found != -1) throw new IllegalArgumentException("Dữ liệu chứa hai dòng cùng mã kỹ năng.");
                found = i;
            }
        }
        return found;
    }

    private static SkillTemplate normalTemplate(int gender, int id) {
        for (int allowed : NORMAL_SKILLS[gender]) {
            if (allowed == id) return SkillUtil.findSkillTemplate(id);
        }
        return null;
    }

    private static int maxLevel(SkillTemplate template) {
        return Math.min(template.maxPoint, template.skillss.size());
    }

    private static void editIntrinsic(JsonArray stored, JsonObject input, int gender) {
        if (!Set.of("id", "param1", "param2").equals(input.keySet())) {
            throw new IllegalArgumentException("Hãy chọn nội tại và nhập đủ hai thông số.");
        }
        int id = AdminOperations.integer(input, "id", Byte.MAX_VALUE);
        Intrinsic template = id == 0 ? IntrinsicService.gI().getIntrinsicById(0)
                : IntrinsicService.gI().getIntrinsics((byte) gender).stream()
                    .filter(entry -> entry.id == id).findFirst().orElse(null);
        if (template == null) throw new IllegalArgumentException("Nội tại không thuộc hành tinh của nhân vật.");
        int param1 = intrinsicParam(input, "param1", template.paramFrom1, template.paramTo1);
        int param2 = intrinsicParam(input, "param2", template.paramFrom2, template.paramTo2);
        if (stored.get(0).getAsInt() == id && stored.get(1).getAsInt() == param1
                && stored.get(2).getAsInt() == param2) return;
        setNumber(stored, 0, id);
        setNumber(stored, 1, param1);
        setNumber(stored, 2, param2);
        if (stored.size() > 4) {
            stored.set(4, new JsonPrimitive(false));
            for (int i = 5; i < Math.min(stored.size(), 8); i++) setNumber(stored, i, 0);
        }
    }

    private static int intrinsicParam(JsonObject input, String field, int min, int max) {
        try {
            int value = Integer.parseInt(AdminOperations.string(input, field, 10).strip());
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Thông số nội tại phải từ " + min + " đến " + max + ".");
    }

    private static void setNumber(JsonArray values, int index, long value) {
        if (values.get(index).getAsLong() != value) values.set(index, new JsonPrimitive(value));
    }

    private static void write(Connection connection, int id, Change change) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE player SET data_point = COALESCE(?, data_point), skills = COALESCE(?, skills),
                    data_intrinsic = COALESCE(?, data_intrinsic), data_item_time = COALESCE(?, data_item_time)
                WHERE id = ?
                """)) {
            statement.setString(1, change.pointsChanged() ? change.state().points().toString() : null);
            statement.setString(2, change.skillsChanged() ? change.state().skills().toString() : null);
            statement.setString(3, change.intrinsicChanged() ? change.state().intrinsic().toString() : null);
            statement.setString(4, change.tierChanged() ? change.state().timers().toString() : null);
            statement.setInt(5, id);
            statement.executeUpdate();
        }
    }

    private static void applyLive(Player player, Change change) {
        JsonArray points = change.state().points();
        NPoint live = player.nPoint;
        live.limitPower = points.get(0).getAsByte();
        live.hpg = points.get(5).getAsInt();
        live.mpg = points.get(6).getAsInt();
        live.dameg = points.get(7).getAsInt();
        live.defg = points.get(8).getAsInt();
        live.critg = points.get(9).getAsInt();
        if (change.tierChanged() && player.itemTime.isOpenPower) {
            player.itemTime.isOpenPower = false;
            ItemTimeService.gI().removeItemTime(player, OPEN_POWER_ICON);
        }
        Service.gI().point(player);
    }

    private static JsonObject details(State state) {
        JsonObject response = new JsonObject();
        response.addProperty("limitPower", state.points().get(0).getAsInt());
        JsonObject stats = new JsonObject();
        for (BaseStat stat : BaseStat.values()) stats.addProperty(stat.key, state.points().get(stat.index).getAsInt());
        response.add("stats", stats);
        JsonArray skills = new JsonArray();
        for (int id : NORMAL_SKILLS[state.gender()]) {
            SkillTemplate template = normalTemplate(state.gender(), id);
            if (template == null || maxLevel(template) < 1) continue;
            int index = skillIndex(state.skills(), id);
            JsonObject row = new JsonObject();
            row.addProperty("id", id);
            row.addProperty("name", template.name);
            row.addProperty("level", index < 0 ? 0 : array(state.skills().get(index)).get(1).getAsInt());
            row.addProperty("maxLevel", maxLevel(template));
            row.addProperty("minLevel", id == NORMAL_SKILLS[state.gender()][0] ? 1 : 0);
            skills.add(row);
        }
        response.add("skills", skills);
        int id = state.intrinsic().get(0).getAsInt();
        Intrinsic template = IntrinsicService.gI().getIntrinsicById(id);
        JsonObject intrinsic = new JsonObject();
        intrinsic.addProperty("id", id);
        intrinsic.addProperty("name", template == null ? "Nội tại #" + id : template.name);
        intrinsic.addProperty("param1", state.intrinsic().get(1).getAsInt());
        intrinsic.addProperty("param2", state.intrinsic().get(2).getAsInt());
        response.add("intrinsic", intrinsic);
        return response;
    }

    private static JsonObject describe(State state, boolean online) {
        JsonObject response = details(state);
        response.addProperty("id", state.id());
        response.addProperty("online", online);
        response.addProperty("power", state.points().get(1).getAsString());
        response.addProperty("maxLimitTier", NPoint.MAX_LIMIT);
        JsonArray tiers = new JsonArray();
        for (int tier = 0; tier <= NPoint.MAX_LIMIT; tier++) {
            JsonObject row = new JsonObject();
            row.addProperty("tier", tier);
            row.addProperty("powerMax", Long.toString(NPoint.powerLimitAt(tier)));
            for (BaseStat stat : BaseStat.values()) row.addProperty(stat.key, stat.max(tier));
            tiers.add(row);
        }
        response.add("tiers", tiers);
        JsonArray intrinsics = new JsonArray();
        Intrinsic empty = IntrinsicService.gI().getIntrinsicById(0);
        if (empty != null) intrinsics.add(intrinsicChoice(empty));
        for (Intrinsic intrinsic : IntrinsicService.gI().getIntrinsics((byte) state.gender())) {
            if (intrinsic.id != 0) intrinsics.add(intrinsicChoice(intrinsic));
        }
        response.add("intrinsicChoices", intrinsics);
        return response;
    }

    private static JsonObject intrinsicChoice(Intrinsic intrinsic) {
        JsonObject choice = new JsonObject();
        choice.addProperty("id", intrinsic.id);
        choice.addProperty("name", intrinsic.name);
        choice.addProperty("param1Min", intrinsic.paramFrom1);
        choice.addProperty("param1Max", intrinsic.paramTo1);
        choice.addProperty("param2Min", intrinsic.paramFrom2);
        choice.addProperty("param2Max", intrinsic.paramTo2);
        return choice;
    }

    private enum BaseStat {
        HP("baseHp", 5, 2), MP("baseMp", 6, 1), DAMAGE("baseDamage", 7, 1),
        ARMOR("baseDefense", 8, 0), CRIT("baseCrit", 9, 0);

        final String key;
        final int index;
        final int min;

        BaseStat(String key, int index, int min) {
            this.key = key;
            this.index = index;
            this.min = min;
        }

        int max(int tier) {
            return switch (this) {
                case HP, MP -> NPoint.hpMpLimitAt(tier);
                case DAMAGE -> NPoint.damageLimitAt(tier);
                case ARMOR -> NPoint.defenseLimitAt(tier);
                case CRIT -> NPoint.critLimitAt(tier);
            };
        }

        void requireValue(int value, int tier) {
            if (value < min || value > max(tier)) {
                throw new IllegalArgumentException("Chỉ số gốc vượt khoảng cho phép của bậc giới hạn đã chọn.");
            }
        }
    }

    private record State(int id, int accountId, String name, int gender, JsonArray points, JsonArray skills,
                         JsonArray intrinsic, JsonArray timers) {}

    private record Change(State state, boolean pointsChanged, boolean skillsChanged, boolean intrinsicChanged,
                          boolean tierChanged) {
        boolean changed() {
            return pointsChanged || skillsChanged || intrinsicChanged;
        }
    }
}
