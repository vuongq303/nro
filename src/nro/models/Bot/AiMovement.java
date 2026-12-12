package nro.models.Bot;

import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.player.Player;
import nro.models.services.PlayerService;

/** Advances a current AI destination in small native movement steps between decisions. */
final class AiMovement {

    private static final int STEP_INTERVAL_MS = 140;
    private static final int INTENT_LIFETIME_MS = 3_300;
    private static final int BLOCKED_RETRY_MS = 2_500;
    private static final int MAX_FAILED_STEPS = 3;
    private static final int MAX_STEP = 48;
    private static final int MAX_WALK_HEIGHT = 24;

    private final Player actor;
    private Goal goal;
    private Goal blockedGoal;
    private long nextStep;
    private long expires;
    private long blockedUntil;
    private int failedSteps;
    private boolean requested;

    private record Goal(Zone zone, long transferTime, int x, int y, int range) {}

    AiMovement(Player actor) {
        this.actor = actor;
    }

    void beginDecision() {
        requested = false;
    }

    void finishDecision() {
        if (!requested) {
            stop();
        }
    }

    boolean hasMovement() {
        return goal != null;
    }

    void stop() {
        goal = null;
        failedSteps = 0;
    }

    boolean moveTo(int x, int y, int range, long now) {
        Zone zone = actor.zone;
        if (range < 0 || !canMove(zone)) {
            stop();
            return false;
        }
        Map.Position position = zone.map.recoverPosition(x, y);
        Goal next = new Goal(zone, actor.timeChangeZone, position.x(), position.y(), range);
        if (distance(next, actor.location.x, actor.location.y) <= range
                || now < blockedUntil && next.equals(blockedGoal)) {
            stop();
            return false;
        }
        if (!next.equals(goal)) {
            goal = next;
            failedSteps = 0;
        }
        requested = true;
        expires = now + INTENT_LIFETIME_MS;
        if (now < nextStep) {
            return true;
        }
        advance(now);
        return goal != null || actor.zone == zone && actor.location != null
                && distance(next, actor.location.x, actor.location.y) <= range;
    }

    void advance(long now) {
        Goal current = goal;
        if (current == null) {
            return;
        }
        var marker = actor.idMark;
        if (marker == null) {
            stop();
            return;
        }
        synchronized (marker) {
            if (now >= expires || actor.timeChangeZone != current.transferTime() || !canMove(current.zone())) {
                stop();
                return;
            }
            if (now < nextStep) {
                return;
            }
            int x = actor.location.x;
            int y = actor.location.y;
            double remaining = distance(current, x, y);
            if (remaining <= current.range()) {
                stop();
                return;
            }

            nextStep = now + STEP_INTERVAL_MS;
            int step = Math.max(3, Math.min(MAX_STEP, actor.nPoint.speed * 3));
            Map.Position next = nextPosition(current, x, y, step, remaining);
            if (next == null) {
                recordFailure(current, now);
                return;
            }
            if (!canAffordStep(current.zone().map, next)) {
                stop();
                return;
            }
            PlayerService.gI().playerMove(actor, next.x(), next.y());
            if (actor.zone != current.zone() || actor.timeChangeZone != current.transferTime() || actor.location == null) {
                stop();
                return;
            }
            double left = distance(current, actor.location.x, actor.location.y);
            if (left <= current.range()) {
                stop();
            } else if (left < remaining) {
                failedSteps = 0;
            } else {
                recordFailure(current, now);
            }
        }
    }

    private boolean canMove(Zone zone) {
        return zone != null && actor.zone == zone && !actor.beforeDispose && actor.idMark != null
                && actor.location != null && actor.nPoint != null && !actor.isDie() && actor.effectSkill != null
                && !actor.effectSkill.isHaveEffectSkill() && !actor.effectSkill.isCharging && !actor.effectSkill.useTroi
                && (actor.newSkill == null || !actor.newSkill.isStartSkillSpecial);
    }

    private boolean canAffordStep(Map map, Map.Position next) {
        if (!actor.isPl() || !map.isEmptyTile(next.x(), next.y()) || actor.getMount() != -1) {
            return true;
        }
        int nativeCost = actor.nPoint.mpg / (actor.effectSkill.isMonkey ? 200 : 100);
        return actor.nPoint.mp >= nativeCost;
    }

    private static Map.Position nextPosition(Goal goal, int x, int y, int limit, double remaining) {
        double scale = Math.min(1, limit / remaining);
        int nextX = x + (int) Math.round((goal.x() - x) * scale);
        int nextY = y + (int) Math.round((goal.y() - y) * scale);
        Map map = goal.zone().map;
        if (nextX != x && !map.isEmptyTile(x, y) && !map.isEmptyTile(goal.x(), goal.y())
                && !map.hasWaypointAt(nextX, goal.y())) {
            int walkHeight = Math.min(limit, MAX_WALK_HEIGHT);
            int floor = map.findGroundY(nextX, y - walkHeight);
            if (floor >= 0 && floor < y) {
                int below = map.findGroundY(nextX, y);
                if (below >= 0 && below - y <= y - floor) {
                    floor = below;
                }
            }
            if (floor >= 0 && Math.abs(floor - y) <= walkHeight) {
                Map.Position grounded = new Map.Position(nextX, floor);
                if (isProgress(goal, grounded, x, y, limit, remaining)) {
                    return grounded;
                }
            }
        }
        Map.Position next = map.recoverPosition(nextX, nextY);
        if (isProgress(goal, next, x, y, limit, remaining)) {
            return next;
        }
        // A native correction under a ledge may snap the candidate too far. Try each axis before retrying.
        next = map.recoverPosition(nextX, y);
        if (isProgress(goal, next, x, y, limit, remaining)) {
            return next;
        }
        next = map.recoverPosition(x, nextY);
        return isProgress(goal, next, x, y, limit, remaining) ? next : null;
    }

    private static boolean isProgress(Goal goal, Map.Position next, int x, int y, int limit, double remaining) {
        return Math.abs(next.x() - x) <= limit && Math.abs(next.y() - y) <= limit
                && goal.zone().map.isInside(next.x(), next.y())
                && goal.zone().map.isPlayablePosition(next.x(), next.y())
                && distance(goal, next.x(), next.y()) < remaining;
    }

    private static double distance(Goal goal, int x, int y) {
        return Math.hypot((double) goal.x() - x, (double) goal.y() - y);
    }

    private void recordFailure(Goal current, long now) {
        if (++failedSteps >= MAX_FAILED_STEPS) {
            blockedGoal = current;
            blockedUntil = now + BLOCKED_RETRY_MS;
            stop();
        }
    }
}
