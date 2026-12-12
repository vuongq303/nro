package nro.models.Bot;

import nro.models.consts.ConstMap;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstTask;
import nro.models.item.Item;
import nro.models.map.service.NpcManager;
import nro.models.npc.MagicTree;
import nro.models.npc.Npc;
import nro.models.npc_list.DauThan;
import nro.models.player.Player;
import nro.models.services.ItemService;
import nro.models.services.TaskService;
import nro.models.utils.Util;

public final class AiMagicTree {

    private static final int LOW_BEAN_STOCK = 2;
    private static final int MIN_TRIP_HARVEST = 3;
    private static final int NPC_RANGE = 48;
    private static final long CHECK_INTERVAL_MS = 20_000;
    private static final long TRIP_LIMIT_MS = 90_000;
    private static final long FAILED_TRIP_PAUSE_MS = 120_000;
    private static final long MIN_ACCELERATION_SAVING_MS = 30 * 60_000;
    private static final int MAX_ACCELERATION_GEMS = 50;

    private long nextCheckAt;
    private long tripUntil;

    public boolean update(Player actor, AiCombat combat, String profile) {
        long now = System.currentTimeMillis();
        if (now < nextCheckAt || actor.beforeDispose || actor.zone == null || actor.magicTree == null
                || !(actor.getSession() instanceof AiPlayerSession session) || session.player != actor
                || !session.isConnected() || actor.isDie() || actor.pvp != null
                || actor.effectSkill.isHaveEffectSkill()) {
            return false;
        }
        int task = TaskService.gI().getIdTask(actor);
        if (task < ConstTask.TASK_3_0) {
            return false;
        }
        int home = actor.gender + 21;
        boolean atHome = actor.zone.map.mapId == home;
        if (!atHome && (task < ConstTask.TASK_7_0 || actor.zone.map.type != ConstMap.MAP_NORMAL
                || actor.zone.map.planetId != actor.gender)) {
            return defer(now, FAILED_TRIP_PAUSE_MS);
        }

        MagicTree tree = actor.magicTree;
        int homeStockTarget = "support".equals(profile) ? 12 : 10;
        synchronized (tree) {
            if (chooseAction(actor, tree, atHome, homeStockTarget) == null) {
                return defer(now, CHECK_INTERVAL_MS);
            }
        }
        if (tripUntil == 0) {
            tripUntil = now + TRIP_LIMIT_MS;
        } else if (now >= tripUntil) {
            return defer(now, FAILED_TRIP_PAUSE_MS);
        }
        if (!atHome) {
            return combat.travelTo(home) || defer(now, FAILED_TRIP_PAUSE_MS);
        }
        Npc npc = NpcManager.getByIdAndMap(ConstNpc.DAU_THAN, home);
        if (!(npc instanceof DauThan)) {
            return defer(now, FAILED_TRIP_PAUSE_MS);
        }
        if (Util.getDistance(actor, npc) > NPC_RANGE) {
            return combat.moveTo(npc.cx, npc.cy, NPC_RANGE) || defer(now, FAILED_TRIP_PAUSE_MS);
        }

        boolean changed;
        synchronized (tree) {
            Action action = chooseAction(actor, tree, true, homeStockTarget);
            changed = action != null && perform(actor, npc, tree, action);
        }
        tripUntil = 0;
        nextCheckAt = now + CHECK_INTERVAL_MS;
        if (changed) {
            AiPlayerRepository.save(actor);
        }
        return changed;
    }

    private boolean defer(long now, long delay) {
        nextCheckAt = now + delay;
        tripUntil = 0;
        return false;
    }

    private static Action chooseAction(Player actor, MagicTree tree, boolean atHome, int homeStockTarget) {
        int level = tree.level;
        if (level < 1 || level > MagicTree.MAX_LEVEL) {
            return null;
        }
        int stock = usableStock(actor, homeStockTarget);
        boolean lowStock = stock <= LOW_BEAN_STOCK;
        boolean usefulUpgrade = level < MagicTree.MAX_LEVEL
                && restorePerBean(level) * 3L < Math.max(actor.nPoint.hpMax, actor.nPoint.mpMax);
        if (tree.isUpgrade) {
            return lowStock && usefulUpgrade && tree.getRemainingUpgradeMillis() >= MIN_ACCELERATION_SAVING_MS
                    && tree.getFastUpgradeGemCost() <= MAX_ACCELERATION_GEMS
                    && AiBudget.canSpendGems(actor, tree.getFastUpgradeGemCost()) ? Action.ACCELERATE : null;
        }
        if ((atHome ? stock < homeStockTarget && tree.currPeas > 0 : lowStock && tree.currPeas >= MIN_TRIP_HARVEST)
                && canHarvestToBag(actor, level)) {
            return Action.HARVEST;
        }
        return usefulUpgrade && (atHome || lowStock && tree.currPeas == 0)
                && AiBudget.canSpendGold(actor, tree.getUpgradeGoldCost()) ? Action.UPGRADE : null;
    }

    private static int restorePerBean(int level) {
        return MagicTree.PEA_PARAM[level - 1] * (level <= 2 ? 1 : 1_000);
    }

    private static int usableStock(Player actor, int target) {
        int count = 0;
        for (Item item : actor.inventory.itemsBag) {
            if (item != null && item.isNotNullItem() && item.template.type == 6 && item.quantity > 0
                    && item.template.strRequire <= actor.nPoint.power) {
                if (item.quantity >= target - count) {
                    return target;
                }
                count += item.quantity;
            }
        }
        return count;
    }

    private static boolean canHarvestToBag(Player actor, int level) {
        short templateId = MagicTree.PEA_TEMP[level - 1];
        var template = ItemService.gI().getTemplate(templateId);
        if (template == null || template.strRequire > actor.nPoint.power) {
            return false;
        }
        for (Item item : actor.inventory.itemsBag) {
            if (item == null || !item.isNotNullItem()) {
                return true;
            }
            if (template.isUpToUp && item.template.id == templateId && item.quantity < 99_999
                    && item.itemOptions.size() == 1) {
                Item.ItemOption option = item.itemOptions.get(0);
                if (option.optionTemplate != null && option.optionTemplate.id == (level <= 2 ? 48 : 2)
                        && option.param == MagicTree.PEA_PARAM[level - 1]) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean perform(Player actor, Npc npc, MagicTree tree, Action action) {
        actor.idMark.setIndexMenu(-1);
        npc.openBaseMenu(actor);
        int menu = actor.idMark.getIndexMenu();
        if (action == Action.ACCELERATE) {
            if (menu == ConstNpc.MAGIC_TREE_UPGRADE) {
                byte level = tree.level;
                npc.confirmMenu(actor, 0);
                return tree.level != level;
            }
            return false;
        }
        if (menu != ConstNpc.MAGIC_TREE_NON_UPGRADE_LEFT_PEA
                && menu != ConstNpc.MAGIC_TREE_NON_UPGRADE_FULL_PEA) {
            return false;
        }
        if (action == Action.HARVEST) {
            int peas = tree.currPeas;
            npc.confirmMenu(actor, 0);
            return tree.currPeas < peas;
        }
        npc.confirmMenu(actor, 1);
        if (actor.idMark.getIndexMenu() == ConstNpc.MAGIC_TREE_CONFIRM_UPGRADE) {
            npc.confirmMenu(actor, 0);
            return tree.isUpgrade;
        }
        return false;
    }

    private enum Action {
        HARVEST, UPGRADE, ACCELERATE
    }
}
