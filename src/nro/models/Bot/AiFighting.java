package nro.models.Bot;

import nro.models.consts.ConstMob;
import nro.models.consts.ConstPlayer;
import nro.models.item.Item;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.MapService;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.services.EffectSkillService;
import nro.models.services.SkillService;
import nro.models.services_func.UseItem;
import nro.models.skill.Skill;
import nro.models.utils.Util;

/** Chooses targets and commits one native combat action at a time. */
final class AiFighting {

    private static final int ATTACK_INTERVAL_MS = 350;
    private static final int CLOSE_FIGHT_RANGE = 160;
    private static final int OCCUPIED_MOB_PENALTY = 160;
    private static final int CHASE_STALL_MS = 4_000;
    private static final int AVOID_STALLED_MOB_MS = 5_000;
    private static final AiMobTargets MOB_TARGETS = new AiMobTargets();

    private final Player actor;
    private final AiCombat movement;
    private final AiPvpTactics pvp;
    private Mob focusedMob;
    private boolean farmRequested;
    private long lastCombatAt;
    private Mob stalledMob;
    private long skipMobUntil;
    private int closestApproach;
    private long lastApproachAt;
    private long nextAttackAt;

    AiFighting(Player actor, AiCombat movement) {
        this.actor = actor;
        this.movement = movement;
        this.pvp = new AiPvpTactics(actor, movement);
    }

    boolean farm(int templateId) {
        long now = System.currentTimeMillis();
        Mob target = focusedMob;
        if (!eligibleMob(target, templateId, now) || !MOB_TARGETS.reserve(actor, target, now)) {
            target = chooseMob(templateId, now);
            if (target == null || !MOB_TARGETS.reserve(actor, target, now)) {
                return false;
            }
        }
        if (target != focusedMob) {
            focusedMob = target;
            closestApproach = Integer.MAX_VALUE;
            lastApproachAt = now;
        }
        boolean active = attack(null, target);
        farmRequested = active && MOB_TARGETS.holds(actor, target, now);
        if (!farmRequested) {
            releaseMob();
        }
        return active;
    }

    void beginDecision() {
        farmRequested = false;
    }

    void finishDecision() {
        if (!farmRequested) {
            releaseMob();
        }
    }

    void releaseMob() {
        MOB_TARGETS.release(actor);
        focusedMob = null;
    }

    static Mob currentMobTarget(Player owner) {
        return MOB_TARGETS.targetOf(owner, System.currentTimeMillis());
    }

    boolean inCloseFight() {
        return focusedMob != null && focusedMob.zone == actor.zone && !focusedMob.isDie()
                && !Util.canDoWithTime(lastCombatAt, 2_200) && Util.getDistance(actor, focusedMob) <= CLOSE_FIGHT_RANGE;
    }

    private Mob chooseMob(int templateId, long now) {
        Mob best = null;
        long bestScore = Long.MAX_VALUE;
        for (Mob candidate : actor.zone.mobs) {
            if (!eligibleMob(candidate, templateId, now)) {
                continue;
            }
            int occupants = MOB_TARGETS.occupants(candidate, now);
            if (occupants >= AiMobTargets.MAX) {
                continue;
            }
            long score = Util.getDistance(actor, candidate) + occupants * OCCUPIED_MOB_PENALTY;
            // Prefer an opponent we can withstand over a marginally closer elite.
            if (templateId < 0) {
                long risk = 100L * estimatedRetaliation(candidate, now) / Math.max(1, actor.nPoint.hp);
                score += Math.min(1_000, risk * 3);
            }
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private boolean eligibleMob(Mob mob, int templateId, long now) {
        return mob != null && mob.zone == actor.zone && mob.point != null && mob.location != null && !mob.isDie()
                && (mob != stalledMob || now >= skipMobUntil)
                && (templateId >= 0 ? mob.tempId == templateId : isFarmable(mob));
    }

    boolean attack(Player target, Mob mob) {
        long now = System.currentTimeMillis();
        boolean flagFight = mob == null && movement.isBlackFlagEnabled() && AiBlackFlag.canFight(actor, target);
        if (flagFight && pvp.advance(now)) {
            return true;
        }
        if (recover()) {
            return true;
        }
        if (actor.playerSkill == null || actor.nPoint.stamina <= 0) {
            return false;
        }
        var location = mob == null ? target.location : mob.location;
        if (location == null) {
            return false;
        }
        int x = location.x;
        int y = location.y;
        int dx = Math.abs(actor.location.x - x);
        int dy = Math.abs(actor.location.y - y);
        int hp = mob == null ? target.nPoint.hp : mob.point.gethp();
        if (flagFight && now >= nextAttackAt && pvp.act(target)) {
            lastCombatAt = now;
            nextAttackAt = now + ATTACK_INTERVAL_MS;
            return true;
        }
        long retaliation = mob == null ? Math.max(0, target.nPoint.dame) : estimatedRetaliation(mob, now);
        boolean exposed = dx * 1L * dx + dy * 1L * dy <= CLOSE_FIGHT_RANGE * CLOSE_FIGHT_RANGE;
        boolean endangered = hp > actor.nPoint.dame && actor.nPoint.hp * 4L <= actor.nPoint.hpMax
                && retaliation * 3 >= actor.nPoint.hp && exposed;
        if (endangered && !actor.effectSkill.isShielding && trySelfSkill(Skill.KHIEN_NANG_LUONG)) {
            return true;
        }

        SkillService skillService = SkillService.gI();
        Skill selected = null;
        Skill approach = null;
        Skill previous = actor.playerSkill.skillSelect;
        double bestScore = Double.NEGATIVE_INFINITY;
        boolean affordableInRange = false;
        try {
            for (Skill skill : actor.playerSkill.skills) {
                if (!usableAttack(skill) || (skill.template.id == Skill.KAIOKEN && actor.nPoint.hp * 2L < actor.nPoint.hpMax)) {
                    continue;
                }
                actor.playerSkill.skillSelect = skill;
                if (!skillService.canUseSkillWithMana(actor)) {
                    continue;
                }
                if (!inAttackRange(skill, dx, dy)) {
                    if (approach == null || attackRangeX(skill) > attackRangeX(approach)) {
                        approach = skill;
                    }
                    continue;
                }
                affordableInRange = true;
                if (!skillService.canUseSkillWithCooldown(actor)) {
                    continue;
                }
                double score = attackScore(skill, hp);
                if (score > bestScore) {
                    bestScore = score;
                    selected = skill;
                }
            }
        } finally {
            actor.playerSkill.skillSelect = previous;
        }
        if (endangered && !actor.effectSkill.isShielding && (selected == null || estimateDamage(selected) < hp)
                && retreatFrom(x, y, mob != null || flagFight)) {
            return true;
        }
        if (affordableInRange) {
            if (mob == null || !movement.holdCombatAltitude(mob, now)) {
                movement.stopMoving();
            }
            closestApproach = Integer.MAX_VALUE;
            lastApproachAt = now;
            lastCombatAt = now;
            if (selected != null && now >= nextAttackAt && (mob == null || MOB_TARGETS.holds(actor, mob, now))) {
                nextAttackAt = now + ATTACK_INTERVAL_MS;
                actor.playerSkill.skillSelect = selected;
                if (!skillService.useSkill(actor, target, mob, -1, null)) {
                    actor.playerSkill.skillSelect = previous;
                }
            }
            return true;
        }
        if (approach == null) {
            if (exposed && retaliation * 2 >= actor.nPoint.hp && retreatFrom(x, y, mob != null || flagFight)) {
                return true;
            }
            movement.stopMoving();
            return false;
        }
        return approach(x, y, approach, mob, now);
    }

    private boolean approach(int x, int y, Skill skill, Mob target, long now) {
        int distance = Util.getDistance(actor.location.x, actor.location.y, x, y);
        if (target != null && target == focusedMob) {
            if (distance + 5 < closestApproach) {
                closestApproach = distance;
                lastApproachAt = now;
            } else if (Util.canDoWithTime(lastApproachAt, CHASE_STALL_MS)) {
                skipUnreachableMob(target, now);
                return false;
            }
        }
        int preferredRange = attackRangeX(skill) * 2 / 3;
        // Stay on our side of the target and get on the same vertical band before casting.
        int xOffset = Math.min(preferredRange, Math.abs(actor.location.x - x));
        int castingX = x + Integer.signum(actor.location.x - x) * xOffset;
        int castingY = y + Integer.signum(actor.location.y - y)
                * Math.min(attackRangeY(skill) / 2, Math.abs(actor.location.y - y));
        if (target == null) {
            return movement.moveTo(castingX, castingY, 0);
        }
        Map map = actor.zone.map;
        int floor = map.findGroundY(castingX, y - 8);
        if (floor >= 0 && inAttackRange(skill, xOffset, Math.abs(floor - y))) {
            castingY = floor;
        }
        boolean moving = movement.approachMob(target, castingX, castingY, now);
        if (!moving) {
            skipUnreachableMob(target, now);
        }
        return moving;
    }

    private void skipUnreachableMob(Mob target, long now) {
        stalledMob = target;
        skipMobUntil = now + AVOID_STALLED_MOB_MS;
    }

    private boolean retreatFrom(int x, int y, boolean preferGround) {
        int direction = actor.location.x < x ? -1 : 1;
        int maxX = actor.zone.map.mapWidth - 1;
        if (actor.location.x + direction * 80 < 0 || actor.location.x + direction * 80 > maxX) {
            direction = -direction;
        }
        int retreatX = Math.max(0, Math.min(maxX, x + direction * (CLOSE_FIGHT_RANGE + 50)));
        if (Math.abs(retreatX - x) <= Math.abs(actor.location.x - x)) {
            return false;
        }
        int retreatY = Math.min(y, actor.location.y);
        if (preferGround) {
            int floor = actor.zone.map.findGroundY(retreatX, actor.location.y - 8);
            if (floor >= 0) {
                retreatY = floor;
            }
        }
        return movement.moveTo(retreatX, retreatY, 12);
    }

    boolean recover() {
        boolean flagFight = movement.isBlackFlagEnabled() && actor.cFlag == 8;
        if (actor.effectSkill.isCharging) {
            if (actor.pvp != null || unsafeToCharge(actor.zone) || flagFight && pvp.nearOpponent()) {
                EffectSkillService.gI().stopCharge(actor);
                return false;
            }
            return true;
        }
        if (actor.nPoint.hp * 2L > actor.nPoint.hpMax && actor.nPoint.mp * 3L > actor.nPoint.mpMax) {
            return false;
        }
        if (tryEatPea()) {
            return true;
        }
        if (flagFight && pvp.nearOpponent()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (flagFight && now >= nextAttackAt && pvp.tryHeal()) {
            nextAttackAt = now + ATTACK_INTERVAL_MS;
            return true;
        }
        return actor.pvp == null && !MapService.gI().isHome(actor.zone.map.mapId)
                && !inCloseFight() && !unsafeToCharge(actor.zone) && trySelfSkill(Skill.TAI_TAO_NANG_LUONG);
    }

    boolean advancePvpCast(long now) {
        return pvp.advance(now);
    }

    private boolean tryEatPea() {
        if (!Util.canDoWithTime(actor.lastTimeEatPea, 1_200) || actor.inventory == null) {
            return false;
        }
        for (Item item : actor.inventory.itemsBag) {
            if (item != null && item.isNotNullItem() && item.template.type == 6) {
                if (item.quantity <= 0 || item.template.strRequire > actor.nPoint.power) {
                    return false;
                }
                movement.stopMoving();
                UseItem.gI().eatPea(actor);
                return true;
            }
        }
        return false;
    }

    private boolean unsafeToCharge(Zone zone) {
        for (Mob mob : zone.mobs) {
            if (isFarmable(mob) && !mob.isDie() && mob.location != null
                    && (mob.tempId > 18 || mob.tempId > 9 && mob.type == 4)
                    && Util.getDistance(actor, mob) <= 105) {
                return true;
            }
        }
        for (Player boss : zone.getBosses()) {
            if (boss.zone == zone && boss.typePk == ConstPlayer.PK_ALL && !boss.isDie() && boss.location != null
                    && Util.getDistance(actor, boss) <= 260) {
                return true;
            }
        }
        return false;
    }

    private boolean trySelfSkill(byte id) {
        if (actor.playerSkill == null || System.currentTimeMillis() < nextAttackAt) {
            return false;
        }
        Skill skill = actor.playerSkill.getSkillbyId(id);
        if (!usable(skill) || skill.template.type != 3) {
            return false;
        }
        Skill previous = actor.playerSkill.skillSelect;
        actor.playerSkill.skillSelect = skill;
        if (SkillService.gI().useSkill(actor, null, null, -1, null)) {
            movement.stopMoving();
            nextAttackAt = System.currentTimeMillis() + ATTACK_INTERVAL_MS;
            return true;
        }
        actor.playerSkill.skillSelect = previous;
        return false;
    }

    boolean hasAffordableAttack() {
        if (actor.playerSkill == null) {
            return false;
        }
        Skill previous = actor.playerSkill.skillSelect;
        try {
            for (Skill skill : actor.playerSkill.skills) {
                if (usableAttack(skill)) {
                    actor.playerSkill.skillSelect = skill;
                    if (SkillService.gI().canUseSkillWithMana(actor)) {
                        return true;
                    }
                }
            }
            return false;
        } finally {
            actor.playerSkill.skillSelect = previous;
        }
    }

    private boolean usable(Skill skill) {
        return skill != null && skill.point > 0 && skill.skillId != -1 && skill.template != null
                && actor.nPoint.power >= skill.getEditedPowerRequire();
    }

    private boolean usableAttack(Skill skill) {
        return usable(skill) && skill.template.type == 1 && (isMelee(skill) || skill.template.id == Skill.KAMEJOKO
                || skill.template.id == Skill.MASENKO || skill.template.id == Skill.ANTOMIC);
    }

    private double attackScore(Skill skill, int targetHp) {
        long damage = estimateDamage(skill);
        long mana = switch (skill.template.manaUseType) {
            case 1 -> actor.nPoint.mpMax * (long) skill.getManaUse() / 100;
            case 2 -> actor.nPoint.mp;
            default -> skill.getManaUse();
        };
        long usefulDamage = Math.min(Math.max(1, targetHp), damage);
        if (skill.template.id == Skill.KAIOKEN) {
            mana += actor.nPoint.mpMax / 10;
        }
        double cost = 8.0 * Math.max(0, mana) / Math.max(1, actor.nPoint.mpMax);
        return usefulDamage / (1.0 + cost * (actor.nPoint.mp * 3L <= actor.nPoint.mpMax ? 3 : 1));
    }

    private long estimateDamage(Skill skill) {
        int percent = skill.getDamage();
        return Math.max(1, actor.nPoint.dame * (long) (percent > 0 ? percent : 100) / 100);
    }

    private long estimatedRetaliation(Mob mob, long now) {
        if (mob.tempId == ConstMob.MOC_NHAN || mob.tempId == ConstMob.BU_NHIN_MA_QUAI) {
            return 0;
        }
        boolean elite = mob.lvMob > 0 && actor.charms.tdOaiHung < now && !MapService.gI().isMapPhoBan(mob.zone.map.mapId);
        long damage = elite ? actor.nPoint.hpMax / 10 : mob.point.dame != 0 ? mob.point.dame
                : mob.point.maxHp * (long) mob.pDame / 100;
        return Math.max(1, damage - actor.nPoint.def);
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
        int range = nativeRange(skill);
        return dx <= attackRangeX(skill) && dy <= attackRangeY(skill) && dx * 1L * dx + dy * 1L * dy <= range * range;
    }

    private static int nativeRange(Skill skill) {
        return isMelee(skill) ? Skill.RANGE_ATTACK_CHIEU_DAM : Skill.RANGE_ATTACK_CHIEU_CHUONG;
    }

    private static int attackRangeX(Skill skill) {
        return skill.hasCustomRange() ? skill.balance().dx()
                : skill.dx > 0 ? Math.min(skill.dx, nativeRange(skill)) : nativeRange(skill);
    }

    private static int attackRangeY(Skill skill) {
        return skill.hasCustomRange() ? skill.balance().dy()
                : skill.dy > 0 ? Math.min(skill.dy, nativeRange(skill)) : nativeRange(skill);
    }

    static boolean isFarmable(Mob mob) {
        return mob != null && !mob.isBigBoss() && mob.tempId != ConstMob.MOC_NHAN
                && mob.tempId != ConstMob.BU_NHIN_MA_QUAI && mob.tempId != ConstMob.CO_MAY_HUY_DIET;
    }
}
