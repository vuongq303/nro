package nro.models.Bot;

import nro.models.consts.ConstPlayer;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.player.Player;
import nro.models.services.Service;
import nro.models.utils.Util;

/** Optional village PvP behavior for account-backed AI players. */
public final class AiBlackFlag {

    private static final int BLACK_FLAG = 8;
    private static final int FLAG_COOLDOWN_MS = 60_000;
    private static final int ENTRY_GRACE_MS = 5_000;
    private static final int REVIVE_GRACE_MS = 8_000;
    private static final int STAGE_RETRY_MS = 8_000;
    private static final int PRIMARY_RECHECK_MS = 15_000;
    private static final int QUIET_RECHECK_MS = 8_000;
    private static final int PATROL_RANGE = 22;
    private static final int PATROL_LIMIT_MS = 12_000;
    private static final int SEARCH_RANGE = 220;
    private static final int HUMAN_SEARCH_RANGE = 320;
    private static final int MAX_HUMAN_PURSUERS = 2;
    private static final int ATTACKER_PRESSURE = 210;
    private static final int TARGET_REVIEW_MS = 2_200;
    private static final int CHASE_STALL_MS = 7_000;
    private static final int RETRY_AFTER_STALL_MS = 8_000;

    private Player target;
    private Player stalledTarget;
    private long skipUntil;
    private int targetDistance;
    private int targetHp;
    private long lastProgressAt;
    private long nextTargetReviewAt;
    private int flagToRestore = -1;
    private Zone arenaZone;
    private Map.Position patrolPoint;
    private int patrolStep;
    private long nextPatrolAt;
    private long patrolUntil;
    private long nextStageAt;
    private long nextPrimaryCheckAt;
    private long walkToStartUntil;
    private long lastEngagementAt;
    private int lastObservedHp;
    private int assignedVillage = -1;
    private int assignedZone = -1;
    private int assignedSlot = -1;

    boolean update(Player actor, AiCombat combat, long now, int villageMapId, int preferredZone, int slotWithinZone) {
        if (!ordinaryPlayer(actor) || !(actor.getSession() instanceof AiPlayerSession session)
                || !session.isVillagePvp() || session.getVillagePvpMap() != villageMapId
                || !AiVillagePatrol.isVillageId(villageMapId)
                || preferredZone < 0 || slotWithinZone < 0) {
            releaseTarget(actor);
            return false;
        }
        if (assignedVillage != villageMapId || assignedZone != preferredZone || assignedSlot != slotWithinZone) {
            assignedVillage = villageMapId;
            assignedZone = preferredZone;
            assignedSlot = slotWithinZone;
            arenaZone = null;
            nextStageAt = 0;
        }
        if (actor.zone != arenaZone) {
            releaseTarget(actor);
            stalledTarget = null;
            patrolPoint = null;
            nextPatrolAt = 0;
            walkToStartUntil = 0;
            if (now >= nextStageAt) {
                nextStageAt = now + STAGE_RETRY_MS;
                stage(actor, combat, now);
            }
            // Wait for a seat in the assigned village without resuming ordinary map travel.
            return true;
        }
        if (actor.nPoint.hp < lastObservedHp) {
            lastEngagementAt = now;
        }
        lastObservedHp = actor.nPoint.hp;
        if (actor.cFlag != BLACK_FLAG && now - actor.idMark.getLastTimeChangeFlag() >= FLAG_COOLDOWN_MS) {
            int previousFlag = actor.cFlag;
            Service.gI().chooseFlag(actor, BLACK_FLAG);
            if (actor.cFlag == BLACK_FLAG && flagToRestore < 0) {
                flagToRestore = previousFlag;
            }
        }
        if (isReadyVillageBot(actor, now) && pursue(actor, combat, now)) {
            return true;
        }
        releaseTarget(actor);
        if (walkToStartUntil != 0) {
            Map.Position start = AiVillagePatrol.stagingPoint(actor.zone.map, assignedSlot);
            if (now < walkToStartUntil && start != null && combat.moveTo(start.x(), start.y(), PATROL_RANGE)) {
                return true;
            }
            walkToStartUntil = 0;
        }
        if (!returnToPrimary(actor, combat, now)) {
            patrol(actor, combat, now);
        }
        return true;
    }

    void disable(Player actor) {
        if (flagToRestore >= 0 && actor.getSession() instanceof AiPlayerSession && actor.cFlag == BLACK_FLAG
                && actor.zone != null && actor.idMark != null && !actor.beforeDispose) {
            Service.gI().changeFlag(actor, flagToRestore);
        }
        releaseTarget(actor);
        flagToRestore = -1;
        stalledTarget = null;
        arenaZone = null;
        patrolPoint = null;
        patrolStep = 0;
        nextPatrolAt = 0;
        patrolUntil = 0;
        nextStageAt = 0;
        nextPrimaryCheckAt = 0;
        walkToStartUntil = 0;
        lastEngagementAt = 0;
        lastObservedHp = 0;
        assignedVillage = -1;
        assignedZone = -1;
        assignedSlot = -1;
    }

    static boolean canRaisePk(Player actor) {
        return canRaisePk(actor, System.currentTimeMillis());
    }

    private static boolean canRaisePk(Player actor, long now) {
        return isReadyVillageBot(actor, now) && isOpenPosition(actor);
    }

    public static boolean canFight(Player actor, Player opponent) {
        long now = System.currentTimeMillis();
        return isReadyVillageBot(actor, now) && eligibleOpponent(actor, opponent, now);
    }

    private static boolean isReadyVillageBot(Player actor, long now) {
        return ordinaryPlayer(actor) && actor.cFlag == BLACK_FLAG && actor.getSession() instanceof AiPlayerSession session
                && session.isVillagePvp() && session.getVillagePvpMap() == actor.zone.map.mapId
                && AiVillagePatrol.isVillage(actor.zone.map) && readyPosition(actor, now);
    }

    private static boolean eligibleOpponent(Player actor, Player opponent, long now) {
        if (opponent == actor || !ordinaryPlayer(opponent) || opponent.zone != actor.zone || !readyPosition(opponent, now)) {
            return false;
        }
        // A player who chooses a flag can engage the black-flag bot near a village entrance or NPC.
        if (isHuman(opponent) && opponent.cFlag > 0) {
            return true;
        }
        return actor.typePk == ConstPlayer.PK_ALL && isOpenPosition(actor) && isOpenPosition(opponent);
    }

    private static boolean ordinaryPlayer(Player actor) {
        return actor != null && actor.isPl() && actor.zone != null && actor.zone.map != null && actor.location != null
                && actor.nPoint != null && actor.nPoint.hp > 0 && actor.idMark != null
                && actor.getSession() != null && actor.getSession().isConnected()
                && !actor.beforeDispose && actor.pvp == null && actor.idNRNM == -1
                && (actor.typePk == ConstPlayer.NON_PK || actor.typePk == ConstPlayer.PK_ALL);
    }

    private static boolean readyPosition(Player actor, long now) {
        return now - actor.timeChangeZone >= ENTRY_GRACE_MS && now - actor.lastTimeRevived >= REVIVE_GRACE_MS
                && actor.zone.map.isInside(actor.location.x, actor.location.y)
                && actor.zone.map.isPlayablePosition(actor.location.x, actor.location.y);
    }

    private static boolean isOpenPosition(Player actor) {
        return AiVillagePatrol.isOpenPosition(actor.zone.map, actor.location.x, actor.location.y);
    }

    private static boolean isHuman(Player player) {
        return !(player.getSession() instanceof AiPlayerSession);
    }

    private void stage(Player actor, AiCombat combat, long now) {
        combat.stopMoving();
        Map map = MapService.gI().getMapById(assignedVillage);
        if (!AiVillagePatrol.isVillage(map)) {
            return;
        }
        Zone destination = AiVillagePatrol.admissionZone(map, assignedZone, actor.zone);
        if (destination == null) {
            return;
        }
        if (destination == actor.zone) {
            // A bot already in its planned zone walks out of the previous crowd.
            enterArena(actor, now);
            walkToStartUntil = now + PATROL_LIMIT_MS;
            return;
        }
        transferToArena(actor, destination, now);
    }

    private boolean returnToPrimary(Player actor, AiCombat combat, long now) {
        if (actor.zone.zoneId == assignedZone || now < nextPrimaryCheckAt) {
            return false;
        }
        schedulePrimaryCheck(actor, now);
        if (now - lastEngagementAt < QUIET_RECHECK_MS || !canRaisePk(actor, now)
                || actor.effectSkill == null || actor.effectSkill.isHaveEffectSkill()
                || actor.newSkill != null && actor.newSkill.isStartSkillSpecial
                || AiPvpTargets.pressure(actor, actor, now) > 0) {
            return false;
        }
        Zone destination = AiVillagePatrol.openPrimaryZone(actor.zone.map, assignedZone, actor.zone);
        if (destination == null) {
            return false;
        }
        combat.stopMoving();
        return transferToArena(actor, destination, now);
    }

    private boolean transferToArena(Player actor, Zone destination, long now) {
        Map.Position arrival = AiVillagePatrol.stagingPoint(destination.map, assignedSlot);
        if (arrival != null) {
            // Staging is an explicit feature of the opted-in event. Native transfer still
            // checks map admission, validates geometry, and reserves a real zone slot.
            ChangeMapService.gI().changeMap(actor, destination, arrival.x(), arrival.y());
            if (actor.zone == destination) {
                enterArena(actor, now);
                return true;
            }
        }
        return false;
    }

    private void enterArena(Player actor, long now) {
        arenaZone = actor.zone;
        patrolPoint = null;
        nextPatrolAt = 0;
        lastObservedHp = actor.nPoint.hp;
        lastEngagementAt = now;
        schedulePrimaryCheck(actor, now);
    }

    private void schedulePrimaryCheck(Player actor, long now) {
        nextPrimaryCheckAt = now + PRIMARY_RECHECK_MS + Math.floorMod(actor.id, 4_000L);
    }

    private boolean pursue(Player actor, AiCombat combat, long now) {
        boolean validTarget = eligibleOpponent(actor, target, now) && Util.getDistance(actor, target) <= searchRange(target);
        if (!validTarget || now >= nextTargetReviewAt) {
            Player choice = nearestOpponent(actor, now);
            nextTargetReviewAt = now + TARGET_REVIEW_MS;
            if (choice != target) {
                if (target != null) {
                    releaseTarget(actor);
                }
                target = choice;
                if (choice != null) {
                    targetDistance = Util.getDistance(actor, choice);
                    targetHp = choice.nPoint.hp;
                    lastProgressAt = now;
                } else {
                    combat.stopMoving();
                }
            }
        }
        if (target == null) {
            return false;
        }
        int distance = Util.getDistance(actor, target);
        if (distance + 5 <= targetDistance || target.nPoint.hp < targetHp) {
            targetDistance = distance;
            targetHp = target.nPoint.hp;
            lastProgressAt = now;
        }
        if (now - lastProgressAt <= CHASE_STALL_MS && combat.attack(target)) {
            AiPvpTargets.track(actor, target, now);
            lastEngagementAt = now;
            return true;
        }
        stalledTarget = target;
        skipUntil = now + RETRY_AFTER_STALL_MS;
        releaseTarget(actor);
        combat.stopMoving();
        return false;
    }

    private Player nearestOpponent(Player actor, long now) {
        Player best = null;
        boolean bestIsHuman = false;
        int bestScore = Integer.MAX_VALUE;
        for (Player other : actor.zone.getPlayers()) {
            if (!eligibleOpponent(actor, other, now) || other == stalledTarget && now < skipUntil) {
                continue;
            }
            int distance = Util.getDistance(actor, other);
            if (distance > searchRange(other)) {
                continue;
            }
            boolean human = isHuman(other);
            int pressure = AiPvpTargets.pressure(actor, other, now);
            if (human && pressure >= MAX_HUMAN_PURSUERS) {
                continue;
            }
            int score = distance + ATTACKER_PRESSURE * pressure;
            if (best == null || (human && !bestIsHuman)
                    || (human == bestIsHuman && (score < bestScore || score == bestScore && other.id < best.id))) {
                best = other;
                bestIsHuman = human;
                bestScore = score;
            }
        }
        return best;
    }

    private static int searchRange(Player opponent) {
        return isHuman(opponent) ? HUMAN_SEARCH_RANGE : SEARCH_RANGE;
    }

    void renewPursuit(Player actor, long now) {
        if (target != null && isHuman(target) && isReadyVillageBot(actor, now) && eligibleOpponent(actor, target, now)
                && Util.getDistance(actor, target) <= searchRange(target)) {
            AiPvpTargets.track(actor, target, now);
        }
    }

    private void releaseTarget(Player actor) {
        if (target != null) {
            AiPvpTargets.release(actor);
            target = null;
        }
    }

    private void patrol(Player actor, AiCombat combat, long now) {
        if (patrolPoint == null && now >= nextPatrolAt) {
            patrolPoint = AiVillagePatrol.nextPoint(actor.zone.map, assignedSlot, patrolStep++);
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
}
