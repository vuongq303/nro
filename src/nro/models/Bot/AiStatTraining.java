package nro.models.Bot;

import nro.models.consts.ConstTask;
import nro.models.player.NPoint;
import nro.models.player.Player;
import nro.models.services.TaskService;

final class AiStatTraining {

    private static final byte HP = 0;
    private static final byte KI = 1;
    private static final byte DAMAGE = 2;
    private static final byte DEFENSE = 3;
    private static final byte CRITICAL = 4;
    private static final int VITALS_PER_POINT = 20;
    private static final short MAX_BATCH = 20;
    private static final int CAPSULE_QUEST_DAMAGE = 35_000;

    // Base HP, KI and damage on native character creation, before equipment bonuses.
    private static final int[][] STARTING_STATS = {{200, 100, 10}, {100, 200, 10}, {100, 100, 15}};
    private static final int[] ADVENTURER_WEIGHTS = {6, 5, 6};
    private static final int[] FARMER_WEIGHTS = {4, 5, 8};
    private static final int[] FIGHTER_WEIGHTS = {6, 4, 8};
    private static final int[] SUPPORT_WEIGHTS = {6, 8, 5};

    private AiStatTraining() {
    }

    static boolean tutorial(Player actor) {
        NPoint points = actor.nPoint;
        if (points.limitPower == NPoint.MAX_LIMIT && points.hpg >= points.getHpMpLimit()
                && points.mpg >= points.getHpMpLimit() && points.dameg >= points.getDameLimit()) {
            // This objective is already fulfilled by the maximum base stats.
            TaskService tasks = TaskService.gI();
            tasks.checkDoneTaskUseTiemNang(actor);
            return tasks.getIdTask(actor) != ConstTask.TASK_3_0;
        }
        return increase(points, DAMAGE, 1, 0) || increase(points, HP, 1, 0) || increase(points, KI, 1, 0);
    }

    static boolean capsuleQuest(Player actor, long reserve) {
        NPoint points = actor.nPoint;
        if (points.dameg >= CAPSULE_QUEST_DAMAGE) {
            TaskService service = TaskService.gI();
            service.checkDoneTaskNangCS(actor);
            return service.getIdTask(actor) != ConstTask.TASK_27_0;
        }
        return increase(points, DAMAGE, Math.min(MAX_BATCH, CAPSULE_QUEST_DAMAGE - points.dameg), reserve);
    }

    static boolean train(Player actor, String profile, long reserve) {
        NPoint points = actor.nPoint;
        if (points.tiemNang <= reserve) {
            return false;
        }
        int[] starting = STARTING_STATS[actor.gender];
        int[] weights = switch (profile) {
            case "farmer" -> FARMER_WEIGHTS;
            case "fighter" -> FIGHTER_WEIGHTS;
            case "support" -> SUPPORT_WEIGHTS;
            default -> ADVENTURER_WEIGHTS;
        };
        double hp = points.hpg / ((double) starting[HP] * weights[HP]);
        double ki = points.mpg / ((double) starting[KI] * weights[KI]);
        double damage = points.dameg / ((double) starting[DAMAGE] * weights[DAMAGE]);
        if (points.hpMax > 0 && (long) points.hp * 3 <= points.hpMax) {
            hp *= 0.7;
        }
        var selected = actor.playerSkill.skillSelect;
        boolean needsKi = selected != null && selected.template != null && selected.template.manaUseType == 0
                && selected.point > 0 && selected.getManaUse() * 3L > points.mpMax;
        if (needsKi || (points.mpMax > 0 && (long) points.mp * 3 <= points.mpMax)) {
            ki *= 0.7;
        }

        double[] scores = {hp, ki, damage};
        for (int attempt = 0; attempt < scores.length; attempt++) {
            byte stat = DAMAGE;
            if (scores[HP] < scores[stat]) {
                stat = HP;
            }
            if (scores[KI] < scores[stat]) {
                stat = KI;
            }
            int size = switch (stat) {
                case HP -> points.hpg / (VITALS_PER_POINT * 5);
                case KI -> points.mpg / (VITALS_PER_POINT * 5);
                default -> points.dameg / 5;
            };
            if (increase(points, stat, Math.max(1, Math.min(MAX_BATCH, size)), reserve)) {
                return true;
            }
            scores[stat] = Double.POSITIVE_INFINITY;
        }

        // Leave auxiliary stats to ticks when none of the main combat stats can be bought.
        return (points.defg < points.dameg / 50 && increase(points, DEFENSE, 1, reserve))
                || (points.critg < points.dameg / 250 && increase(points, CRITICAL, 1, reserve));
    }

    private static boolean increase(NPoint points, byte stat, int desired, long reserve) {
        int room = switch (stat) {
            case HP -> (points.getHpMpLimit() - points.hpg) / VITALS_PER_POINT;
            case KI -> (points.getHpMpLimit() - points.mpg) / VITALS_PER_POINT;
            case DAMAGE -> points.getDameLimit() - points.dameg;
            case DEFENSE -> points.getDefLimit() - points.defg;
            default -> points.getCritLimit() - points.critg;
        };
        for (int count = Math.min(desired, room); count > 0; count /= 2) {
            if (points.increasePoint(stat, (short) count, null, reserve)) {
                return true;
            }
        }
        return false;
    }
}
