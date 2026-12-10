package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.MapService;
import nro.models.server.Manager;

import java.util.Comparator;

public final class AdminBossMaps {

    private AdminBossMaps() {
    }

    public static JsonObject list() {
        JsonArray maps = new JsonArray();
        Manager.MAPS.stream()
                .filter(AdminBossMaps::isPublicMap)
                .sorted(Comparator.comparingInt(map -> map.mapId))
                .forEach(map -> addMap(maps, map));
        JsonObject result = new JsonObject();
        result.add("maps", maps);
        return result;
    }

    private static void addMap(JsonArray maps, Map map) {
        JsonArray zones = new JsonArray();
        map.zones.stream()
                .filter(zone -> isUsableZone(map, zone))
                .sorted(Comparator.comparingInt(zone -> zone.zoneId))
                .forEach(zone -> {
                    JsonObject entry = new JsonObject();
                    entry.addProperty("id", zone.zoneId);
                    entry.addProperty("players", zone.getNumOfPlayers());
                    zones.add(entry);
                });
        if (zones.size() == 0) {
            return;
        }
        JsonObject entry = new JsonObject();
        entry.addProperty("id", map.mapId);
        entry.addProperty("name", map.mapName);
        entry.addProperty("width", map.mapWidth);
        entry.addProperty("height", map.mapHeight);
        entry.add("zones", zones);
        maps.add(entry);
    }

    public static Zone findZone(int mapId, int zoneId) {
        Map map = MapService.gI().getMapById(mapId);
        if (map == null) {
            throw new IllegalArgumentException("Không tìm thấy bản đồ " + mapId + ".");
        }
        if (!isPublicMap(map)) {
            throw new IllegalArgumentException("Không thể đặt boss tại bản đồ " + mapId + ".");
        }
        for (Zone zone : map.zones) {
            if (isUsableZone(map, zone) && zone.zoneId == zoneId) {
                return zone;
            }
        }
        throw new IllegalArgumentException("Không tìm thấy khu " + zoneId + " trong bản đồ " + mapId + ".");
    }

    public static void validatePosition(Zone zone, int x, int y) {
        Map map = zone.map;
        if (x < 0 || x >= map.mapWidth || y < 0 || y >= map.mapHeight) {
            throw new IllegalArgumentException("Tọa độ phải nằm trong bản đồ: X từ 0 đến "
                    + (map.mapWidth - 1) + ", Y từ 0 đến " + (map.mapHeight - 1) + ".");
        }
    }

    private static boolean isPublicMap(Map map) {
        return BossManager.isAdminSpawnMapAllowed(map) && map.zones != null;
    }

    private static boolean isUsableZone(Map map, Zone zone) {
        return zone != null && zone.map == map && zone.zoneId >= 0;
    }
}
