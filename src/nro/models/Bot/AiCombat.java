package nro.models.Bot;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import nro.models.consts.ConstMap;
import nro.models.consts.ConstMob;
import nro.models.consts.ConstPlayer;
import nro.models.map.ItemMap;
import nro.models.map.Map;
import nro.models.map.WayPoint;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.ItemMapService;
import nro.models.map.service.MapService;
import nro.models.matches.LuyenTap;
import nro.models.matches.PVP;
import nro.models.matches.TYPE_LOSE_PVP;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.services.PlayerService;
import nro.models.services.SkillService;
import nro.models.services_func.UseItem;
import nro.models.skill.Skill;
import nro.models.utils.Util;

/** Native actions chosen by the AI player scheduler. */
public final class AiCombat {

    private static final int PICKUP_RANGE = 30;
    private static final int MOVE_INTERVAL_MS = 170;
    private static final int ATTACK_INTERVAL_MS = 300;
    private static final int DUEL_DURATION_MS = 90_000;
    private static final int DUEL_PAUSE_MS = 120_000;
    private static final Object DUEL_START = new Object();

    private final Player actor;
    private long nextMoveAt;
    private long nextAttackAt;
    private long nextLootSearch;
    private long nextDuelAt;
    private long nextRouteSearch;
    private long retryWaypointAt;
    private int routeFrom = -1;
    private int routeDestination = -1;
    private WayPoint routeWaypoint;
    private ItemMap lastPickup;
    private long retryPickupAt;
    private LuyenTap sparring;

    public AiCombat(Player actor) {
        this.actor = Objects.requireNonNull(actor);
    }

    public boolean farm() {
        if (!canAct()) {
            return false;
        }
        if (recover() || pickUp(-1) || farm(-1)) {
            return true;
        }
        // Stay where mobs will respawn. Travel when the current map has no farmable mobs.
        if (actor.zone.mobs.stream().anyMatch(AiCombat::isFarmable)) {
            return true;
        }
        Map current = actor.zone.map;
        for (WayPoint waypoint : current.wayPoints) {
            Map destination = MapService.gI().getMapById(waypoint.goMap);
            if (destination != null && destination.type == ConstMap.MAP_NORMAL
                    && reachable(destination) && (isOwnHome(current)
                    || destination.zones.get(0).mobs.stream().anyMatch(AiCombat::isFarmable))) {
                return travelTo(destination.mapId);
            }
        }
        return false;
    }

    public boolean farm(int mobTemplateId) {
        if (!canAct()) {
            return false;
        }
        Mob nearest = null;
        int distance = Integer.MAX_VALUE;
        Zone zone = actor.zone;
        for (Mob mob : zone.mobs) {
            if (mob == null || mob.isDie() || mob.zone != zone || mob.location == null
                    || (mobTemplateId >= 0 ? mob.tempId != mobTemplateId : !isFarmable(mob))) {
                continue;
            }
            int candidateDistance = Util.getDistance(actor, mob);
            if (candidateDistance < distance) {
                nearest = mob;
                distance = candidateDistance;
            }
        }
        return nearest != null && attackTarget(null, nearest);
    }

    public boolean attackBoss(int bossId) {
        if (!canAct() || actor.zone.map.type != ConstMap.MAP_NORMAL) {
            return false;
        }
        for (Player target : actor.zone.getBosses()) {
            if (target.id == bossId) {
                return attack(target);
            }
        }
        return false;
    }

    public boolean attack(Player target) {
        if (!canAct() || !validOpponent(target) || !SkillService.gI().canAttackPlayer(actor, target)) {
            return false;
        }
        return attackTarget(target, null);
    }

    public boolean duel(AiCombat other) {
        if (other == null || other == this || actor == other.actor) {
            return false;
        }
        synchronized (DUEL_START) {
            long now = System.currentTimeMillis();
            if (now < nextDuelAt || now < other.nextDuelAt || !readyForDuel(now) || !other.readyForDuel(now)
                    || actor.zone != other.actor.zone) {
                return false;
            }
            LuyenTap match = new LuyenTap(actor, other.actor);
            sparring = match;
            other.sparring = match;
            nextDuelAt = now + DUEL_PAUSE_MS;
            other.nextDuelAt = nextDuelAt;
            return true;
        }
    }

    public boolean fightDuel() {
        LuyenTap match = sparring;
        if (match == null || actor.pvp != match || !match.started) {
            sparring = null;
            return false;
        }
        Player opponent = match.p1 == actor ? match.p2 : match.p1;
        if (opponent == null || opponent.pvp != match || opponent.zone != actor.zone
                || actor.beforeDispose || opponent.beforeDispose
                || Util.canDoWithTime(match.lastTimeStart, DUEL_DURATION_MS)) {
            match.lose(actor, TYPE_LOSE_PVP.RUNS_AWAY);
            sparring = null;
            return false;
        }
        attack(opponent);
        return true;
    }

    public boolean pickUp(int itemTemplateId) {
        if (!canAct()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (itemTemplateId < 0 && now < nextLootSearch) {
            return false;
        }
        nextLootSearch = now + 450;
        Zone zone = actor.zone;
        ItemMap nearest = null;
        int distance = Integer.MAX_VALUE;
        for (ItemMap drop : zone.getItemMapsForPlayer(actor)) {
            if (drop.zone != zone || drop.itemTemplate == null || drop.isPickedUp || drop.itemTemplate.type == 22
                    || drop.isBlackBall || drop.isNamecBall || (drop == lastPickup && now < retryPickupAt)
                    || (itemTemplateId >= 0 && drop.itemTemplate.id != itemTemplateId)
                    || !canPickUp(drop, itemTemplateId >= 0)) {
                continue;
            }
            int candidateDistance = Util.getDistance(actor.location.x, actor.location.y, drop.x, drop.y);
            if (candidateDistance < distance) {
                nearest = drop;
                distance = candidateDistance;
            }
        }
        if (nearest == null) {
            return false;
        }
        if (distance > PICKUP_RANGE) {
            return moveTo(nearest.x, nearest.y, PICKUP_RANGE);
        }
        if (!Util.canDoWithTime(actor.idMark.getLastTimePickItem(), 1000)) {
            return true;
        }
        lastPickup = nearest;
        retryPickupAt = now + 4000;
        ItemMapService.gI().pickItem(actor, nearest.itemMapId, false);
        return true;
    }

    public boolean travelTo(int mapId) {
        Zone origin = actor.zone;
        if (!canAct() || actor.pvp != null || origin.map.mapId == mapId || !isTravelMap(origin.map)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (routeFrom != origin.map.mapId || routeDestination != mapId
                || routeWaypoint == null && now >= nextRouteSearch) {
            routeFrom = origin.map.mapId;
            routeDestination = mapId;
            routeWaypoint = findWaypoint(origin.map, mapId);
            nextRouteSearch = now + 3000;
        }
        WayPoint waypoint = routeWaypoint;
        if (waypoint == null) {
            return AiPlanetShips.travel(actor, this, mapId);
        }
        if (MapService.gI().getWaypointPlayerIn(actor) == waypoint) {
            if (now >= retryWaypointAt) {
                retryWaypointAt = now + 450;
                ChangeMapService.gI().changeMapWaypoint(actor);
                if (actor.zone == origin) {
                    routeWaypoint = null;
                    nextRouteSearch = now + 3000;
                }
            }
            return true;
        }
        int x = Math.min(origin.map.mapWidth - 1, (waypoint.minX + waypoint.maxX) / 2);
        int y = Math.min(origin.map.mapHeight - 1, waypoint.maxY);
        return moveTo(x, y, 0);
    }

    /** Move through the normal movement service in short walking or flying steps. */
    public boolean moveTo(int x, int y, int range) {
        if (!canAct() || range < 0) {
            return false;
        }
        Map map = actor.zone.map;
        Map.Position destination = map.recoverPosition(x, y);
        int dx = destination.x() - actor.location.x;
        int dy = destination.y() - actor.location.y;
        if (Math.hypot(dx, dy) <= range) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now >= nextMoveAt) {
            nextMoveAt = now + MOVE_INTERVAL_MS;
            int maxStep = Math.max(12, Math.min(56, actor.nPoint.speed * 4));
            double scale = Math.min(1.0, maxStep / Math.hypot(dx, dy));
            PlayerService.gI().playerMove(actor, actor.location.x + (int) Math.round(dx * scale),
                    actor.location.y + (int) Math.round(dy * scale));
        }
        return true;
    }

    private boolean canAct() {
        return !actor.beforeDispose && actor.zone != null && actor.location != null
                && actor.idMark != null && actor.nPoint != null && !actor.isDie()
                && actor.effectSkill != null && !actor.effectSkill.isHaveEffectSkill()
                && (actor.newSkill == null || !actor.newSkill.isStartSkillSpecial);
    }

    private boolean readyForDuel(long now) {
        return canAct() && actor.getSession() instanceof AiPlayerSession
                && actor.zone.map.type == ConstMap.MAP_NORMAL && actor.pvp == null
                && actor.typePk == ConstPlayer.NON_PK && actor.idNRNM == -1 && actor.cFlag == 0
                && now - actor.lastTimeRevived >= 15_000 && (long) actor.nPoint.hp * 2 >= actor.nPoint.hpMax
                && actor.nPoint.stamina > 0 && actor.nPoint.mp > 0
                && actor.playerSkill != null && actor.playerSkill.skills.stream().anyMatch(this::usableAttack);
    }

    private boolean validOpponent(Player target) {
        if (target == null || target == actor || target.zone != actor.zone || target.location == null
                || target.beforeDispose || target.nPoint == null || target.isDie()) {
            return false;
        }
        if (target.isBoss) {
            return actor.zone.map.type == ConstMap.MAP_NORMAL && target.typePk == ConstPlayer.PK_ALL;
        }
        return actor.pvp instanceof PVP match && match == target.pvp && match.started
                && (match.p1 == actor && match.p2 == target || match.p2 == actor && match.p1 == target);
    }

    private boolean attackTarget(Player target, Mob mob) {
        if (recover()) {
            return true;
        }
        if (actor.playerSkill == null || actor.nPoint.stamina <= 0) {
            return false;
        }
        int x = mob == null ? target.location.x : mob.location.x;
        int y = mob == null ? target.location.y : mob.location.y;
        int dx = Math.abs(actor.location.x - x);
        int dy = Math.abs(actor.location.y - y);
        Skill selected = null;
        Skill previous = actor.playerSkill.skillSelect;
        boolean inRange = false;
        boolean hasAttack = false;
        SkillService skills = SkillService.gI();
        long now = System.currentTimeMillis();
        for (Skill skill : actor.playerSkill.skills) {
            if (!usableAttack(skill)) {
                continue;
            }
            hasAttack = true;
            if (!inAttackRange(skill, dx, dy)) {
                continue;
            }
            inRange = true;
            actor.playerSkill.skillSelect = skill;
            if (skills.canUseSkillWithMana(actor) && skills.canUseSkillWithCooldown(actor)
                    && (selected == null || skill.getDamage() > selected.getDamage())) {
                selected = skill;
            }
        }
        actor.playerSkill.skillSelect = previous;
        if (selected != null && now >= nextAttackAt) {
            actor.playerSkill.skillSelect = selected;
            nextAttackAt = now + ATTACK_INTERVAL_MS;
            skills.useSkill(actor, target, mob, -1, null);
            return true;
        }
        if (!inRange && hasAttack) {
            return moveTo(x, y, 0);
        }
        return inRange;
    }

    boolean recover() {
        if (!canAct() || ((long) actor.nPoint.hp * 2 > actor.nPoint.hpMax
                && (long) actor.nPoint.mp * 3 > actor.nPoint.mpMax)) {
            return false;
        }
        if (!Util.canDoWithTime(actor.lastTimeEatPea, 1200) || actor.inventory == null
                || actor.inventory.itemsBag.stream().noneMatch(item -> item != null && item.isNotNullItem()
                && item.template.type == 6 && item.quantity > 0 && item.template.strRequire <= actor.nPoint.power)) {
            return false;
        }
        UseItem.gI().eatPea(actor);
        return true;
    }

    private boolean usableAttack(Skill skill) {
        return skill != null && skill.point > 0 && skill.skillId != -1 && skill.template != null
                && skill.template.type == 1 && actor.nPoint.power >= skill.getEditedPowerRequire()
                && (isMelee(skill) || skill.template.id == Skill.KAMEJOKO
                || skill.template.id == Skill.MASENKO || skill.template.id == Skill.ANTOMIC);
    }

    private static boolean isMelee(Skill skill) {
        return switch (skill.template.id) {
            case Skill.DRAGON, Skill.DEMON, Skill.GALICK, Skill.LIEN_HOAN, Skill.KAIOKEN -> true;
            default -> false;
        };
    }

    private static boolean inAttackRange(Skill skill, int dx, int dy) {
        if (skill.hasCustomRange()) {
            return skill.inRange(dx, dy);
        }
        int nativeRange = isMelee(skill) ? Skill.RANGE_ATTACK_CHIEU_DAM : Skill.RANGE_ATTACK_CHIEU_CHUONG;
        return dx <= (skill.dx > 0 ? skill.dx : nativeRange) && dy <= (skill.dy > 0 ? skill.dy : nativeRange)
                && Math.hypot(dx, dy) <= nativeRange;
    }

    private static boolean isFarmable(Mob mob) {
        return mob != null && !mob.isBigBoss() && mob.tempId != ConstMob.MOC_NHAN
                && mob.tempId != ConstMob.BU_NHIN_MA_QUAI && mob.tempId != ConstMob.CO_MAY_HUY_DIET;
    }

    private boolean canPickUp(ItemMap drop, boolean requested) {
        if (drop.playerId == -1) {
            return requested;
        }
        long owner = drop.playerId > 100_000_000 ? Math.abs(1_000_000_000 - drop.playerId) : Math.abs(drop.playerId);
        return drop.playerId == actor.id || owner == actor.id;
    }

    private boolean isOwnHome(Map map) {
        return map.mapId == ConstMap.NHA_GOHAN + actor.gender;
    }

    private boolean isTravelMap(Map map) {
        return map != null && (map.type == ConstMap.MAP_NORMAL || isOwnHome(map)
                || map.mapId == ConstMap.VACH_NUI_ARU + actor.gender || map.mapId == ConstMap.RUNG_KARIN);
    }

    private boolean reachable(Map map) {
        return isTravelMap(map) && !map.zones.isEmpty() && map.zones.stream().anyMatch(zone -> !zone.isFullPlayer())
                && ChangeMapService.gI().checkMapCanJoin(actor, map.zones.get(0)) != null;
    }

    private WayPoint findWaypoint(Map origin, int destination) {
        record Step(Map map, WayPoint first) {}
        var maps = new HashMap<Integer, Map>();
        for (Map map : MapService.gI().getAllMaps()) {
            maps.put(map.mapId, map);
        }
        if (!isTravelMap(maps.get(destination))) {
            return null;
        }
        Set<Integer> visited = new HashSet<>();
        visited.add(origin.mapId);
        var queue = new ArrayDeque<Step>();
        queue.add(new Step(origin, null));
        while (!queue.isEmpty()) {
            Step step = queue.remove();
            for (WayPoint waypoint : step.map().wayPoints) {
                Map next = maps.get(waypoint.goMap);
                if (!visited.add(waypoint.goMap) || !reachable(next)) {
                    continue;
                }
                WayPoint first = step.first() == null ? waypoint : step.first();
                if (next.mapId == destination) {
                    return first;
                }
                queue.add(new Step(next, first));
            }
        }
        return null;
    }
}
