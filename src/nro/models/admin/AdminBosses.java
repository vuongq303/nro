package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import nro.models.boss.AdminBossCatalog;
import nro.models.boss.Boss;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.utils.Logger;

import java.util.Locale;

final class AdminBosses {

    private AdminBosses() {
    }

    static JsonObject list() {
        JsonArray bosses = new JsonArray();
        for (var entry : AdminBossCatalog.entries()) {
            var boss = new JsonObject();
            boss.addProperty("id", entry.id());
            boss.addProperty("name", entry.name());
            boss.addProperty("mode", entry.mode().name().toLowerCase(Locale.ROOT));
            boss.addProperty("group", entry.category());
            boss.addProperty("reason", entry.reason());
            if (entry.requiredMapId() >= 0) {
                var mapIds = new JsonArray();
                mapIds.add(entry.requiredMapId());
                boss.add("mapIds", mapIds);
            }
            bosses.add(boss);
        }
        JsonObject result = new JsonObject();
        result.add("bosses", bosses);
        return result;
    }

    static JsonObject spawn(JsonObject body) {
        int bossId;
        try {
            bossId = Integer.parseInt(AdminOperations.string(body, "bossId", 11).strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Mã boss phải là số nguyên.");
        }
        var entry = AdminBossCatalog.find(bossId);
        if (entry == null) {
            throw new IllegalArgumentException("Không tìm thấy loại boss này.");
        }
        if (entry.mode() != AdminBossCatalog.Mode.ORIGINAL) {
            throw new IllegalArgumentException(entry.reason());
        }
        int mapId = AdminOperations.integer(body, "mapId", Integer.MAX_VALUE);
        if (entry.requiredMapId() >= 0 && entry.requiredMapId() != mapId) {
            throw new IllegalArgumentException(entry.reason());
        }
        int zoneId = AdminOperations.integer(body, "zoneId", Integer.MAX_VALUE);
        Zone zone = AdminBossMaps.findZone(mapId, zoneId);
        Map.Position position = resolvePosition(body, zone);
        Boss boss = BossManager.gI().spawnAdminBoss(bossId, zone, position.x(), position.y());
        int x = boss.location.x;
        int y = boss.location.y;

        Logger.log(Logger.YELLOW, "[Admin web] spawn boss " + bossId + " on map " + mapId
                + " zone " + zoneId + " at " + x + ", " + y + "\n");
        JsonObject result = new JsonObject();
        result.addProperty("message", "Đã triệu hồi " + boss.name + " tại " + zone.map.mapName + ", khu " + zoneId
                + " (X " + x + ", Y " + y + ").");
        result.addProperty("actorId", boss.id);
        result.addProperty("x", x);
        result.addProperty("y", y);
        JsonObject spawned = new JsonObject();
        spawned.addProperty("boss", boss.name);
        spawned.addProperty("actorId", boss.id);
        spawned.addProperty("mapId", mapId);
        spawned.addProperty("zoneId", zoneId);
        spawned.addProperty("x", x);
        spawned.addProperty("y", y);
        AdminOperations.recordExternal("boss.spawn", null, null, null, "Triệu hồi boss", null, spawned);
        return result;
    }

    private static Map.Position resolvePosition(JsonObject body, Zone zone) {
        Map map = zone.map;
        int maxX = Math.min(map.mapWidth - 1, Short.MAX_VALUE);
        int x = body.has("x") ? AdminOperations.integer(body, "x", Short.MAX_VALUE) : maxX / 2;
        boolean hasY = body.has("y");
        int y = hasY ? AdminOperations.integer(body, "y", Short.MAX_VALUE) : Math.min(100, map.mapHeight - 1);
        AdminBossMaps.validatePosition(zone, x, y);
        Map.Position position = hasY ? map.recoverPosition(x, y) : map.groundPosition(x, y);
        if (!hasY && map.findGroundY(position.x(), position.y()) < 0) {
            throw new IllegalArgumentException("Không tìm thấy vị trí có mặt đất phù hợp cho boss.");
        }
        return position;
    }
}
