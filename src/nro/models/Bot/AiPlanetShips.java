package nro.models.Bot;

import nro.models.consts.ConstNpc;
import nro.models.map.Map;
import nro.models.map.service.MapService;
import nro.models.npc.Npc;
import nro.models.npc_list.Cargo;
import nro.models.npc_list.Cui;
import nro.models.npc_list.DrDrief;
import nro.models.player.Player;
import nro.models.utils.Util;

/** Connects ordinary waypoint routes through the native spaceport NPC menus. */
final class AiPlanetShips {

    private static final int FIRST_STATION = 24;
    private static final int SUPERMARKET = 84;

    private AiPlanetShips() {
    }

    static boolean travel(Player actor, AiCombat combat, int mapId) {
        Map from = actor.zone.map;
        Map to = MapService.gI().getMapById(mapId);
        if (to == null || from.mapId == mapId || from.planetId < 0 || from.planetId > 2
                || to.planetId < 0 || to.planetId > 2) {
            return false;
        }
        int fromStation = from.mapId == SUPERMARKET ? SUPERMARKET : FIRST_STATION + from.planetId;
        int toStation = mapId == SUPERMARKET ? SUPERMARKET : FIRST_STATION + to.planetId;
        if (fromStation == toStation) {
            return false;
        }
        if (from.mapId != fromStation) {
            return combat.travelTo(fromStation);
        }

        int menuOption = switch (fromStation) {
            case 24 -> toStation == 25 ? 0 : toStation == 26 ? 1 : 2;
            case 25 -> toStation == 24 ? 0 : toStation == 26 ? 1 : 2;
            case 26 -> toStation == 24 ? 0 : toStation == 25 ? 1 : 2;
            default -> 0; // From the supermarket, Dr. Brief returns to the actor's own planet.
        };
        for (Npc npc : from.npcs) {
            if (!isShipNpc(fromStation, npc)) {
                continue;
            }
            if (Util.getDistance(actor.location.x, actor.location.y, npc.cx, npc.cy) > 42) {
                return combat.moveTo(npc.cx, npc.cy, 36);
            }
            actor.idMark.setIndexMenu(ConstNpc.IGNORE_MENU);
            npc.openBaseMenu(actor);
            if (actor.idMark.isBaseMenu()) {
                npc.confirmMenu(actor, menuOption);
                return true;
            }
            return false;
        }
        return false;
    }

    private static boolean isShipNpc(int station, Npc npc) {
        return switch (station) {
            case 24, SUPERMARKET -> npc instanceof DrDrief;
            case 25 -> npc instanceof Cargo;
            case 26 -> npc instanceof Cui;
            default -> false;
        };
    }
}
