package nro.models.Bot;

import nro.models.consts.ConstMap;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.MapService;
import nro.models.utils.Util;

/** Local PvP ground areas, separated by the villages' homes, entrances and NPCs. */
final class AiVillagePatrol {

    private static final int SPAWN_EDGE = 88;
    private static final int PROTECTED_DISTANCE = 60;
    private static final int PRIMARY_ZONES = 2;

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

    static int[] botSeatsByZone(int villageMapId) {
        Map map = MapService.gI().getMapById(villageMapId);
        if (!isVillage(map)) {
            return new int[0];
        }
        int[] seats = new int[map.zones.size()];
        for (int i = 0; i < seats.length; i++) {
            seats[i] = botSeats(map.zones.get(i), i);
        }
        return seats;
    }

    static Zone admissionZone(Map map, int preferredIndex, Zone current) {
        if (preferredIndex >= 0 && preferredIndex < map.zones.size()) {
            Zone preferred = map.zones.get(preferredIndex);
            if (preferred == current || canAdmit(preferred, preferredIndex)) {
                return preferred;
            }
        }
        // The first two entries are the primary village zones; try overflow only after them.
        for (int i = 0; i < map.zones.size(); i++) {
            Zone candidate = map.zones.get(i);
            if (i != preferredIndex && (candidate == current || canAdmit(candidate, i))) {
                return candidate;
            }
        }
        return null;
    }

    static Zone openPrimaryZone(Map map, int preferredIndex, Zone current) {
        if (preferredIndex < 0 || preferredIndex >= PRIMARY_ZONES || preferredIndex >= map.zones.size()) {
            return null;
        }
        Zone preferred = map.zones.get(preferredIndex);
        return preferred != current && canAdmit(preferred, preferredIndex) ? preferred : null;
    }

    private static boolean canAdmit(Zone zone, int index) {
        return !zone.isFullPlayer() && zone.getNumOfPlayers() < botSeats(zone, index);
    }

    private static int botSeats(Zone zone, int index) {
        return Math.max(0, zone.maxPlayer - (index < PRIMARY_ZONES ? 1 : 0));
    }

    static Map.Position stagingPoint(Map map, int slot) {
        Band band = patrolBand(map, slot);
        int seat = slot / 3;
        int width = band.right - band.left;
        int offset = seat < 4 ? width * (seat + 1) / 5 : Math.floorMod(seat * 37, width + 1);
        int centre = band.left + offset;
        return findGround(map, band, centre);
    }

    static Map.Position nextPoint(Map map, int slot, int step) {
        Band band = patrolBand(map, slot);
        int width = band.right - band.left;
        int offset = Math.floorMod(slot * 29 + step * 41, width + 1);
        return findGround(map, band, band.left + offset);
    }

    private static Band patrolBand(Map map, int slot) {
        return bands(map.mapId)[Math.floorMod(slot + slot / 3, 3)];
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
