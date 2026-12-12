package nro.models.Bot;

import java.util.concurrent.ThreadLocalRandom;
import nro.models.consts.ConstMap;
import nro.models.consts.ConstPlayer;
import nro.models.consts.ConstTask;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.player.Player;
import nro.models.services.Service;
import nro.models.services.SkillService;
import nro.models.services.TaskService;
import nro.models.utils.Util;

/** Optional public flag PvP behavior for an account-backed AI actor. */
final class AiBlackFlag {

    private static final int BLACK_FLAG = 8;
    private static final int BLUE_FLAG = 11;
    private static final int FLAG_COOLDOWN_MS = 60_000;
    private static final int ENTRY_GRACE_MS = 5_000;
    private static final int REVIVE_GRACE_MS = 8_000;
    private static final int SPAWN_EDGE = 88;
    private static final int WAYPOINT_CLEARANCE = 60;
    private static final int PATROL_RANGE = 22;
    private static final int SEARCH_RANGE = 400;
    private static final int CHASE_STALL_MS = 7_000;
    private static final int RETRY_AFTER_STALL_MS = 8_000;
    private static final int TRIP_LIMIT_MS = 40_000;
    private static final int[] ENTRY_MAPS = {
        ConstMap.DOI_HOA_CUC, ConstMap.DOI_NAM_TIM, ConstMap.DOI_HOANG
    };

    private Player target;
    private Player stalledTarget;
    private long skipUntil;
    private int targetDistance;
    private int targetHp;
    private long lastProgressAt;
    private boolean raisedFlag;
    private Zone patrolZone;
    private Map.Position patrolPoint;
    private int currentMap = -1;
    private int previousMap = -1;
    private int destination = -1;
    private long tripDeadline;
    private long nextMapChoiceAt;
    private long nextZoneChoiceAt;

    boolean update(Player actor, AiCombat combat, long now) {
        if (!(actor.getSession() instanceof AiPlayerSession) || !ordinaryPlayer(actor)) {
            return false;
        }
        Map map = actor.zone.map;
        rememberMap(map, now);
        if (!isCombatMap(map)) {
            return enterCombatMap(actor, combat, now);
        }
        if (actor.cFlag != BLACK_FLAG && now - actor.idMark.getLastTimeChangeFlag() >= FLAG_COOLDOWN_MS) {
            Service.gI().chooseFlag(actor, BLACK_FLAG);
            raisedFlag |= actor.cFlag == BLACK_FLAG;
        }
        if (actor.cFlag == BLACK_FLAG && pursue(actor, combat, now)) {
            return true;
        }
        if (destination >= 0 && travel(combat, now)) {
            return true;
        }
        if (now >= nextMapChoiceAt) {
            nextMapChoiceAt = now + delay(28_000, 52_000);
            if (planNeighbor(actor, map, now) && travel(combat, now)) {
                return true;
            }
        }
        if (actor.cFlag == BLACK_FLAG && now >= nextZoneChoiceAt) {
            nextZoneChoiceAt = now + delay(18_000, 31_000);
            if (visitActiveZone(actor, now)) {
                return true;
            }
        }
        // Early characters still need their native quest chain to open the rest of the patrol routes.
        return TaskService.gI().getIdTask(actor) >= ConstTask.TASK_7_0 && patrol(actor, combat);
    }

    void disable(Player actor) {
        if (raisedFlag && actor.getSession() instanceof AiPlayerSession && actor.cFlag == BLACK_FLAG && actor.zone != null
                && actor.idMark != null && !actor.beforeDispose) {
            Service.gI().changeFlag(actor, 0);
        }
        raisedFlag = false;
        target = null;
        stalledTarget = null;
        patrolZone = null;
        patrolPoint = null;
        currentMap = -1;
        previousMap = -1;
        destination = -1;
        nextMapChoiceAt = 0;
        nextZoneChoiceAt = 0;
    }

    static boolean canFight(Player actor, Player opponent) {
        return canFight(actor, opponent, System.currentTimeMillis());
    }

    private static boolean canFight(Player actor, Player opponent, long now) {
        if (actor == null || !(actor.getSession() instanceof AiPlayerSession) || actor.cFlag != BLACK_FLAG
                || !ordinaryPlayer(actor) || !isCombatMap(actor.zone.map) || !awayFromSpawn(actor, now)
                || !eligibleOpponent(actor, opponent, actor.zone, now)) {
            return false;
        }
        return SkillService.gI().canAttackPlayer(actor, opponent);
    }

    private boolean pursue(Player actor, AiCombat combat, long now) {
        if (!canFight(actor, target, now) || Util.getDistance(actor, target) > SEARCH_RANGE) {
            target = nearestOpponent(actor, now);
            if (target == null) {
                return false;
            }
            targetDistance = Util.getDistance(actor, target);
            targetHp = target.nPoint.hp;
            lastProgressAt = now;
        }
        int distance = Util.getDistance(actor, target);
        if (distance + 5 <= targetDistance || target.nPoint.hp < targetHp) {
            targetDistance = distance;
            targetHp = target.nPoint.hp;
            lastProgressAt = now;
        }
        if (now - lastProgressAt <= CHASE_STALL_MS && combat.attack(target)) {
            return true;
        }
        stalledTarget = target;
        skipUntil = now + RETRY_AFTER_STALL_MS;
        target = null;
        return false;
    }

    private Player nearestOpponent(Player actor, long now) {
        if (!awayFromSpawn(actor, now)) {
            return null;
        }
        Player closest = null;
        int bestDistance = SEARCH_RANGE + 1;
        for (Player other : actor.zone.getPlayers()) {
            if (!eligibleOpponent(actor, other, actor.zone, now) || other == stalledTarget && now < skipUntil) {
                continue;
            }
            int distance = Util.getDistance(actor, other);
            if (distance < bestDistance && SkillService.gI().canAttackPlayer(actor, other)) {
                closest = other;
                bestDistance = distance;
            }
        }
        return closest;
    }

    private static boolean eligibleOpponent(Player actor, Player other, Zone zone, long now) {
        return other != actor && ordinaryPlayer(other) && other.zone == zone
                && (other.cFlag >= 1 && other.cFlag <= BLACK_FLAG || other.cFlag == BLUE_FLAG)
                && awayFromSpawn(other, now);
    }

    private static boolean ordinaryPlayer(Player actor) {
        return actor != null && actor.isPl() && actor.zone != null && actor.location != null && actor.nPoint != null
                && actor.idMark != null && actor.getSession() != null && actor.getSession().isConnected()
                && !actor.beforeDispose && !actor.isDie() && actor.pvp == null && actor.idNRNM == -1
                && actor.typePk == ConstPlayer.NON_PK;
    }

    private static boolean awayFromSpawn(Player actor, long now) {
        return now - actor.timeChangeZone >= ENTRY_GRACE_MS && now - actor.lastTimeRevived >= REVIVE_GRACE_MS
                && isOpenPosition(actor.zone.map, actor.location.x, actor.location.y);
    }

    private static boolean isOpenPosition(Map map, int x, int y) {
        if (x < SPAWN_EDGE || x >= map.mapWidth - SPAWN_EDGE || !map.isInside(x, y) || !map.isPlayablePosition(x, y)) {
            return false;
        }
        for (var waypoint : map.wayPoints) {
            if (x >= waypoint.minX - WAYPOINT_CLEARANCE && x <= waypoint.maxX + WAYPOINT_CLEARANCE
                    && y >= waypoint.minY - WAYPOINT_CLEARANCE && y <= waypoint.maxY + WAYPOINT_CLEARANCE) {
                return false;
            }
        }
        for (var npc : map.npcs) {
            if (npc != null && Util.getDistance(x, y, npc.cx, npc.cy) <= WAYPOINT_CLEARANCE) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCombatMap(Map map) {
        if (map.type != ConstMap.MAP_NORMAL) {
            return false;
        }
        int id = map.mapId;
        return id >= ConstMap.DOI_HOA_CUC && id <= ConstMap.DONG_KARIN
                || id >= ConstMap.DOI_NAM_TIM && id <= ConstMap.DAO_GURU
                || id >= ConstMap.DOI_HOANG && id <= ConstMap.VACH_NUI_DEN
                || id >= ConstMap.RUNG_BAMBOO && id <= ConstMap.BO_VUC_DEN;
    }

    private void rememberMap(Map map, long now) {
        if (currentMap != map.mapId) {
            previousMap = currentMap;
            currentMap = map.mapId;
            nextMapChoiceAt = isCombatMap(map) ? now + delay(28_000, 52_000) : now;
            nextZoneChoiceAt = now + delay(8_000, 18_000);
            if (destination == currentMap) {
                destination = -1;
            }
        }
    }

    private boolean enterCombatMap(Player actor, AiCombat combat, long now) {
        int mapPlanet = actor.zone.map.planetId;
        int planet = mapPlanet >= 0 && mapPlanet < ENTRY_MAPS.length ? mapPlanet : actor.gender;
        if (planet < 0 || planet >= ENTRY_MAPS.length) {
            return false;
        }
        if (destination < 0 && now >= nextMapChoiceAt) {
            destination = ENTRY_MAPS[planet];
            tripDeadline = now + TRIP_LIMIT_MS;
        }
        return destination >= 0 && travel(combat, now);
    }

    private boolean planNeighbor(Player actor, Map map, long now) {
        int chosen = -1;
        int neighbors = 0;
        int back = -1;
        for (var exit : map.wayPoints) {
            var next = MapService.gI().getMapById(exit.goMap);
            if (next == null || !isCombatMap(next) || next == map || !joinable(actor, next)) {
                continue;
            }
            if (next.mapId == previousMap) {
                back = next.mapId;
            } else if (ThreadLocalRandom.current().nextInt(++neighbors) == 0) {
                chosen = next.mapId;
            }
        }
        destination = chosen >= 0 ? chosen : back;
        tripDeadline = now + TRIP_LIMIT_MS;
        return destination >= 0;
    }

    private static boolean joinable(Player actor, Map map) {
        for (Zone zone : map.zones) {
            if (!zone.isFullPlayer() && ChangeMapService.gI().checkMapCanJoin(actor, zone) == zone) {
                return true;
            }
        }
        return false;
    }

    private boolean travel(AiCombat combat, long now) {
        if (now < tripDeadline && combat.travelTo(destination)) {
            return true;
        }
        destination = -1;
        nextMapChoiceAt = now + delay(4_000, 7_000);
        return false;
    }

    private boolean visitActiveZone(Player actor, long now) {
        Zone current = actor.zone;
        Zone selected = null;
        int candidates = 0;
        for (Zone zone : current.map.zones) {
            if (zone == current || zone.isFullPlayer() || !zone.getPlayers().stream()
                    .anyMatch(other -> eligibleOpponent(actor, other, zone, now))) {
                continue;
            }
            if (ThreadLocalRandom.current().nextInt(++candidates) == 0) {
                selected = zone;
            }
        }
        if (selected != null) {
            ChangeMapService.gI().changeZone(actor, selected.zoneId);
        }
        return actor.zone != current;
    }

    private boolean patrol(Player actor, AiCombat combat) {
        Zone zone = actor.zone;
        Map map = zone.map;
        if (patrolZone != zone || patrolPoint == null
                || Util.getDistance(actor.location.x, actor.location.y, patrolPoint.x(), patrolPoint.y()) <= PATROL_RANGE) {
            patrolZone = zone;
            patrolPoint = findPatrolPoint(actor, map);
        }
        if (patrolPoint != null && combat.moveTo(patrolPoint.x(), patrolPoint.y(), PATROL_RANGE)) {
            return true;
        }
        patrolPoint = null;
        return false;
    }

    private static Map.Position findPatrolPoint(Player actor, Map map) {
        for (int attempt = 0; attempt < 6; attempt++) {
            int offset = delay(100, 260) * (ThreadLocalRandom.current().nextBoolean() ? 1 : -1);
            int x = Math.max(SPAWN_EDGE, Math.min(map.mapWidth - SPAWN_EDGE - 1, actor.location.x + offset));
            int y = map.findGroundY(x, actor.location.y - 60);
            if (y >= 0 && Math.abs(x - actor.location.x) >= 65 && isOpenPosition(map, x, y)) {
                return new Map.Position(x, y);
            }
        }
        return null;
    }

    private static int delay(int min, int max) {
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }
}
