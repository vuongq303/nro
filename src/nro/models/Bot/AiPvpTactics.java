package nro.models.Bot;

import nro.models.consts.ConstPlayer;
import nro.models.interfaces.IPVP;
import nro.models.map.Zone;
import nro.models.player.Player;
import nro.models.services.SkillService;
import nro.models.skill.PlayerSkill;
import nro.models.skill.Skill;
import nro.models.utils.SkillUtil;
import nro.models.utils.Util;

/** Chooses race abilities for AI PvP using the ordinary skill engine. */
final class AiPvpTactics {

    private static final int CLOSE_THREAT = 300;
    private static final int CAST_DAMAGE_DISTANCE = 240;
    private static final int PREPARATION_GRACE_MS = 2_000;
    private static final int QCKK_PREPARE_MS = 4_000;
    private static final int MAKANKOSAPPO_PREPARE_MS = 3_000;
    private static final int SELF_DESTRUCTION_PREPARE_MS = 2_000;

    private final Player actor;
    private final AiCombat movement;
    private Preparation preparation;

    private record Preparation(Skill skill, Player target, PlayerSkill learned, Zone zone, IPVP match, long transfer,
            long started, int duration, int x, int y) {}

    AiPvpTactics(Player actor, AiCombat movement) {
        this.actor = actor;
        this.movement = movement;
    }

    boolean advance(long now) {
        if (preparation != null) {
            Preparation cast = preparation;
            if (!canCast() || actor.zone != cast.zone() || actor.pvp != cast.match()
                    || actor.timeChangeZone != cast.transfer() || actor.playerSkill != cast.learned()
                    || !movement.canUsePvpTacticsAgainst(cast.target()) || preparationTime(cast.skill()) != cast.started()
                    || Math.abs(actor.location.x - cast.x()) > 12 || Math.abs(actor.location.y - cast.y()) > 12
                    || now - cast.started() > cast.duration() + PREPARATION_GRACE_MS) {
                cancel(cast);
                return false;
            }
            if (now - cast.started() < cast.duration()) {
                return true;
            }
            preparation = null;
            if (!inRange(cast.skill(), cast.target()) || !ready(cast.skill()) || !cast(cast.skill(), cast.target())) {
                cancel(cast);
            }
            return true;
        }
        return movement.usesPvpTactics() && !actor.isDie() && actor.effectSkill != null
                && (actor.newSkill != null && actor.newSkill.isStartSkillSpecial
                || actor.effectSkill.isUseMafuba || actor.effectSkill.isUseSkillMonkey);
    }

    boolean act(Player enemy) {
        if (!canCast() || !movement.canUsePvpTacticsAgainst(enemy) || enemy.effectSkill == null) {
            return false;
        }
        int distance = Util.getDistance(actor, enemy);
        boolean controlled = enemy.effectSkill.isHaveEffectSkill();
        boolean dangerous = closeDamageThreat(enemy, distance);
        boolean durable = enemy.nPoint.hp > actor.nPoint.dame || enemy.effectSkill.isShielding;
        if (dangerous && actor.nPoint.hp * 5L <= actor.nPoint.hpMax * 3L && !actor.effectSkill.isShielding
                && !controlled && castSelf(Skill.KHIEN_NANG_LUONG)) {
            return true;
        }
        return switch (actor.gender) {
            case ConstPlayer.TRAI_DAT -> earth(enemy, distance, controlled, dangerous, durable);
            case ConstPlayer.NAMEC -> namek(enemy, distance, controlled, durable);
            case ConstPlayer.XAYDA -> xayda(enemy, distance, controlled, dangerous, durable);
            default -> false;
        };
    }

    private boolean earth(Player enemy, int distance, boolean controlled, boolean dangerous, boolean durable) {
        if (!controlled && distance > 65 && distance <= CAST_DAMAGE_DISTANCE
                && castAt(Skill.DICH_CHUYEN_TUC_THOI, enemy)) {
            return true;
        }
        if (!controlled && (dangerous || enemyPreparing(enemy) || nearbyOpponents(160) > 1)
                && !enemy.nPoint.khangTDHS && castAt(Skill.THAI_DUONG_HA_SAN, enemy)) {
            return true;
        }
        if (!controlled && distance <= CAST_DAMAGE_DISTANCE && (durable || enemyPreparing(enemy))
                && castAt(Skill.THOI_MIEN, enemy)) {
            return true;
        }
        if (!enemy.effectSkill.isShielding && durable && (controlled || distance >= 110)) {
            if (controlled && standing() && begin(Skill.QUA_CAU_KENH_KHI, enemy, QCKK_PREPARE_MS)) {
                return true;
            }
            return distance >= 35 && castAt(Skill.SUPER_KAME, enemy);
        }
        return false;
    }

    private boolean namek(Player enemy, int distance, boolean controlled, boolean durable) {
        if (durable && distance <= CLOSE_THREAT && !enemy.effectSkill.isSocola && castAt(Skill.SOCOLA, enemy)) {
            return true;
        }
        if (durable && !controlled && distance <= 210 && actor.nPoint.mp * 2L >= actor.nPoint.mpMax
                && (actor.mobMe == null || actor.mobMe.isDie()) && castSelf(Skill.DE_TRUNG)) {
            return true;
        }
        if (durable && !controlled && distance <= 180
                && (enemy.nPoint.dame >= actor.nPoint.dame || nearbyOpponents(160) > 1)
                && castAt(Skill.MA_PHONG_BA, enemy)) {
            return true;
        }
        return durable && !enemy.effectSkill.isShielding && distance <= CAST_DAMAGE_DISTANCE && standing()
                && actor.nPoint.mp * 2L >= actor.nPoint.mpMax
                && (controlled || enemy.nPoint.hp <= actor.nPoint.dame * 2L)
                && begin(Skill.MAKANKOSAPPO, enemy, MAKANKOSAPPO_PREPARE_MS);
    }

    private boolean xayda(Player enemy, int distance, boolean controlled, boolean dangerous, boolean durable) {
        if (durable && distance <= CLOSE_THREAT && !actor.effectSkill.useTroi
                && !actor.effectSkill.isMonkey && !actor.effectSkill.isUseSkillMonkey
                && (distance >= 70 || controlled || actor.effectSkill.isShielding) && castSelf(Skill.BIEN_KHI)) {
            return true;
        }
        if (!controlled && !actor.effectSkill.useTroi && !enemyPreparing(enemy) && durable
                && castAt(Skill.TROI, enemy)) {
            return true;
        }
        if (!actor.effectSkill.useTroi && distance <= 230 && actor.effectSkill.tiLeHPHuytSao == 0
                && (dangerous || durable) && safeWhistle() && castSelf(Skill.HUYT_SAO)) {
            return true;
        }
        if (!enemy.effectSkill.isShielding && standing() && dangerous && actor.nPoint.hp * 3L <= actor.nPoint.hpMax
                && (controlled || nearbyOpponents(160) > 1) && enemy.nPoint.hp <= explosionDamage()
                && begin(Skill.TU_SAT, enemy, SELF_DESTRUCTION_PREPARE_MS)) {
            return true;
        }
        return durable && !enemy.effectSkill.isShielding && (controlled || distance >= 100)
                && distance >= 24 && castAt(Skill.LIEN_HOAN_CHUONG, enemy);
    }

    boolean tryHeal() {
        return canCast() && actor.gender == ConstPlayer.NAMEC && actor.nPoint.hp * 2L <= actor.nPoint.hpMax
                && !nearOpponent() && castAt(Skill.TRI_THUONG, actor);
    }

    boolean nearOpponent() {
        return actor.zone != null && actor.location != null && nearbyOpponents(CLOSE_THREAT) > 0;
    }

    private int nearbyOpponents(int radius) {
        int count = 0;
        for (Player other : actor.zone.getPlayers()) {
            if (other != actor && other.zone == actor.zone && other.location != null && !other.beforeDispose
                    && other.nPoint != null && !other.isDie() && Util.getDistance(actor, other) <= radius
                    && SkillService.gI().canAttackPlayer(actor, other)) {
                count++;
            }
        }
        return count;
    }

    private boolean safeWhistle() {
        if (actor.pvp instanceof AiTournamentMatch) {
            return true;
        }
        for (Player other : actor.zone.getHumanoids()) {
            if (other != actor && other.zone == actor.zone && !other.beforeDispose && other.effectSkill != null
                    && (other.effectSkill.useTroi || other.isPl() && other.cFlag == actor.cFlag)) {
                return false;
            }
        }
        return true;
    }

    private boolean castSelf(byte id) {
        Skill skill = learned(id);
        return ready(skill) && cast(skill, null);
    }

    private boolean castAt(byte id, Player target) {
        Skill skill = learned(id);
        return skill != null && inRange(skill, target) && ready(skill) && cast(skill, target);
    }

    private boolean begin(byte id, Player enemy, int duration) {
        Skill skill = learned(id);
        if (skill == null || preparation != null || preparationTime(skill) != 0 || !inRange(skill, enemy)
                || !ready(skill) || !cast(skill, enemy)) {
            return false;
        }
        long started = preparationTime(skill);
        if (started == 0) {
            return false;
        }
        preparation = new Preparation(skill, enemy, actor.playerSkill, actor.zone, actor.pvp, actor.timeChangeZone,
                started, duration, actor.location.x, actor.location.y);
        return true;
    }

    private boolean cast(Skill skill, Player target) {
        movement.stopMoving();
        Skill previous = actor.playerSkill.skillSelect;
        actor.playerSkill.skillSelect = skill;
        Player focus = skill.template.type == 3 ? null : target;
        if (SkillService.gI().useSkill(actor, focus, null, -1, null)) {
            return true;
        }
        actor.playerSkill.skillSelect = previous;
        return false;
    }

    private Skill learned(byte id) {
        Skill skill = actor.playerSkill.getSkillbyId(id);
        return skill != null && skill.template != null && skill.skillId >= 0 && skill.point > 0
                && actor.nPoint.power >= skill.getPowerRequire() ? skill : null;
    }

    private boolean ready(Skill skill) {
        if (skill == null) {
            return false;
        }
        var learned = actor.playerSkill;
        Skill previous = learned.skillSelect;
        learned.skillSelect = skill;
        try {
            SkillService rules = SkillService.gI();
            return rules.canUseSkillWithMana(actor) && rules.canUseSkillWithCooldown(actor);
        } finally {
            learned.skillSelect = previous;
        }
    }

    private boolean inRange(Skill skill, Player target) {
        int dx = Math.abs(actor.location.x - target.location.x);
        int dy = Math.abs(actor.location.y - target.location.y);
        return switch (skill.template.id) {
            case Skill.THAI_DUONG_HA_SAN -> skill.inRange(dx, dy)
                    && Util.getDistance(actor, target) <= skill.effectRadius(SkillUtil.getRangeStun(skill.point));
            case Skill.TU_SAT -> skill.inRange(dx, dy) && Util.getDistance(actor, target)
                    <= skill.effectRadius(SkillUtil.getRangeBom(skill.point)) + (actor.setClothes.cadicM >= 2 ? 200 : 0);
            case Skill.MA_PHONG_BA -> withinListedRange(skill, dx, dy)
                    && Util.getDistance(actor, target) <= skill.effectRadius(500);
            case Skill.SUPER_KAME, Skill.LIEN_HOAN_CHUONG -> dx > 0 && withinListedRange(skill, dx, dy)
                    && dx <= skill.rangeX(skill.point + 400) && dy <= skill.rangeY(Math.abs(target.location.y));
            default -> withinListedRange(skill, dx, dy);
        };
    }

    private static boolean withinListedRange(Skill skill, int dx, int dy) {
        return dx <= skill.rangeX(Math.max(0, skill.dx)) && dy <= skill.rangeY(Math.max(0, skill.dy));
    }

    private long preparationTime(Skill skill) {
        PlayerSkill learned = actor.playerSkill;
        return switch (skill.template.id) {
            case Skill.QUA_CAU_KENH_KHI -> learned.prepareQCKK ? learned.lastTimePrepareQCKK : 0;
            case Skill.MAKANKOSAPPO -> learned.prepareLaze ? learned.lastTimePrepareLaze : 0;
            case Skill.TU_SAT -> learned.prepareTuSat ? learned.lastTimePrepareTuSat : 0;
            default -> 0;
        };
    }

    private void cancel(Preparation cast) {
        preparation = null;
        if (actor.playerSkill != cast.learned() || preparationTime(cast.skill()) != cast.started()) {
            return;
        }
        PlayerSkill learned = cast.learned();
        switch (cast.skill().template.id) {
            case Skill.QUA_CAU_KENH_KHI -> learned.prepareQCKK = false;
            case Skill.MAKANKOSAPPO -> learned.prepareLaze = false;
            case Skill.TU_SAT -> learned.prepareTuSat = false;
            default -> {
            }
        }
    }

    private long explosionDamage() {
        int setBonus = switch (actor.setClothes.cadicM) {
            case 4 -> 20;
            case 5 -> 50;
            default -> 0;
        };
        return actor.nPoint.hp + actor.nPoint.hpMax * (long) setBonus / 100;
    }

    private boolean canCast() {
        return !actor.beforeDispose && actor.zone != null && actor.location != null && actor.nPoint != null
                && actor.playerSkill != null && actor.effectSkill != null && !actor.isDie()
                && !actor.effectSkill.isHaveEffectSkill() && !actor.effectSkill.isUseMafuba
                && (actor.newSkill == null || !actor.newSkill.isStartSkillSpecial);
    }

    private boolean standing() {
        int y = actor.location.y;
        int floor = actor.zone.map.findGroundY(actor.location.x, y - 8);
        return floor >= 0 && floor <= y;
    }

    private boolean closeDamageThreat(Player enemy, int distance) {
        return distance <= CLOSE_THREAT && Math.max(0, enemy.nPoint.dame) * 3L >= actor.nPoint.hp;
    }

    private static boolean enemyPreparing(Player enemy) {
        return enemy.playerSkill != null && (enemy.playerSkill.prepareQCKK || enemy.playerSkill.prepareLaze
                || enemy.playerSkill.prepareTuSat) || enemy.newSkill != null && enemy.newSkill.isStartSkillSpecial;
    }
}
