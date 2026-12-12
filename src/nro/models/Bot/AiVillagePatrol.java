package nro.models.Bot;

import nro.models.consts.ConstMap;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.utils.Util;

/** Local PvP ground areas, separated by the villages' homes, entrances and NPCs. */
final class AiVillagePatrol {

    private static final int SPAWN_EDGE = 88;
    private static final int PROTECTED_DISTANCE = 60;
    private static final int PACK_SIZE = 3;
    private static final int ZONE_GROUP_SIZE = 2 * PACK_SIZE;

    private static final Band[] ARU = {new Band(100, 155, 432), new Band(670, 870, 432), new Band(1030, 1140, 432)};
    private static final Band[] MOORI = {new Band(100, 225, 432), new Band(680, 780, 432), new Band(930, 1140, 432)};
    private static final Band[] KAKAROT = {new Band(100, 175, 408), new Band(665, 870, 408), new Band(1030, 1140, 408)};

    private AiVillagePatrol() {}

    static boolean isVillage(Map map) {
        return map != null && map.type == ConstMap.MAP_NORMAL && bands(map.mapId) != null;
    }

    static boolean isVillageId(int mapId) {
        return bands(mapId) != null;
    }

    static Zone admissionZone(Map map, int slot, Zone current) {
        if (map.zones.isEmpty()) {
            return null;
        }
        int first = Math.min(slot / ZONE_GROUP_SIZE, map.zones.size() - 1);
        for (int offset = 0; offset < map.zones.size(); offset++) {
            Zone candidate = map.zones.get((first + offset) % map.zones.size());
            if (candidate == current || !candidate.isFullPlayer()) {
                return candidate;
            }
        }
        return null;
    }

    static Map.Position stagingPoint(Map map, int slot) {
        Band band = patrolBand(map, slot);
        int centre = band.left + (band.right - band.left) * (slot % PACK_SIZE + 1) / (PACK_SIZE + 1);
        return findGround(map, band, centre);
    }

    static Map.Position nextPoint(Map map, int slot, int step) {
        Band band = patrolBand(map, slot);
        int width = band.right - band.left;
        int offset = Math.floorMod(slot * 29 + step * 41, width + 1);
        return findGround(map, band, band.left + offset);
    }

    private static Band patrolBand(Map map, int slot) {
        Band[] areas = bands(map.mapId);
        int pack = slot % ZONE_GROUP_SIZE / PACK_SIZE;
        int area = switch (slot / ZONE_GROUP_SIZE % 3) {
            case 0 -> 2 * pack; // Left and right, including the default zone.
            case 1 -> pack;     // Left and centre.
            default -> pack + 1; // Centre and right.
        };
        return areas[area];
    }

    private static Band[] bands(int mapId) {
        return switch (mapId) {
            case ConstMap.LANG_ARU -> ARU;
            case ConstMap.LANG_MORI -> MOORI;
            case ConstMap.LANG_KAKAROT -> KAKAROT;
            default -> null;
        };
    }

    private static Map.Position findGround(Map map, Band band, int preferred) {
        int span = band.right - band.left + 1;
        for (int step = 0; step < span; step++) {
            int x = band.left + (preferred - band.left + step) % span;
            if (x >= map.mapWidth) {
                continue;
            }
            Map.Position point = map.groundPosition(x, band.y);
            if (point.x() == x && !map.isEmptyTile(point.x(), point.y()) && isOpenPosition(map, point.x(), point.y())) {
                return point;
            }
        }
        return null;
    }

    static boolean isOpenPosition(Map map, int x, int y) {
        if (x < SPAWN_EDGE || x >= map.mapWidth - SPAWN_EDGE || !map.isInside(x, y) || !map.isPlayablePosition(x, y)) {
            return false;
        }
        for (var waypoint : map.wayPoints) {
            if (x >= waypoint.minX - PROTECTED_DISTANCE && x <= waypoint.maxX + PROTECTED_DISTANCE
                    && y >= waypoint.minY - PROTECTED_DISTANCE && y <= waypoint.maxY + PROTECTED_DISTANCE) {
                return false;
            }
        }
        for (var npc : map.npcs) {
            if (npc != null && Util.getDistance(x, y, npc.cx, npc.cy) <= PROTECTED_DISTANCE) {
                return false;
            }
        }
        return true;
    }

    private record Band(int left, int right, int y) {}
}
