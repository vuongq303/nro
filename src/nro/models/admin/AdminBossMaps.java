package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import nro.models.consts.ConstMap;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.MapService;
import nro.models.server.Manager;

import java.util.Comparator;
import java.util.Set;

public final class AdminBossMaps {

    private static final int CLAN_TERRITORY = 153;
    private static final Set<Integer> RESERVED_MAPS = Set.of(
            ConstMap.DAU_TRUONG,
            ConstMap.DAI_HOI_VO_THUAT,
            ConstMap.VO_DAI_HAT_MIT,
            ConstMap.DAI_HOI_VO_THUAT_113,
            ConstMap.DAI_HOI_VO_THUAT_129,
            ConstMap.VO_DAI_SIEU_CAP,
            CLAN_TERRITORY);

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
        if (map == null || map.type != ConstMap.MAP_NORMAL
                || map.mapWidth <= 0 || map.mapHeight <= 0 || map.zones == null) {
            return false;
        }
        int mapId = map.mapId;
        MapService service = MapService.gI();
        // Some event and dungeon maps are marked normal in map_template.
        return !RESERVED_MAPS.contains(mapId)
                && !service.isHome(mapId)
                && !service.isMapRiengTu(mapId)
                && !service.isMapNgucTu(mapId)
                && !service.isMapPhoBan(mapId)
                && !service.isMapBossFinal(mapId)
                && !service.isMapYardart(mapId)
                && !service.isMapSieuThanhThuy(mapId)
                && !service.isMapHuyDiet(mapId)
                && !service.isMapCadic(mapId)
                && !service.isMapBlackBallWar(mapId)
                && !service.isMapMaBu(mapId)
                && !service.isMapMabu2H(mapId);
    }

    private static boolean isUsableZone(Map map, Zone zone) {
        return zone != null && zone.map == map && zone.zoneId >= 0;
    }
}
