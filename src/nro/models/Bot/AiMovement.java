package nro.models.Bot;

import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.MapService;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.services.PlayerService;
import static nro.models.Bot.AiMotion.FALL;
import static nro.models.Bot.AiMotion.FLY;
import static nro.models.Bot.AiMotion.JUMP;
import static nro.models.Bot.AiMotion.WALK;

/** Server-authoritative locomotion for an account-backed AI player. */
final class AiMovement {

    private static final int STEP_MS = 100;
    private static final int INTENT_LIFETIME_MS = 3_300;
    private static final int BLOCKED_RETRY_MS = 2_500;
    private static final int MAX_FAILED_STEPS = 3;
    private static final int WALK_RISE = 8;
    private static final int JUMP_RISE = 48;
    private static final int JUMP_FRAMES = 8;
    private static final int LANDING_CLEARANCE = 12;
    private static final int MAX_FALL_STEP = 24;
    private static final int MAX_FALL_FRAMES = 32;
    private static final int FLY_CLIMB_STEP = 18;
    private static final int LANDING_REACH = 48;
    private static final int HOVER_CHARGE_MS = 500;
    private static final int TAKEOFF_RESERVE_STEPS = 8;
    private static final int MIN_AIR_CLEARANCE = 16;

    private final Player actor;
    private Goal goal;
    private Goal blockedGoal;
    private Mob hoverTarget;
    private Zone movingIn;
    private long movingTransfer;
    private long nextStep;
    private long expires;
    private long blockedUntil;
    private long nextHoverCharge;
    private int failedSteps;
    private int pace;
    private int verticalPace;
    private int runDirection;
    private int fallSpeed;
    private int fallFrames;
    private Jump jump;
    private boolean falling;
    private boolean requested;

    private record Goal(Zone zone, long transfer, int x, int y, int range, boolean portal, boolean airborne,
            Mob combatTarget) {}

    private record Jump(int startX, int startY, int endX, int endY, int lift, int frame) {
        Map.Position at(int index) {
            double t = (double) index / JUMP_FRAMES;
            double across = Math.max(0, (t - 0.25) / 0.75);
            return new Map.Position((int) Math.round(startX + (endX - startX) * across),
                    (int) Math.round(startY + (endY - startY) * t - 4 * lift * t * (1 - t)));
        }

        Jump next() {
            return new Jump(startX, startY, endX, endY, lift, frame + 1);
        }
    }

    AiMovement(Player actor) {
        this.actor = actor;
    }

    void beginDecision() {
        requested = false;
    }

    void finishDecision() {
        if (!requested && (goal != null || hoverTarget != null)) {
            stop();
        }
    }

    boolean hasMovement() {
        return goal != null || hoverTarget != null || falling;
    }

    void stop() {
        var marker = actor.idMark;
        if (marker == null) {
            cancel(false);
            return;
        }
        synchronized (marker) {
            goal = null;
            hoverTarget = null;
            failedSteps = 0;
            jump = null;
            if (sameMoveZone() && canMove(movingIn) && !onGround(movingIn.map, actor.location.x, actor.location.y)
                    && !movingIn.map.hasWaypointAt(actor.location.x, actor.location.y)) {
                startFall();
            } else {
                rest(true);
            }
        }
    }

    boolean moveTo(int x, int y, int range, long now) {
        return moveTo(x, y, range, now, null);
    }

    boolean moveToCombatMob(Mob mob, int x, int y, int range, long now) {
        if (!isActiveMob(mob, actor.zone)) {
            stop();
            return false;
        }
        return moveTo(x, y, range, now, mob);
    }

    boolean holdCombatAltitude(Mob mob, long now) {
        var marker = actor.idMark;
        if (marker == null) {
            return false;
        }
        synchronized (marker) {
            Zone zone = actor.zone;
            if (!canMove(zone) || !isElevatedMob(mob, zone) || !canHoldHere(zone.map) || !canHover()) {
                return false;
            }
            boolean entering = hoverTarget == null || !sameMoveZone();
            if (entering) {
                nextHoverCharge = now + HOVER_CHARGE_MS;
            }
            movingIn = zone;
            movingTransfer = actor.timeChangeZone;
            hoverTarget = mob;
            goal = null;
            jump = null;
            falling = false;
            fallSpeed = 0;
            fallFrames = 0;
            pace = 0;
            verticalPace = 0;
            failedSteps = 0;
            requested = true;
            expires = now + INTENT_LIFETIME_MS;
            if (entering) {
                MapService.gI().sendAiMovementStop(actor, STEP_MS);
            }
            return true;
        }
    }

    private boolean moveTo(int x, int y, int range, long now, Mob mob) {
        Zone zone = actor.zone;
        if (range < 0 || !canMove(zone)) {
            stop();
            return false;
        }
        if (movingIn != null && !sameMoveZone()) {
            cancel(false);
        }
        Map map = zone.map;
        Map.Position destination = map.recoverPosition(x, y);
        boolean portal = range == 0 && map.hasWaypointAt(destination.x(), destination.y());
        int floor = map.findGroundY(destination.x(), destination.y());
        boolean airborne = !portal && !onGround(map, destination.x(), destination.y())
                && (floor < 0 || floor - destination.y() > 20);
        Mob combatTarget = airborne && isElevatedMob(mob, zone) ? mob : null;
        if (combatTarget != null && onGround(map, actor.location.x, actor.location.y)
                && actor.getMount() == -1 && actor.nPoint.mp < Math.max(1L, (long) TAKEOFF_RESERVE_STEPS * flightCost())) {
            stop();
            return false;
        }
        Goal next = new Goal(zone, actor.timeChangeZone, destination.x(), destination.y(), range, portal, airborne,
                combatTarget);
        if (reached(next)) {
            return arrive(next, now);
        }
        if (now < blockedUntil && next.equals(blockedGoal)) {
            stop();
            return false;
        }
        if (!next.equals(goal)) {
            goal = next;
            failedSteps = 0;
        }
        hoverTarget = null;
        requested = true;
        expires = now + INTENT_LIFETIME_MS;
        if (now >= nextStep) {
            advance(now);
        }
        return goal != null || hoverTarget != null || actor.zone == zone && actor.location != null && reached(next);
    }

    void advance(long now) {
        Goal current = goal;
        if (current == null && hoverTarget == null && !falling) {
            return;
        }
        Zone zone = current == null ? movingIn : current.zone();
        long transfer = current == null ? movingTransfer : current.transfer();
        var marker = actor.idMark;
        if (marker == null) {
            cancel(false);
            return;
        }
        synchronized (marker) {
            if (actor.zone != zone || actor.timeChangeZone != transfer) {
                cancel(false);
                return;
            }
            if (!canMove(zone)) {
                cancel(true);
                return;
            }
            if (hoverTarget != null) {
                if (now < expires && isElevatedMob(hoverTarget, zone) && canHoldHere(zone.map) && canHover()) {
                    payForHover(now);
                    return;
                }
                stop();
            }
            if (current != null) {
                if (now >= expires || current.combatTarget() != null && !isElevatedMob(current.combatTarget(), zone)) {
                    stop();
                    current = null;
                } else if (reached(current)) {
                    arrive(current, now);
                    current = null;
                }
            }
            if (current == null && !falling) {
                return;
            }
            if (now < nextStep) {
                return;
            }
            nextStep = now + STEP_MS;
            int x = actor.location.x;
            int y = actor.location.y;
            boolean moved;
            if (jump != null) {
                moved = advanceJump(zone, x, y);
            } else if (falling) {
                moved = advanceFall(zone, current, x, y);
            } else {
                moved = moveToward(current, x, y);
            }
            if (actor.zone != zone || actor.timeChangeZone != transfer || actor.location == null) {
                cancel(false);
            } else if (current != null && reached(current)) {
                arrive(current, now);
            } else if (moved) {
                failedSteps = 0;
            } else if (current != null && !falling && ++failedSteps >= MAX_FAILED_STEPS) {
                blockedGoal = current;
                blockedUntil = now + BLOCKED_RETRY_MS;
                stop();
            }
        }
    }

    private boolean arrive(Goal target, long now) {
        if (target.combatTarget() != null && holdCombatAltitude(target.combatTarget(), now)) {
            return true;
        }
        stop();
        return false;
    }

    private boolean canHoldHere(Map map) {
        int x = actor.location.x;
        int y = actor.location.y;
        return map.isInside(x, y) && map.isPlayablePosition(x, y) && !map.hasWaypointAt(x, y)
                && !onGround(map, x, y);
    }

    private static boolean isElevatedMob(Mob mob, Zone zone) {
        if (!isActiveMob(mob, zone) || mob.type != 4 && mob.type != 5) {
            return false;
        }
        int x = mob.location.x;
        int y = mob.location.y;
        int floor = zone.map.findGroundY(x, y);
        return zone.map.isInside(x, y) && (floor < 0 || floor - y >= MIN_AIR_CLEARANCE)
                && !onGround(zone.map, x, y);
    }

    private static boolean isActiveMob(Mob mob, Zone zone) {
        return zone != null && mob != null && mob.zone == zone && mob.location != null && mob.point != null
                && !mob.isDie() && zone.mobs.contains(mob);
    }

    private void payForHover(long now) {
        if (now >= nextHoverCharge) {
            nextHoverCharge = now + HOVER_CHARGE_MS;
            if (actor.getMount() == -1) {
                actor.nPoint.addMp(-flightCost());
            }
        }
    }

    private boolean moveToward(Goal target, int x, int y) {
        Zone zone = target.zone();
        Map map = zone.map;
        int direction = Integer.compare(target.x(), x);
        if (direction != runDirection) {
            runDirection = direction;
            pace = 0;
        }
        int cruise = Math.max(2, Math.min(32, actor.nPoint.speed * 2 + 2));
        pace = Math.min(cruise, pace + Math.max(1, cruise / 4));
        int nextX = x + stepTowards(target.x() - x, pace);
        boolean atPortal = target.portal() && map.hasWaypointAt(nextX, target.y());
        if (atPortal && Math.abs(target.y() - y) <= WALK_RISE) {
            return sendStep(zone, x, y, nextX, target.y(), WALK);
        }
        if (onGround(map, x, y) && !target.airborne()) {
            int floor = nearbyFloor(map, nextX, y, JUMP_RISE);
            if (nextX != x && floor >= 0 && Math.abs(floor - y) <= WALK_RISE
                    && sendStep(zone, x, y, nextX, floor, WALK)) {
                return true;
            }
            if (nextX != x && floor > y && floor - y <= JUMP_RISE) {
                startFall();
                return advanceFall(zone, target, x, y);
            }
            if (direction != 0 && !atPortal) {
                jump = planJump(target, x, y, cruise, Math.abs(nextX - x) + LANDING_CLEARANCE);
                if (jump != null) {
                    return advanceJump(zone, x, y);
                }
            }
        }
        if (!target.airborne() && target.y() > y && Math.abs(target.x() - x) <= 24
                && !atPortal && !onGround(map, x, y)) {
            startFall();
            return advanceFall(zone, target, x, y);
        }
        return advanceFlight(target, x, y, nextX);
    }

    private boolean advanceFlight(Goal target, int x, int y, int nextX) {
        Zone zone = target.zone();
        Map map = zone.map;
        if (!canFly()) {
            if (onGround(map, x, y)) {
                return false;
            }
            startFall();
            return advanceFall(zone, target, x, y);
        }
        int height = target.y();
        if (nextX != x) {
            int floor = nearbyFloor(map, nextX, y, JUMP_RISE);
            if (floor >= 0 && floor < y && !map.hasWaypointAt(nextX, target.y())) {
                height = Math.min(height, floor);
            }
        }
        int direction = Integer.compare(height, y);
        if (Integer.signum(verticalPace) != direction) {
            verticalPace = 0;
        }
        verticalPace = Math.min(FLY_CLIMB_STEP, Math.abs(verticalPace) + 4) * direction;
        int nextY = y + stepTowards(height - y, Math.abs(verticalPace));
        if (sendStep(zone, x, y, nextX, nextY, FLY)) {
            return true;
        }
        // Lift over the edge before continuing horizontally if the wall blocks a diagonal step.
        return nextY != y && nextX != x && sendStep(zone, x, y, x, nextY, FLY);
    }

    private static Jump planJump(Goal target, int x, int y, int cruise, int intendedStep) {
        int dx = target.x() - x;
        int direction = Integer.signum(dx);
        int maxReach = Math.min(Math.abs(dx), Math.max(36, Math.min(84, cruise * 4)));
        Map map = target.zone().map;
        for (int reach = Math.min(Math.max(18, intendedStep), maxReach);
                reach > 0; reach = Math.min(maxReach, reach + 12)) {
            int endX = x + direction * reach;
            int endY = nearbyFloor(map, endX, y, JUMP_RISE);
            if (endY >= 0 && Math.abs(endY - y) <= JUMP_RISE && !map.hasWaypointAt(endX, endY)) {
                int lift = 26 + Math.max(0, y - endY) / 2;
                Jump candidate = new Jump(x, y, endX, endY, lift, 0);
                if (walkableArc(map, candidate)) {
                    return candidate;
                }
            }
            if (reach == maxReach) {
                return null;
            }
        }
        return null;
    }

    private static boolean walkableArc(Map map, Jump jump) {
        Map.Position previous = jump.at(0);
        for (int i = 1; i <= JUMP_FRAMES; i++) {
            Map.Position next = jump.at(i);
            if (!validSegment(map, previous.x(), previous.y(), next.x(), next.y(), false)) {
                return false;
            }
            previous = next;
        }
        return true;
    }

    private boolean advanceJump(Zone zone, int x, int y) {
        Jump next = jump.next();
        Map.Position position = next.at(next.frame());
        byte mode = position.y() < y ? JUMP : FALL;
        if (!sendStep(zone, x, y, position.x(), position.y(), mode)) {
            jump = null;
            if (!onGround(zone.map, x, y)) {
                startFall();
            }
            return false;
        }
        jump = next.frame() >= JUMP_FRAMES ? null : next;
        return true;
    }

    private void startFall() {
        if (!falling) {
            jump = null;
            falling = true;
            fallSpeed = 2;
            fallFrames = 0;
            verticalPace = 0;
        }
    }

    private boolean advanceFall(Zone zone, Goal target, int x, int y) {
        Map map = zone.map;
        fallSpeed = Math.min(MAX_FALL_STEP, fallSpeed + 4);
        int groundedHere = map.findGroundY(x, y);
        int drift = groundedHere == y ? Math.max(10, pace) : 10;
        int nextX = target == null ? x : x + stepTowards(target.x() - x, drift);
        int floor = map.findGroundY(nextX, y + 1);
        if ((floor < 0 || nextX == x && groundedHere != y) && groundedHere < 0) {
            int safeX = nearbyLandingX(map, x, y);
            if (safeX != x) {
                nextX = x + stepTowards(safeX - x, 10);
                floor = map.findGroundY(nextX, y + 1);
            }
        }
        if (groundedHere == y && (nextX == x || onGround(map, nextX, y))) {
            finishFall(target);
            return false;
        }
        // Step clear of the lip before dropping below that same platform.
        int nextY = groundedHere == y ? y : floor < 0 ? y + fallSpeed : Math.min(floor, y + fallSpeed);
        if (++fallFrames > MAX_FALL_FRAMES || !sendStep(zone, x, y, nextX, nextY, FALL)) {
            finishFall(target);
            return false;
        }
        if (nextY == floor) {
            finishFall(target);
        }
        return true;
    }

    private void finishFall(Goal target) {
        falling = false;
        fallFrames = 0;
        fallSpeed = 0;
        if (target == null) {
            rest(true);
        }
    }

    private static int nearbyLandingX(Map map, int x, int y) {
        for (int offset = 8; offset <= LANDING_REACH; offset += 8) {
            if (map.findGroundY(x - offset, y) >= 0) {
                return x - offset;
            }
            if (map.findGroundY(x + offset, y) >= 0) {
                return x + offset;
            }
        }
        return x;
    }

    private boolean sendStep(Zone zone, int x, int y, int nextX, int nextY, byte mode) {
        if (x == nextX && y == nextY || !validSegment(zone.map, x, y, nextX, nextY, mode == WALK)) {
            return false;
        }
        long transfer = actor.timeChangeZone;
        PlayerService.gI().playerMove(actor, nextX, nextY, mode, STEP_MS);
        if (actor.zone != zone || actor.timeChangeZone != transfer || actor.location == null
                || actor.location.x == x && actor.location.y == y) {
            return false;
        }
        movingIn = zone;
        movingTransfer = transfer;
        return true;
    }

    private static boolean validSegment(Map map, int x, int y, int nextX, int nextY, boolean walking) {
        int dx = nextX - x;
        int dy = nextY - y;
        if (Math.abs(dx) > 40 || Math.abs(dy) > 40
                || !map.hasWaypointAt(nextX, nextY) && !AiTerrain.canTraverse(map, x, y, nextX, nextY, walking)) {
            return false;
        }
        int samples = Math.max(1, (Math.max(Math.abs(dx), Math.abs(dy)) + 7) / 8);
        for (int i = 1; i <= samples; i++) {
            int sx = x + (int) Math.round((double) dx * i / samples);
            int sy = y + (int) Math.round((double) dy * i / samples);
            if (!map.isInside(sx, sy) || !map.isPlayablePosition(sx, sy)) {
                return false;
            }
            if (sx != x && map.findGroundY(sx, sy) != sy && !map.hasWaypointAt(sx, sy)) {
                int surface = map.findGroundY(sx, sy - 23);
                if (surface >= 0 && surface < sy) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int nearbyFloor(Map map, int x, int y, int reach) {
        int floor = map.findGroundY(x, y - reach);
        if (floor >= 0 && floor < y) {
            int below = map.findGroundY(x, y);
            if (below >= 0 && below - y <= y - floor) {
                return below;
            }
        }
        return floor;
    }

    private static boolean onGround(Map map, int x, int y) {
        int floor = map.findGroundY(x, y - WALK_RISE);
        return floor >= 0 && floor <= y;
    }

    private boolean canFly() {
        return actor.getMount() != -1 || actor.nPoint.mp >= flightCost();
    }

    private boolean canHover() {
        return actor.getMount() != -1 || actor.nPoint.mp >= Math.max(1, flightCost());
    }

    private int flightCost() {
        return Math.max(0, actor.nPoint.mpg / (actor.effectSkill.isMonkey ? 200 : 100));
    }

    private boolean canMove(Zone zone) {
        return zone != null && actor.zone == zone && !actor.beforeDispose && actor.idMark != null
                && actor.location != null && actor.nPoint != null && !actor.isDie() && actor.effectSkill != null
                && !actor.effectSkill.isHaveEffectSkill() && !actor.effectSkill.isCharging && !actor.effectSkill.useTroi
                && (actor.newSkill == null || !actor.newSkill.isStartSkillSpecial);
    }

    private boolean sameMoveZone() {
        return movingIn != null && actor.zone == movingIn && actor.timeChangeZone == movingTransfer;
    }

    private boolean reached(Goal target) {
        return Math.hypot((double) target.x() - actor.location.x, (double) target.y() - actor.location.y) <= target.range();
    }

    private void cancel(boolean notify) {
        goal = null;
        failedSteps = 0;
        rest(notify);
    }

    private void rest(boolean notify) {
        if (notify && sameMoveZone() && !actor.beforeDispose && actor.location != null && !actor.isDie()
                && !movingIn.map.hasWaypointAt(actor.location.x, actor.location.y)) {
            MapService.gI().sendAiMovementStop(actor, STEP_MS);
        }
        movingIn = null;
        hoverTarget = null;
        jump = null;
        falling = false;
        pace = 0;
        verticalPace = 0;
        runDirection = 0;
        fallSpeed = 0;
        fallFrames = 0;
    }

    private static int stepTowards(int distance, int limit) {
        return Math.max(-limit, Math.min(distance, limit));
    }
}
