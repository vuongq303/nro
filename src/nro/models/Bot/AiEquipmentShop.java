package nro.models.Bot;

import java.util.HashSet;
import java.util.Set;
import nro.models.consts.ConstMap;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstTask;
import nro.models.item.Item;
import nro.models.map.Zone;
import nro.models.map.service.NpcManager;
import nro.models.npc.Npc;
import nro.models.player.Player;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.TaskService;
import nro.models.shop.ItemShop;
import nro.models.shop.Shop;
import nro.models.shop.ShopService;
import nro.models.shop.TabShop;
import nro.models.utils.Util;

/** Plans ordinary equipment purchases and completes them at the native vendor. */
final class AiEquipmentShop {

    private static final int SHOP_RANGE = 45;
    private static final int TRIP_LIMIT_MS = 120_000;
    private static final int SHOP_REVIEW_MS = 35_000;
    private static final int SHOP_BACKOFF_MS = 90_000;
    private static final byte NORMAL_SHOP = 0;
    private static final byte GOLD = 0;
    private static final byte GEM = 1;

    private record Vendor(int mapId, int npcId, String tag, byte currency, int firstTab, int lastTab) {
        boolean sellsIn(TabShop tab) {
            return tab != null && tab.id >= firstTab && tab.id <= lastTab;
        }
    }

    private static final Vendor[] VILLAGE_SHOPS = {
        new Vendor(ConstMap.LANG_ARU, ConstNpc.BUNMA, "BUNMA", GOLD, 1, 2),
        new Vendor(ConstMap.LANG_MORI, ConstNpc.DENDE, "DENDE", GOLD, 4, 5),
        new Vendor(ConstMap.LANG_KAKAROT, ConstNpc.APPULE, "APPULE", GOLD, 7, 8)
    };
    private static final Vendor[] COSTUME_SHOPS = {
        new Vendor(ConstMap.DAO_KAME, ConstNpc.SANTA, "SANTA", GEM, 18, 18),
        new Vendor(ConstMap.DAO_GURU, ConstNpc.SANTA, "SANTA", GEM, 18, 18),
        new Vendor(ConstMap.VACH_NUI_DEN, ConstNpc.SANTA, "SANTA", GEM, 18, 18)
    };

    private Vendor destination;
    private long tripDeadline;
    private long nextReview;

    /** Returns true for a shop trip, an approach to the vendor, or a completed purchase. */
    boolean update(Player actor, AiCombat combat, String profile) {
        if (actor.zone == null || actor.location == null || actor.beforeDispose || actor.idMark == null
                || actor.nPoint == null || actor.isDie() || actor.pvp != null || actor.gender < 0
                || actor.gender >= VILLAGE_SHOPS.length || TaskService.gI().getIdTask(actor) < ConstTask.TASK_1_0) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (destination == null && now < nextReview) {
            return false;
        }
        if (InventoryService.gI().getCountEmptyBag(actor) <= 0) {
            finishTrip(now, SHOP_BACKOFF_MS);
            return false;
        }
        if (destination == null) {
            destination = chooseVendor(actor, profile);
            if (destination == null) {
                finishTrip(now, SHOP_REVIEW_MS);
                return false;
            }
            tripDeadline = now + TRIP_LIMIT_MS;
        }
        if (now >= tripDeadline) {
            finishTrip(now, SHOP_BACKOFF_MS);
            return false;
        }

        Vendor vendor = destination;
        Npc npc = NpcManager.getByIdAndMap(vendor.npcId(), vendor.mapId());
        Zone zone = actor.zone;
        if (npc != null && zone.map.mapId != vendor.mapId() && combat.travelTo(vendor.mapId())) {
            return true;
        }
        if (npc == null || zone.map.mapId != vendor.mapId()) {
            finishTrip(now, SHOP_BACKOFF_MS);
            return false;
        }
        if (Util.getDistance(actor, npc) > SHOP_RANGE) {
            if (combat.moveTo(npc.cx, npc.cy, SHOP_RANGE)) {
                return true;
            }
            finishTrip(now, SHOP_BACKOFF_MS);
            return false;
        }
        if (actor.effectSkill == null || actor.effectSkill.isHaveEffectSkill()) {
            return false;
        }
        boolean bought = buy(actor, zone, npc, vendor, profile);
        finishTrip(now, bought ? SHOP_REVIEW_MS : SHOP_BACKOFF_MS);
        return bought;
    }

    private void finishTrip(long now, int delay) {
        destination = null;
        nextReview = now + delay;
    }

    private Vendor chooseVendor(Player actor, String profile) {
        int planet = actor.zone.map.planetId;
        if (planet < 0 || planet >= COSTUME_SHOPS.length) {
            return null;
        }
        Vendor costume = COSTUME_SHOPS[planet];
        if (actor.zone.map.mapId == costume.mapId() && worthwhile(actor, costume, profile)) {
            return costume;
        }
        Vendor village = VILLAGE_SHOPS[actor.gender];
        if (planet == actor.gender && worthwhile(actor, village, profile)) {
            return village;
        }
        return worthwhile(actor, costume, profile) ? costume : null;
    }

    private boolean worthwhile(Player actor, Vendor vendor, String profile) {
        if (!canSpend(actor, vendor, 1) || NpcManager.getByIdAndMap(vendor.npcId(), vendor.mapId()) == null) {
            return false;
        }
        for (Shop shop : Manager.SHOPS) {
            if (shop.typeShop == NORMAL_SHOP && vendor.tag().equals(shop.tagName) && shop.npcId == vendor.npcId()) {
                return bestOffer(actor, shop, vendor, profile) != null;
            }
        }
        return false;
    }

    private boolean buy(Player actor, Zone zone, Npc npc, Vendor vendor, String profile) {
        var mark = actor.idMark;
        Shop previousShop = mark.getShopOpen();
        String previousTag = mark.getTagNameShop();
        Npc previousNpc = mark.getNpcChose();
        int previousMenu = mark.getIndexMenu();
        Shop opened = null;
        try {
            mark.setShopOpen(null);
            mark.setTagNameShop(null);
            mark.setIndexMenu(ConstNpc.IGNORE_MENU);
            npc.openBaseMenu(actor);
            if (actor.zone != zone || !mark.isBaseMenu()) {
                return false;
            }
            npc.confirmMenu(actor, 0);
            opened = mark.getShopOpen();
            if (actor.zone != zone || opened == null || !vendor.tag().equals(opened.tagName)
                    || opened.typeShop != NORMAL_SHOP || opened.npcId != vendor.npcId()) {
                return false;
            }
            synchronized (actor.inventory.itemsBag) {
                if (actor.zone != zone || actor.isDie() || Util.getDistance(actor, npc) > SHOP_RANGE
                        || InventoryService.gI().getCountEmptyBag(actor) <= 0) {
                    return false;
                }
                ItemShop offer = bestOffer(actor, opened, vendor, profile);
                if (offer == null) {
                    return false;
                }
                int id = offer.temp.id;
                long before = bagQuantity(actor, id);
                ShopService.gI().takeItem(actor, (byte) 0, id);
                return bagQuantity(actor, id) > before;
            }
        } finally {
            mark.setShopOpen(previousShop);
            mark.setTagNameShop(previousTag);
            mark.setNpcChose(previousNpc);
            mark.setIndexMenu(previousMenu);
            if (opened != null && opened != previousShop) {
                opened.dispose();
            }
        }
    }

    private ItemShop bestOffer(Player actor, Shop shop, Vendor vendor, String profile) {
        Set<Integer> seen = new HashSet<>();
        ItemShop best = null;
        long bestUpgrade = 1;
        ItemService items = ItemService.gI();
        for (TabShop tab : shop.tabShops) {
            for (ItemShop offer : tab.itemShops) {
                if (offer.temp == null || !seen.add((int) offer.temp.id) || !vendor.sellsIn(tab)
                        || !vendor.sellsIn(offer.tabShop) || offer.temp.type < 0 || offer.temp.type > 5
                        || offer.typeSell != vendor.currency() || !canSpend(actor, vendor, offer.cost)) {
                    continue;
                }
                Item gear = items.createItemFromItemShop(offer);
                items.finalizeNewItem(gear);
                long upgrade = AiInventory.upgradeOverOwned(actor, gear, profile);
                if (upgrade > bestUpgrade || upgrade == bestUpgrade && best != null && offer.cost < best.cost) {
                    best = offer;
                    bestUpgrade = upgrade;
                }
            }
        }
        return best;
    }

    private static boolean canSpend(Player actor, Vendor vendor, int cost) {
        return cost > 0 && (vendor.currency() == GOLD ? AiBudget.canSpendGold(actor, cost)
                : AiBudget.canSpendGems(actor, cost));
    }

    private static long bagQuantity(Player actor, int itemId) {
        long count = 0;
        for (Item item : actor.inventory.itemsBag) {
            if (item.isNotNullItem() && item.template.id == itemId) {
                count += item.quantity;
            }
        }
        return count;
    }
}
