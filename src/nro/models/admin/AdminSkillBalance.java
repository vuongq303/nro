package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import nro.models.data.DataGame;
import nro.models.data.LocalManager;
import nro.models.player_system.Template.SkillTemplate;
import nro.models.server.Manager;
import nro.models.skill.NClass;
import nro.models.skill.Skill;
import nro.models.skill.Skill.Balance;
import nro.models.utils.SkillUtil;
import nro.models.utils.Util;

public final class AdminSkillBalance {

    private static final long MAX_POWER_REQUIRE = 10_000_000_000_000L;
    private static final int MAX_COOLDOWN_MS = 86_400_000;
    private static final int MAX_RADIUS = 9_000;
    private static final Set<String> UPDATE_KEYS = Set.of("manaUseType", "levels", "reason");
    private static final String SELECT_ROW = "SELECT skills FROM skill_template WHERE nclass_id = ? AND id = ?";
    private static final String UPDATE_ROW = "UPDATE skill_template SET mana_use_type = ?, skills = ? WHERE nclass_id = ? AND id = ?";

    private AdminSkillBalance() {
    }

    public static void initialize() throws SQLException {
        try (Connection connection = LocalManager.getConnection();
             PreparedStatement query = connection.prepareStatement("SELECT nclass_id, id, skills FROM skill_template");
             ResultSet rows = query.executeQuery()) {
            while (rows.next()) {
                var template = template(rows.getInt("nclass_id"), rows.getInt("id"));
                for (JsonElement value : levels(rows.getString("skills"))) {
                    JsonObject row = levelObject(value);
                    if (!row.has("admin_tuning")) {
                        continue;
                    }
                    Skill skill = skill(template, row.get("point").getAsInt());
                    JsonObject admin = row.getAsJsonObject("admin_tuning");
                    Balance base = skill.balance();
                    skill.publishBalance(new Balance(base.powerRequire(), base.manaUse(), base.cooldownMs(),
                            base.dx(), base.dy(), base.maxTargets(), base.damage(), flag(admin, "dx"),
                            flag(admin, "dy"), flag(admin, "maxTargets"), flag(admin, "powerRequire"), nullable(admin, "effectDurationMs"),
                            nullable(admin, "effectPercent"), nullable(admin, "effectRadius")));
                }
            }
        }
    }

    public static JsonObject list(String query) {
        String term = Util.removeAccent(query == null ? "" : query.strip()).toLowerCase(Locale.ROOT);
        synchronized (DataGame.CATALOG_LOCK) {
            JsonArray items = new JsonArray();
            for (NClass planet : Manager.NCLASS) {
                for (SkillTemplate entry : planet.skillTemplatess) {
                    if (term.isEmpty() || Integer.toString(entry.id).equals(term)
                            || Util.removeAccent(entry.name + " " + planet.name).toLowerCase(Locale.ROOT).contains(term)) {
                        items.add(summary(entry, entry.manaUseType));
                    }
                }
            }
            JsonObject result = new JsonObject();
            result.add("items", items);
            result.addProperty("total", items.size());
            return result;
        }
    }

    public static JsonObject view(int classId, int id) {
        synchronized (DataGame.CATALOG_LOCK) {
            SkillTemplate entry = template(classId, id);
            return detail(entry, entry.manaUseType, Map.of());
        }
    }

    public static synchronized JsonObject update(int classId, int id, JsonObject input) throws SQLException {
        if (input == null || !UPDATE_KEYS.containsAll(input.keySet())) {
            throw new IllegalArgumentException("Có trường chỉnh kỹ năng không hợp lệ.");
        }
        SkillTemplate selected = template(classId, id);
        int manaType = (int) number(input, "manaUseType", 0, 2, selected.manaUseType);
        Map<Integer, Balance> changes = parseChanges(selected, input, manaType);
        if (manaType == 2 && input.has("manaUseType")) {
            for (Skill level : selected.skillss) {
                Balance tuning = changes.getOrDefault(level.point, level.balance());
                if (tuning.manaUse() != 0) {
                    changes.put(level.point, new Balance(tuning.powerRequire(), 0, tuning.cooldownMs(),
                            tuning.dx(), tuning.dy(), tuning.maxTargets(), tuning.damage(), tuning.customDx(),
                            tuning.customDy(), tuning.customTargets(), tuning.customPowerRequire(),
                            tuning.effectDurationMs(), tuning.effectPercent(), tuning.effectRadius()));
                }
            }
        }
        if (!input.has("manaUseType") && changes.isEmpty()) {
            throw new IllegalArgumentException("Chọn ít nhất một chỉ số kỹ năng cần sửa.");
        }
        List<SkillTemplate> linked = linked(selected);
        for (SkillTemplate linkedTemplate : linked) {
            for (Skill level : linkedTemplate.skillss) {
                Balance tuning = changes.getOrDefault(level.point, level.balance());
                if (manaType == 1 && tuning.manaUse() > 100) {
                    throw new IllegalArgumentException("Khi dùng kiểu phần trăm, mức KI mọi cấp phải từ 0 đến 100.");
                }
            }
        }
        String reason = input.has("reason") ? AdminOperations.string(input, "reason", 250) : "Chỉnh cân bằng kỹ năng";
        JsonObject before = detail(selected, selected.manaUseType, Map.of());
        JsonObject after = detail(selected, manaType, changes);
        AdminBalanceStore.ensureStorage();
        AdminAudit.ensureStorage();
        int version;
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                for (SkillTemplate linkedTemplate : linked) {
                    save(connection, linkedTemplate, manaType, changes);
                }
                version = AdminBalanceStore.nextVersion(connection, "skill");
                AdminAudit.record(connection, "balance.skill", null, null, selected.name, reason, before, after);
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
        synchronized (DataGame.CATALOG_LOCK) {
            for (SkillTemplate linkedTemplate : linked) {
                for (var delta : changes.entrySet()) {
                    skill(linkedTemplate, delta.getKey()).publishBalance(delta.getValue());
                }
                linkedTemplate.manaUseType = manaType;
            }
            AdminBalanceStore.publishVersion("skill", version);
        }
        return after;
    }

    private static Map<Integer, Balance> parseChanges(SkillTemplate template, JsonObject input, int manaType) {
        Map<Integer, Balance> changes = new LinkedHashMap<>();
        if (!input.has("levels")) {
            return changes;
        }
        if (!input.get("levels").isJsonArray() || input.getAsJsonArray("levels").size() > template.skillss.size()) {
            throw new IllegalArgumentException("Danh sách cấp kỹ năng không hợp lệ.");
        }
        var allowed = fields(template, manaType);
        for (JsonElement row : input.getAsJsonArray("levels")) {
            if (!row.isJsonObject() || row.getAsJsonObject().size() < 2 || !row.getAsJsonObject().has("point")) {
                throw new IllegalArgumentException("Mỗi cấp cần có số cấp và ít nhất một chỉ số.");
            }
            JsonObject patch = row.getAsJsonObject();
            int point = (int) number(patch, "point", 0, 127, -1);
            for (String key : patch.keySet()) {
                if (key.equals("point")) {
                    continue;
                }
                Field field = allowed.get(key);
                if (field == null || !field.editable()) {
                    throw new IllegalArgumentException("Chỉ số không áp dụng cho kỹ năng này: " + key);
                }
                number(patch, key, field.min(), field.max(), 0);
            }
            Balance base = skill(template, point).balance();
            var updated = new Balance(
                    patchLong(patch, "powerRequire", base.powerRequire()), patchInt(patch, "manaUse", base.manaUse()),
                    patchInt(patch, "cooldownMs", base.cooldownMs()), patchInt(patch, "dx", base.dx()),
                    patchInt(patch, "dy", base.dy()), patchInt(patch, "maxTargets", base.maxTargets()),
                    (short) patchInt(patch, "damage", base.damage()), patch.has("dx") || base.customDx(),
                    patch.has("dy") || base.customDy(), patch.has("maxTargets") || base.customTargets(),
                    patch.has("powerRequire") || base.customPowerRequire(), patchNullable(patch, "effectDurationMs", base.effectDurationMs()),
                    patchNullable(patch, "effectPercent", base.effectPercent()),
                    patchNullable(patch, "effectRadius", base.effectRadius()));
            if (changes.putIfAbsent(point, updated) != null) {
                throw new IllegalArgumentException("Cấp kỹ năng bị lặp.");
            }
        }
        return changes;
    }

    private static void save(Connection connection, SkillTemplate template, int manaType, Map<Integer, Balance> changes)
            throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(SELECT_ROW + " FOR UPDATE");
             PreparedStatement update = connection.prepareStatement(UPDATE_ROW)) {
            select.setInt(1, template.classId);
            select.setInt(2, template.id);
            JsonArray rows;
            try (ResultSet result = select.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Không tìm thấy dòng skill_template cần lưu.");
                }
                rows = levels(result.getString("skills"));
            }
            JsonArray saved = new JsonArray();
            int matched = 0;
            for (JsonElement value : rows) {
                JsonObject row = levelObject(value);
                Balance edited = changes.get(row.get("point").getAsInt());
                if (edited != null) {
                    writeLevel(row, edited);
                    matched++;
                }
                saved.add(row);
            }
            if (matched != changes.size()) {
                throw new SQLException("Danh sách cấp kỹ năng đã thay đổi.");
            }
            update.setInt(1, manaType);
            update.setString(2, saved.toString());
            update.setInt(3, template.classId);
            update.setInt(4, template.id);
            update.executeUpdate();
        }
    }

    private static void writeLevel(JsonObject row, Balance edited) {
        row.addProperty("power_require", edited.powerRequire());
        row.addProperty("mana_use", edited.manaUse());
        row.addProperty("cool_down", edited.cooldownMs());
        row.addProperty("dx", edited.dx());
        row.addProperty("dy", edited.dy());
        row.addProperty("max_fight", edited.maxTargets());
        row.addProperty("damage", edited.damage());
        JsonObject admin = new JsonObject();
        admin.addProperty("dx", edited.customDx());
        admin.addProperty("dy", edited.customDy());
        admin.addProperty("maxTargets", edited.customTargets());
        admin.addProperty("powerRequire", edited.customPowerRequire());
        admin.addProperty("effectDurationMs", edited.effectDurationMs());
        admin.addProperty("effectPercent", edited.effectPercent());
        admin.addProperty("effectRadius", edited.effectRadius());
        row.add("admin_tuning", admin);
    }

    private static JsonObject summary(SkillTemplate template, int manaType) {
        var value = new JsonObject();
        value.addProperty("classId", template.classId);
        value.addProperty("className", Manager.NCLASS.stream().filter(n -> n.classId == template.classId)
                .map(n -> n.name).findFirst().orElse(""));
        value.addProperty("id", template.id);
        value.addProperty("name", template.name);
        value.addProperty("type", template.type);
        value.addProperty("manaUseType", manaType);
        value.addProperty("levelCount", template.skillss.size());
        JsonArray classes = new JsonArray();
        for (SkillTemplate entry : linked(template)) {
            classes.add(entry.classId);
        }
        value.add("linkedClassIds", classes);
        return value;
    }

    private static JsonObject detail(SkillTemplate template, int manaType, Map<Integer, Balance> edits) {
        JsonObject result = summary(template, manaType);
        result.addProperty("requiresReconnect", true);
        result.addProperty("damageLabel", template.damInfo);
        JsonArray fields = new JsonArray();
        for (Field field : fields(template, manaType).values()) {
            JsonObject dto = new JsonObject();
            dto.addProperty("key", field.key());
            dto.addProperty("label", field.label());
            dto.addProperty("min", field.min());
            dto.addProperty("max", field.max());
            dto.addProperty("editable", field.editable());
            fields.add(dto);
        }
        result.add("fields", fields);
        JsonArray levels = new JsonArray();
        for (Skill skill : template.skillss) {
            Balance tuning = edits.getOrDefault(skill.point, skill.balance());
            JsonObject row = new JsonObject();
            row.addProperty("point", skill.point);
            row.addProperty("skillId", skill.skillId);
            row.addProperty("powerRequire", Long.toString(tuning.powerRequire()));
            row.addProperty("manaUse", tuning.manaUse());
            row.addProperty("cooldownMs", tuning.cooldownMs());
            row.addProperty("dx", tuning.dx());
            row.addProperty("dy", tuning.dy());
            row.addProperty("maxTargets", tuning.maxTargets());
            row.addProperty("damage", tuning.damage());
            row.addProperty("price", skill.price);
            row.addProperty("info", skill.moreInfo);
            row.addProperty("effectDurationMs", effectDuration(template.id, skill.point, tuning));
            row.addProperty("effectPercent", effectPercent(template.id, skill.point, tuning));
            row.addProperty("effectRadius", effectRadius(template.id, skill.point, tuning));
            levels.add(row);
        }
        result.add("levels", levels);
        JsonArray notes = new JsonArray();
        notes.add("Máy chủ dùng giá trị mới ngay sau khi lưu. Hãy kết nối lại để client tải bảng kỹ năng mới.");
        notes.add("Ở NPC học chiêu, yêu cầu đã chỉnh được đối chiếu với sức mạnh và là giá tiềm năng như bảng gốc.");
        notes.add("Hồi chiêu riêng trong kịch bản boss và các mốc riêng của bộ Kích hoạt được giữ theo cơ chế gốc.");
        if (template.id == Skill.KHIEN_NANG_LUONG) {
            notes.add("Khiên năng lượng có chung mã cấp trên cả ba hành tinh. Mọi bản sao cùng cập nhật.");
        }
        if (template.id == Skill.KAIOKEN) {
            notes.add("Bộ Kaio 4 hoặc 5 món vẫn dùng mức HP/KI riêng của bộ.");
        }
        result.add("notes", notes);
        return result;
    }

    private record Field(String key, String label, long min, long max, boolean editable) {
    }

    private static Map<String, Field> fields(SkillTemplate template, int manaType) {
        var fields = new LinkedHashMap<String, Field>();
        int id = template.id;
        add(fields, "manaUse", "KI tiêu hao", 0, manaType == 1 ? 100 : Short.MAX_VALUE, manaType != 2);
        add(fields, "cooldownMs", "Hồi chiêu (ms)", 0, MAX_COOLDOWN_MS, true);
        add(fields, "powerRequire", "Yêu cầu học theo bảng kỹ năng", 0, MAX_POWER_REQUIRE, true);
        boolean targeted = template.type == 1 || template.type == 2 || template.type == 4;
        add(fields, "dx", "Tầm ngang", 0, Short.MAX_VALUE, targeted);
        add(fields, "dy", "Tầm dọc", 0, Short.MAX_VALUE, targeted);
        boolean multi = id == Skill.QUA_CAU_KENH_KHI || id == Skill.THAI_DUONG_HA_SAN || id == Skill.TRI_THUONG
                || id == Skill.TU_SAT || template.type == 4;
        add(fields, "maxTargets", "Số mục tiêu tối đa", 1, Byte.MAX_VALUE, multi);
        boolean damage = switch (id) {
            case Skill.DRAGON, Skill.KAMEJOKO, Skill.DEMON, Skill.MASENKO, Skill.GALICK, Skill.ANTOMIC,
                    Skill.KAIOKEN, Skill.MAKANKOSAPPO, Skill.LIEN_HOAN -> true;
            default -> false;
        };
        add(fields, "damage", "Hệ số sát thương (%)", 1, Short.MAX_VALUE, damage);
        if (effectDuration(id, 1, null) != null) {
            int max = id == Skill.THAI_DUONG_HA_SAN ? Short.MAX_VALUE : 600_000;
            add(fields, "effectDurationMs", "Thời gian hiệu ứng (ms)", 1000, max, true);
        }
        if (effectPercent(id, 1, null) != null) {
            add(fields, "effectPercent", id == Skill.HUYT_SAO ? "HP cộng thêm (%)" : "Tỷ lệ hồi phục (%)", 1, 100, true);
        }
        if (effectRadius(id, 1, null) != null) {
            add(fields, "effectRadius", "Bán kính hiệu ứng", 1, MAX_RADIUS, true);
        }
        return fields;
    }

    private static void add(Map<String, Field> all, String key, String label, long min, long max, boolean editable) {
        all.put(key, new Field(key, label, min, max, editable));
    }

    private static Integer effectDuration(int id, int point, Balance tuning) {
        if (tuning != null && tuning.effectDurationMs() != null) {
            return tuning.effectDurationMs();
        }
        return switch (id) {
            case Skill.THAI_DUONG_HA_SAN -> SkillUtil.getTimeStun(point);
            case Skill.DE_TRUNG -> SkillUtil.getTimeSurviveMobMe(point);
            case Skill.BIEN_KHI -> SkillUtil.getTimeMonkey(point);
            case Skill.SOCOLA -> SkillUtil.getTimeSocola();
            case Skill.KHIEN_NANG_LUONG -> SkillUtil.getTimeShield(point);
            case Skill.DICH_CHUYEN_TUC_THOI -> SkillUtil.getTimeDCTT(point);
            case Skill.HUYT_SAO -> 30_000;
            case Skill.THOI_MIEN -> SkillUtil.getTimeThoiMien(point);
            case Skill.TROI -> SkillUtil.getTimeTroi(point);
            case Skill.MA_PHONG_BA -> 4000;
            default -> null;
        };
    }

    private static Integer effectPercent(int id, int point, Balance tuning) {
        if (tuning != null && tuning.effectPercent() != null) {
            return tuning.effectPercent();
        }
        return switch (id) {
            case Skill.TRI_THUONG -> SkillUtil.getPercentTriThuong(point);
            case Skill.TAI_TAO_NANG_LUONG -> SkillUtil.getPercentCharge(point);
            case Skill.HUYT_SAO -> SkillUtil.getPercentHPHuytSao(point);
            default -> null;
        };
    }

    private static Integer effectRadius(int id, int point, Balance tuning) {
        if (tuning != null && tuning.effectRadius() != null) {
            return tuning.effectRadius();
        }
        return switch (id) {
            case Skill.THAI_DUONG_HA_SAN -> SkillUtil.getRangeStun(point);
            case Skill.QUA_CAU_KENH_KHI -> SkillUtil.getRangeQCKK(point);
            case Skill.TU_SAT -> SkillUtil.getRangeBom(point);
            case Skill.MA_PHONG_BA -> 500;
            default -> null;
        };
    }

    private static SkillTemplate template(int classId, int id) {
        return Manager.NCLASS.stream().filter(n -> n.classId == classId).map(n -> n.getSkillTemplate(id))
                .filter(java.util.Objects::nonNull).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy kỹ năng trên hành tinh đã chọn."));
    }

    private static List<SkillTemplate> linked(SkillTemplate template) {
        if (template.id != Skill.KHIEN_NANG_LUONG) {
            return List.of(template);
        }
        return Manager.NCLASS.stream().map(n -> n.getSkillTemplate(template.id))
                .filter(java.util.Objects::nonNull).toList();
    }

    private static Skill skill(SkillTemplate template, int point) {
        return template.skillss.stream().filter(s -> s.point == point).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy cấp kỹ năng " + point + "."));
    }

    private static JsonArray levels(String stored) {
        var parser = new JsonParser();
        JsonElement source;
        try {
            source = parser.parse(stored);
        } catch (JsonParseException malformed) {
            // Older team2026 exports quote each object without escaping its inner quotes.
            source = parser.parse(stored.replace("[\"", "[").replace("\"[", "[")
                    .replace("\"]", "]").replace("]\"", "]").replace("}\",\"{", "},{"));
        }
        return source.isJsonPrimitive() ? parser.parse(source.getAsString()).getAsJsonArray() : source.getAsJsonArray();
    }

    private static JsonObject levelObject(JsonElement value) {
        return value.isJsonPrimitive() ? new JsonParser().parse(value.getAsString()).getAsJsonObject() : value.getAsJsonObject();
    }

    private static boolean flag(JsonObject object, String key) {
        return object.has(key) && object.get(key).getAsBoolean();
    }

    private static Integer nullable(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsInt();
    }

    private static long number(JsonObject input, String key, long min, long max, long fallback) {
        if (!input.has(key)) {
            return fallback;
        }
        try {
            JsonElement item = input.get(key);
            if (!(item.isJsonPrimitive() && (item.getAsJsonPrimitive().isNumber()
                    || item.getAsJsonPrimitive().isString() && key.equals("powerRequire")))) {
                throw new NumberFormatException();
            }
            String text = item.getAsString();
            if (!text.matches("[0-9]{1,16}")) {
                throw new NumberFormatException();
            }
            long value = Long.parseLong(text);
            if (value < min || value > max) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException(key + " phải là số nguyên từ " + min + " đến " + max + ".");
        }
    }

    private static long patchLong(JsonObject input, String key, long fallback) {
        return input.has(key) ? input.get(key).getAsLong() : fallback;
    }

    private static int patchInt(JsonObject input, String key, int fallback) {
        return input.has(key) ? input.get(key).getAsInt() : fallback;
    }

    private static Integer patchNullable(JsonObject input, String key, Integer fallback) {
        return input.has(key) ? Integer.valueOf(input.get(key).getAsInt()) : fallback;
    }
}
