package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import nro.models.boss.AdminBossCatalog;
import nro.models.boss.BossBalanceRules;
import nro.models.boss.BossBalanceRules.Override;
import nro.models.boss.BossBalanceRules.Profile;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.map.Map;
import nro.models.map.service.MapService;
import nro.models.utils.Logger;

public final class AdminBossBalance {
    private static final String DOMAIN = "boss";
    private static final int MAX_RESPAWN_SECONDS = 604_800;
    private static final List<String> DEFAULT_FIELDS = List.of("hp", "damage", "respawnSeconds", "spawnMapId",
            "spawnZoneId", "spawnX", "spawnY");

    private AdminBossBalance() {}

    public static synchronized void initialize() throws SQLException {
        for (var row : AdminBalanceStore.load(DOMAIN).entrySet()) {
            try {
                BossBalanceRules.publish(row.getKey(), parseOverride(row.getKey(), row.getValue()));
            } catch (IllegalArgumentException invalid) {
                Logger.log(Logger.YELLOW, "[Admin web] Bỏ qua cấu hình boss " + row.getKey() + ": "
                        + invalid.getMessage() + "\n");
            }
        }
    }

    static JsonObject list() {
        JsonArray bosses = new JsonArray();
        for (var entry : AdminBossCatalog.entries()) {
            bosses.add(detail(entry, BossBalanceRules.get(entry.id())));
        }
        JsonObject result = new JsonObject();
        result.add("bosses", bosses);
        return result;
    }

    static JsonObject detail(int id) {
        return detail(requireEntry(id), BossBalanceRules.get(id));
    }

    static synchronized JsonObject save(int id, JsonObject body) throws SQLException {
        var entry = requireEntry(id);
        if (BossBalanceRules.profile(id) == null) {
            throw new IllegalArgumentException(unavailable(entry));
        }
        JsonObject updated = serialize(BossBalanceRules.get(id));
        String reason = reason(body, "Cập nhật cấu hình cân bằng " + entry.name() + ".");
        if (resetRequested(body)) {
            if (DEFAULT_FIELDS.stream().anyMatch(body::has)) {
                throw new IllegalArgumentException("Khôi phục mặc định hoặc chỉnh từng trường trong một lần lưu.");
            }
            updated = new JsonObject();
        } else {
            boolean changedField = false;
            for (String field : DEFAULT_FIELDS) {
                if (body.has(field)) {
                    changedField = true;
                    if (body.get(field).isJsonNull()) {
                        updated.remove(field);
                    } else {
                        updated.add(field, body.get(field));
                    }
                }
            }
            if (!changedField) {
                throw new IllegalArgumentException("Hãy nhập ít nhất một trường cần chỉnh.");
            }
        }
        Override tuning = parseOverride(id, updated);
        JsonObject before = detail(entry, BossBalanceRules.get(id));
        JsonObject after = detail(entry, tuning);
        AdminBalanceStore.save(DOMAIN, id, tuning.empty() ? null : serialize(tuning), before, after, reason);
        BossBalanceRules.publish(id, tuning);
        after.addProperty("message", tuning.empty() ? "Đã khôi phục thông số gốc của boss."
                : "Đã lưu cấu hình. HP, sức đánh và vị trí mặc định áp dụng từ lần xuất hiện tiếp theo.");
        return after;
    }

    static JsonObject live() {
        JsonArray bosses = new JsonArray();
        for (var boss : BossManager.gI().listAdminBossLive()) {
            bosses.add(liveView(boss));
        }
        JsonObject result = new JsonObject();
        result.add("bosses", bosses);
        return result;
    }

    static JsonObject editLive(JsonObject body) {
        int actorId;
        try {
            actorId = Integer.parseInt(AdminOperations.string(body, "actorId", 11).strip());
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Mã boss phải là số nguyên.");
        }
        String reason = reason(body, "Chỉnh HP hoặc vị trí boss đang hoạt động.");
        var edited = BossManager.gI().editAdminBossLive(optionalUuid(body, "instanceId"), optionalUuid(body, "encounterId"),
                actorId, optionalInt(body, "maxHp", 1, Integer.MAX_VALUE), optionalInt(body, "hp", 1, Integer.MAX_VALUE),
                optionalInt(body, "x", 0, Short.MAX_VALUE), optionalInt(body, "y", 0, Short.MAX_VALUE));
        JsonObject before = liveView(edited.before());
        JsonObject result = liveView(edited.after());
        JsonObject after = liveView(edited.after());
        result.add("before", before);
        result.add("after", after);
        result.addProperty("message", "Đã cập nhật boss " + edited.after().name() + ".");
        try {
            result.addProperty("auditId", AdminAudit.record("balance.boss.live", null, null, null, reason, before, after));
        } catch (SQLException | RuntimeException failure) {
            Logger.logException(AdminBossBalance.class, failure, "Không thể lưu nhật ký chỉnh boss đang hoạt động");
            result.addProperty("auditWarning", "Đã cập nhật boss. Không thể lưu nhật ký vào cơ sở dữ liệu.");
        }
        return result;
    }

    private static JsonObject detail(AdminBossCatalog.Entry entry, Override tuning) {
        Profile profile = BossBalanceRules.profile(entry.id());
        JsonObject result = new JsonObject();
        result.addProperty("id", entry.id());
        result.addProperty("name", entry.name());
        result.addProperty("group", entry.category());
        result.addProperty("editable", profile != null);
        result.addProperty("editablePhase", profile == null ? null : 0);
        result.addProperty("canEditRespawn", profile != null && profile.natural());
        result.addProperty("canEditDamage", profile != null && profile.canEditDamage());
        result.addProperty("minHp", profile == null ? null : profile.minHp());
        result.addProperty("maxHp", profile == null ? null : profile.maxHp());
        result.addProperty("reason", profileReason(entry, profile));
        result.addProperty("overridden", tuning != null && !tuning.empty());
        result.add("overrides", serialize(tuning));

        JsonArray hpOptions = new JsonArray();
        JsonArray nativeMapIds = new JsonArray();
        JsonArray spawnMaps = new JsonArray();
        Integer nativeHp = null;
        Integer nativeDamage = null;
        Integer nativeRespawn = null;
        if (profile != null) {
            var firstForm = profile.firstForm();
            if (profile.nativeHpRoll() == null) {
                nativeHp = firstForm.getHp()[0];
                nativeDamage = firstForm.getDame();
                for (int hp : firstForm.getHp()) {
                    hpOptions.add(hp);
                }
            } else {
                result.addProperty("nativeHpMin", profile.nativeHpRoll().min());
                result.addProperty("nativeHpMax", profile.nativeHpRoll().max());
            }
            nativeRespawn = profile.natural() ? firstForm.getSecondsRest() : null;
            for (int mapId : firstForm.getMapJoin()) {
                nativeMapIds.add(mapId);
            }
            for (Map map : MapService.gI().getAllMaps()) {
                if (profile.allowsMap(map)) {
                    spawnMaps.add(spawnMapView(profile, map));
                }
            }
        }
        result.addProperty("nativeHp", nativeHp);
        result.addProperty("nativeDamage", nativeDamage);
        result.addProperty("nativeRespawnSeconds", nativeRespawn);
        result.add("hpOptions", hpOptions);
        result.add("mapIds", nativeMapIds);
        result.add("spawnMaps", spawnMaps);
        result.addProperty("canEditSpawn", spawnMaps.size() > 0);
        result.addProperty("hp", tuning != null && tuning.hp() != null ? tuning.hp() : nativeHp);
        result.addProperty("damage", tuning != null && tuning.damage() != null ? tuning.damage() : nativeDamage);
        result.addProperty("respawnSeconds", tuning != null && tuning.respawnSeconds() != null ? tuning.respawnSeconds() : nativeRespawn);
        result.addProperty("spawnMapId", tuning == null ? null : tuning.spawnMapId());
        result.addProperty("spawnZoneId", tuning == null ? null : tuning.spawnZoneId());
        result.addProperty("spawnX", tuning == null ? null : tuning.spawnX());
        result.addProperty("spawnY", tuning == null ? null : tuning.spawnY());
        return result;
    }

    private static JsonObject spawnMapView(Profile profile, Map map) {
        JsonObject result = new JsonObject();
        result.addProperty("id", map.mapId);
        result.addProperty("name", map.mapName);
        result.addProperty("width", map.mapWidth);
        result.addProperty("height", map.mapHeight);
        JsonArray zones = new JsonArray();
        for (var zone : map.zones) {
            if (profile.allowsZone(zone)) {
                zones.add(zone.zoneId);
            }
        }
        result.add("zones", zones);
        return result;
    }

    private static JsonObject liveView(BossManager.AdminBossLive boss) {
        JsonObject result = new JsonObject();
        result.addProperty("id", boss.id());
        result.addProperty("instanceId", boss.instanceId().toString());
        result.addProperty("encounterId", boss.encounterId() == null ? null : boss.encounterId().toString());
        result.addProperty("name", boss.name());
        result.addProperty("mapId", boss.mapId());
        result.addProperty("mapName", boss.mapName());
        result.addProperty("zoneId", boss.zoneId());
        result.addProperty("x", boss.x());
        result.addProperty("y", boss.y());
        result.addProperty("hp", boss.hp());
        result.addProperty("maxHp", boss.maxHp());
        result.addProperty("canEdit", true);
        return result;
    }

    private static Override parseOverride(int id, JsonObject row) {
        Profile profile = BossBalanceRules.profile(id);
        if (profile == null || row == null) {
            throw new IllegalArgumentException("Boss không có cấu hình riêng được hỗ trợ.");
        }
        Integer hp = optionalInt(row, "hp", profile.minHp(), profile.maxHp());
        Integer damage = optionalInt(row, "damage", 1, Integer.MAX_VALUE);
        Integer respawn = optionalInt(row, "respawnSeconds", 1, MAX_RESPAWN_SECONDS);
        Integer mapId = optionalInt(row, "spawnMapId", 0, Integer.MAX_VALUE);
        Integer zoneId = optionalInt(row, "spawnZoneId", 0, 127);
        Integer x = optionalInt(row, "spawnX", 0, Short.MAX_VALUE);
        Integer y = optionalInt(row, "spawnY", 0, Short.MAX_VALUE);
        if (damage != null && !profile.canEditDamage()) {
            throw new IllegalArgumentException("Sức đánh của boss này được tính từ HP theo cơ chế game.");
        }
        if (respawn != null && !profile.natural()) {
            throw new IllegalArgumentException("Kịch bản của boss tự quyết định lúc xuất hiện.");
        }
        if ((x == null) != (y == null) || mapId == null && (zoneId != null || x != null)) {
            throw new IllegalArgumentException("Chọn bản đồ trước khi đặt khu hoặc tọa độ, sau đó nhập cả X và Y.");
        }
        if (mapId != null) {
            Map map = MapService.gI().getMapById(mapId);
            if (!profile.allowsMap(map)) {
                throw new IllegalArgumentException("Bản đồ này không thuộc tuyến xuất hiện phù hợp của boss.");
            }
            if (zoneId != null && map.zones.stream().noneMatch(zone -> zone.zoneId == zoneId && profile.allowsZone(zone))) {
                throw new IllegalArgumentException("Khu này không phù hợp với cơ chế xuất hiện của boss.");
            }
            if (x != null && !map.isPlayablePosition(x, y)) {
                throw new IllegalArgumentException("Tọa độ không hợp lệ trên bản đồ đã chọn.");
            }
        }
        return new Override(hp, damage, respawn, mapId, zoneId, x, y);
    }

    private static JsonObject serialize(Override tuning) {
        JsonObject row = new JsonObject();
        if (tuning != null) {
            put(row, "hp", tuning.hp());
            put(row, "damage", tuning.damage());
            put(row, "respawnSeconds", tuning.respawnSeconds());
            put(row, "spawnMapId", tuning.spawnMapId());
            put(row, "spawnZoneId", tuning.spawnZoneId());
            put(row, "spawnX", tuning.spawnX());
            put(row, "spawnY", tuning.spawnY());
        }
        return row;
    }

    private static void put(JsonObject row, String field, Integer value) {
        if (value != null) {
            row.addProperty(field, value);
        }
    }

    private static Integer optionalInt(JsonObject body, String key, int min, int max) {
        if (!body.has(key) || body.get(key).isJsonNull()) {
            return null;
        }
        int value = AdminOperations.integer(body, key, max);
        if (value < min) {
            throw new IllegalArgumentException(key + " phải từ " + min + " đến " + max + ".");
        }
        return value;
    }

    private static UUID optionalUuid(JsonObject body, String key) {
        if (!body.has(key) || body.get(key).isJsonNull()) {
            return null;
        }
        String value = AdminOperations.string(body, key, 36);
        try {
            UUID id = UUID.fromString(value);
            if (value.equalsIgnoreCase(id.toString())) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
        }
        throw new IllegalArgumentException("Mã phiên xuất hiện của boss không hợp lệ.");
    }

    private static boolean resetRequested(JsonObject body) {
        if (!body.has("reset")) {
            return false;
        }
        JsonElement reset = body.get("reset");
        if (!reset.isJsonPrimitive() || !reset.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Trường reset phải có giá trị true hoặc false.");
        }
        return reset.getAsBoolean();
    }

    private static String reason(JsonObject body, String fallback) {
        String reason = body.has("reason") ? AdminOperations.string(body, "reason", 240).strip() : "";
        return reason.isEmpty() ? fallback : reason;
    }

    private static AdminBossCatalog.Entry requireEntry(int id) {
        var entry = AdminBossCatalog.find(id);
        if (entry == null) {
            throw new IllegalArgumentException("Không tìm thấy loại boss này.");
        }
        return entry;
    }

    private static String unavailable(AdminBossCatalog.Entry entry) {
        return entry.reason().isBlank() ? "Boss dùng kịch bản riêng nên không có cấu hình này." : entry.reason();
    }

    private static String profileReason(AdminBossCatalog.Entry entry, Profile profile) {
        if (profile == null) {
            return unavailable(entry);
        }
        if (profile.nativeHpRoll() != null) {
            return profile.natural()
                    ? "Chỉnh HP ban đầu và nơi Broly xuất hiện, sức đánh tự tính từ HP. Giữ nguyên cơ chế tăng chỉ số và biến hình."
                    : "Chỉ chỉnh HP lúc Super Broly xuất hiện. Vị trí, sức đánh và đệ tử vẫn theo kịch bản biến hình.";
        }
        return profile.natural()
                ? "Cấu hình dạng xuất hiện đầu tiên. Các dạng biến hình và trình tự trận giữ theo cơ chế game."
                : "Máy chủ áp dụng HP và sức đánh khi triệu hồi qua quản trị. Kịch bản gốc tự quyết định lúc xuất hiện.";
    }
}
