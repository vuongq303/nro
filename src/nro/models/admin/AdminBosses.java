package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import nro.models.boss.Boss;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.utils.Logger;

final class AdminBosses {

    private AdminBosses() {
    }

    static JsonObject list() {
        JsonArray bosses = new JsonArray();
        BossManager.ADMIN_SPAWN_DATA.entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .forEach(entry -> {
                    var boss = new JsonObject();
                    boss.addProperty("id", entry.getKey());
                    boss.addProperty("name", entry.getValue().getName());
                    bosses.add(boss);
                });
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
        int mapId = AdminOperations.integer(body, "mapId", Integer.MAX_VALUE);
        int zoneId = AdminOperations.integer(body, "zoneId", Integer.MAX_VALUE);
        Zone zone = AdminBossMaps.findZone(mapId, zoneId);
        Position position = resolvePosition(body, zone);
        Boss boss = BossManager.gI().spawnAdminBoss(bossId, zone, position.x(), position.y());

        Logger.log(Logger.YELLOW, "[Admin web] spawn boss " + bossId + " on map " + mapId
                + " zone " + zoneId + " at " + position.x() + ", " + position.y() + "\n");
        JsonObject result = new JsonObject();
        result.addProperty("message", "Đã triệu hồi " + boss.name + " tại " + zone.map.mapName + ", khu " + zoneId
                + " (X " + position.x() + ", Y " + position.y() + ").");
        result.addProperty("x", position.x());
        result.addProperty("y", position.y());
        return result;
    }

    private static Position resolvePosition(JsonObject body, Zone zone) {
        Map map = zone.map;
        boolean hasX = body.has("x");
        int maxX = Math.min(map.mapWidth - 1, Short.MAX_VALUE);
        int x = hasX ? AdminOperations.integer(body, "x", Short.MAX_VALUE) : maxX / 2;
        if (body.has("y")) {
            int y = AdminOperations.integer(body, "y", Short.MAX_VALUE);
            AdminBossMaps.validatePosition(zone, x, y);
            return new Position(x, y);
        }

        AdminBossMaps.validatePosition(zone, x, 0);
        int y = findGround(map, x);
        if (y >= 0) return new Position(x, y);
        if (!hasX) {
            for (int alternate = 0; alternate <= maxX; alternate += 24) {
                y = findGround(map, alternate);
                if (y >= 0) return new Position(alternate, y);
            }
        }
        throw new IllegalArgumentException("Không tìm thấy mặt đất. Hãy chọn X khác hoặc nhập tọa độ Y.");
    }

    private static int findGround(Map map, int x) {
        int y = map.yPhysicInTop(x, Math.min(100, map.mapHeight - 1));
        if (y == 0) y = map.yPhysicInTop(x, 0);
        return y > 0 && y < map.mapHeight && y <= Short.MAX_VALUE ? y : -1;
    }

    private record Position(int x, int y) {
    }
}
