package nro.models.Bot;

import nro.models.consts.ConstMap;
import nro.models.consts.ConstPlayer;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.player.Player;
import nro.models.services.Service;
import nro.models.services.SkillService;
import nro.models.utils.Util;

/** Optional public flag PvP behavior in a starting village for an account-backed AI actor. */
final class AiBlackFlag {

    private static final int BLACK_FLAG = 8;
    private static final int BLUE_FLAG = 11;
    private static final int FLAG_COOLDOWN_MS = 60_000;
    private static final int ENTRY_GRACE_MS = 5_000;
    private static final int REVIVE_GRACE_MS = 8_000;
    private static final int STAGE_RETRY_MS = 8_000;
    private static final int ZONE_CHECK_MS = 20_000;
    private static final int SPAWN_EDGE = 88;
    private static final int PROTECTED_DISTANCE = 60;
    private static final int PATROL_RANGE = 22;
    private static final int PATROL_LIMIT_MS = 12_000;
    private static final int SEARCH_RANGE = 400;
    private static final int CHASE_STALL_MS = 7_000;
    private static final int RETRY_AFTER_STALL_MS = 8_000;
    private static final Arena ARU = new Arena(670, 870, 432);
    private static final Arena MOORI = new Arena(930, 1140, 432);
    private static final Arena KAKAROT = new Arena(665, 870, 408);

    private Player target;
    private Player stalledTarget;
    private long skipUntil;
    private int targetDistance;
    private int targetHp;
    private long lastProgressAt;
    private int flagToRestore = -1;
    private Zone arenaZone;
    private Map.Position patrolPoint;
    private int patrolStep;
    private long nextPatrolAt;
    private long patrolUntil;
    private long nextStageAt;
    private long nextZoneCheckAt;
    private int assignedVillage = -1;

    boolean update(Player actor, AiCombat combat, long now, int villageMapId) {
        if (!(actor.getSession() instanceof AiPlayerSession) || !ordinaryPlayer(actor)) {
            return false;
        }
        Arena arena = arenaFor(villageMapId);
        if (arena == null) {
            return false;
        }
        if (assignedVillage != villageMapId) {
            assignedVillage = villageMapId;
            arenaZone = null;
            nextStageAt = 0;
        }
        if (actor.zone != arenaZone) {
            arenaZone = actor.zone;
            target = null;
            stalledTarget = null;
            patrolPoint = null;
            nextPatrolAt = now;
            nextZoneCheckAt = now + ZONE_CHECK_MS;
        }
        if (actor.zone.map.mapId != villageMapId || !isCombatMap(actor.zone.map)) {
            combat.stopMoving();
            if (now >= nextStageAt) {
                nextStageAt = now + STAGE_RETRY_MS;
                stageAtVillage(actor, villageMapId, arena);
            }
            // The event remains the active goal while its assigned village is full.
            return true;
        }
        if (actor.cFlag != BLACK_FLAG && now - actor.idMark.getLastTimeChangeFlag() >= FLAG_COOLDOWN_MS) {
            int previousFlag = actor.cFlag;
            Service.gI().chooseFlag(actor, BLACK_FLAG);
            if (actor.cFlag == BLACK_FLAG && flagToRestore < 0) {
                flagToRestore = previousFlag;
            }
        }
        if (actor.cFlag == BLACK_FLAG && pursue(actor, combat, now)) {
            return true;
        }
        if (actor.cFlag == BLACK_FLAG && now >= nextZoneCheckAt) {
            nextZoneCheckAt = now + ZONE_CHECK_MS;
            if (visitActiveZone(actor, combat)) {
                return true;
            }
        }
        patrol(actor, combat, now, arena);
        return true;
    }

    void disable(Player actor) {
        if (flagToRestore >= 0 && actor.getSession() instanceof AiPlayerSession && actor.cFlag == BLACK_FLAG
                && actor.zone != null && actor.idMark != null && !actor.beforeDispose) {
            Service.gI().changeFlag(actor, flagToRestore);
        }
        flagToRestore = -1;
        target = null;
        stalledTarget = null;
        arenaZone = null;
        patrolPoint = null;
        patrolStep = 0;
        nextPatrolAt = 0;
        patrolUntil = 0;
        nextStageAt = 0;
        nextZoneCheckAt = 0;
        assignedVillage = -1;
    }

    static boolean canFight(Player actor, Player opponent) {
        return canFight(actor, opponent, System.currentTimeMillis());
    }

    private static boolean canFight(Player actor, Player opponent, long now) {
        return actor != null && actor.getSession() instanceof AiPlayerSession && actor.cFlag == BLACK_FLAG
                && ordinaryPlayer(actor) && isCombatMap(actor.zone.map) && awayFromSpawn(actor, now)
                && eligibleOpponent(actor, opponent, actor.zone, now)
                && SkillService.gI().canAttackPlayer(actor, opponent);
    }

    private boolean pursue(Player actor, AiCombat combat, long now) {
        if (!canFight(actor, target, now) || Util.getDistance(actor, target) > SEARCH_RANGE) {
            Player previous = target;
            target = nearestOpponent(actor, now);
            if (target == null) {
                if (previous != null) {
                    combat.stopMoving();
                }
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
        combat.stopMoving();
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
        return other != actor && flagParticipant(other, zone) && awayFromSpawn(other, now);
    }

    private static boolean flagParticipant(Player actor, Zone zone) {
        return ordinaryPlayer(actor) && actor.zone == zone
                && (actor.cFlag >= 1 && actor.cFlag <= BLACK_FLAG || actor.cFlag == BLUE_FLAG);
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

    private static boolean isCombatMap(Map map) {
        return map != null && map.type == ConstMap.MAP_NORMAL && arenaFor(map.mapId) != null;
    }

    private static Arena arenaFor(int mapId) {
        return switch (mapId) {
            case ConstMap.LANG_ARU -> ARU;
            case ConstMap.LANG_MORI -> MOORI;
            case ConstMap.LANG_KAKAROT -> KAKAROT;
            default -> null;
        };
    }

    private static void stageAtVillage(Player actor, int villageMapId, Arena arena) {
        Map map = MapService.gI().getMapById(villageMapId);
        if (!isCombatMap(map)) {
            return;
        }
        Zone zone = selectZone(map, null);
        if (zone == null) {
            return;
        }
        Map.Position arrival = arenaPoint(map, arena, zone.getNumOfPlayers());
        if (arrival != null) {
            // All three races can join this opted-in event even before unlocking the spaceport.
            // The regular map transfer still checks admission and reserves a real zone slot.
            ChangeMapService.gI().changeMap(actor, zone, arrival.x(), arrival.y());
        }
    }

    private static Zone selectZone(Map map, Zone excluded) {
        Zone best = null;
        int bestParticipants = -1;
        int bestResidents = -1;
        for (Zone zone : map.zones) {
            if (zone == excluded || zone.isFullPlayer()) {
                continue;
            }
            int participants = countParticipants(zone);
            int residents = zone.getNumOfPlayers();
            if (best == null || participants > bestParticipants || participants == bestParticipants
                    && (residents > bestResidents || residents == bestResidents && zone.zoneId < best.zoneId)) {
                best = zone;
                bestParticipants = participants;
                bestResidents = residents;
            }
        }
        return best;
    }

    private static int countParticipants(Zone zone) {
        int count = 0;
        for (Player actor : zone.getPlayers()) {
            if (flagParticipant(actor, zone)) {
                count++;
            }
        }
        return count;
    }

    private static boolean visitActiveZone(Player actor, AiCombat combat) {
        Zone current = actor.zone;
        if (countParticipants(current) > 1) {
            return false;
        }
        Zone selected = selectZone(current.map, current);
        if (selected == null || countParticipants(selected) == 0) {
            return false;
        }
        combat.stopMoving();
        ChangeMapService.gI().changeZone(actor, selected.zoneId);
        return actor.zone != current;
    }

    private void patrol(Player actor, AiCombat combat, long now, Arena arena) {
        if (patrolPoint == null && now >= nextPatrolAt) {
            patrolPoint = arenaPoint(actor.zone.map, arena, actor.id + patrolStep++);
            patrolUntil = now + PATROL_LIMIT_MS;
        }
        if (patrolPoint != null) {
            if (now >= patrolUntil) {
                combat.stopMoving();
            } else if (combat.moveTo(patrolPoint.x(), patrolPoint.y(), PATROL_RANGE)) {
                return;
            }
        }
        patrolPoint = null;
        if (now >= nextPatrolAt) {
            nextPatrolAt = now + 3_000;
        }
    }

    private static Map.Position arenaPoint(Map map, Arena arena, long ordinal) {
        int span = arena.right() - arena.left() + 1;
        int offset = Math.floorMod(ordinal * 37, span);
        for (int step = 0; step < span; step++) {
            int x = arena.left() + (offset + step) % span;
            if (x >= map.mapWidth) {
                continue;
            }
            Map.Position point = map.groundPosition(x, arena.groundY());
            if (point.x() == x && isOpenPosition(map, point.x(), point.y())) {
                return point;
            }
        }
        return null;
    }

    private record Arena(int left, int right, int groundY) {}
}
