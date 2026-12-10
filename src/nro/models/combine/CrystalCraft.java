package nro.models.combine;

import java.util.ArrayList;
import java.util.List;
import nro.models.item.Item;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.Service;
import nro.models.utils.Util;

final class CrystalCraft {

    private CrystalCraft() {
    }

    static Materials select(Player player, int firstId, int count, int catalystId) {
        List<Item> selection = player.combineNew.itemsCombine;
        if (selection.size() != 2) {
            return null;
        }
        Item crystal = null;
        Item catalyst = null;
        for (Item item : selection) {
            if (item == null || !item.isNotNullItem() || item.quantity < 1
                    || !player.inventory.itemsBag.contains(item)) {
                return null;
            }
            int id = item.template.id;
            if (id >= firstId && id < firstId + 7 && item.quantity >= count) {
                crystal = item;
            } else if (id == catalystId) {
                catalyst = item;
            }
        }
        return crystal != null && catalyst != null ? new Materials(crystal, catalyst, count) : null;
    }

    static void craft(Player player, int firstId, int count, int catalystId, int resultOffset,
                      int optionBonus, int gold, int gems, int chance, String materialsMessage) {
        List<Item> bag = player.inventory.itemsBag;
        synchronized (bag) {
            Materials materials = select(player, firstId, count, catalystId);
            if (materials == null) {
                Service.gI().sendThongBao(player, materialsMessage);
                return;
            }
            if (player.inventory.gold < gold || player.inventory.gem < gems) {
                Service.gI().sendThongBao(player, player.inventory.gold < gold
                        ? "Không đủ vàng để thực hiện" : "Không đủ ngọc để thực hiện");
                return;
            }
            ItemService items = ItemService.gI();
            Item repairedCrystal = items.copyItem(materials.crystal());
            items.restoreMissingItemOptions(repairedCrystal);
            Item result = items.createNewItem((short) (materials.crystal().template.id + resultOffset));
            for (Item.ItemOption option : repairedCrystal.itemOptions) {
                result.itemOptions.add(new Item.ItemOption(option.optionTemplate, option.param + optionBonus));
            }
            List<Placement> placements = planOutput(bag, materials, result);
            if (placements == null) {
                Service.gI().sendThongBao(player, "Hành trang không đủ chỗ để nhận Sao Pha Lê.");
                return;
            }

            InventoryService inventory = InventoryService.gI();
            player.inventory.subGold(gold);
            player.inventory.subGem(gems);
            materials.crystal().itemOptions = repairedCrystal.itemOptions;
            inventory.subQuantityItemsBag(player, materials.catalyst(), 1);
            CombineService combine = CombineService.gI();
            if (Util.isTrue(chance, 100)) {
                inventory.subQuantityItemsBag(player, materials.crystal(), count);
                for (Placement placement : placements) {
                    placement.apply(bag);
                }
                combine.sendEffectSuccessCombine(player);
            } else {
                combine.sendEffectFailCombine(player);
            }
            inventory.sendItemBags(player);
            Service.gI().sendMoney(player);
            combine.reOpenItemCombine(player);
        }
    }

    static List<Placement> planOutput(List<Item> bag, Materials materials, Item result) {
        List<Item> prospectiveBag = new ArrayList<>(bag);
        ItemService items = ItemService.gI();
        if (materials.crystal().quantity == materials.count()) {
            prospectiveBag.set(bag.indexOf(materials.crystal()), null);
        }
        if (materials.catalyst().quantity == 1) {
            prospectiveBag.set(bag.indexOf(materials.catalyst()), null);
        }
        for (int slot = 0; slot < bag.size(); slot++) {
            Item existing = bag.get(slot);
            if (existing != null && existing.isNotNullItem() && existing.template.id == result.template.id) {
                prospectiveBag.set(slot, items.copyItem(existing));
            }
        }
        if (!InventoryService.gI().addItemList(prospectiveBag, result)) {
            return null;
        }
        List<Placement> placements = new ArrayList<>();
        for (int slot = 0; slot < bag.size(); slot++) {
            Item updated = prospectiveBag.get(slot);
            Item existing = bag.get(slot);
            if (updated != null && updated != existing && updated.isNotNullItem()) {
                if (existing != null && existing.isNotNullItem() && existing.template.id == updated.template.id
                        && existing.quantity == updated.quantity
                        && InventoryService.checkListsEqual(existing.itemOptions, updated.itemOptions)) {
                    continue;
                }
                placements.add(new Placement(slot, updated));
            }
        }
        return placements;
    }

    record Materials(Item crystal, Item catalyst, int count) {
    }

    record Placement(int slot, Item item) {
        void apply(List<Item> bag) {
            Item existing = bag.get(slot);
            if (existing != null && existing.isNotNullItem() && existing.template.id == item.template.id) {
                existing.quantity = item.quantity;
                existing.itemOptions = item.itemOptions;
            } else {
                bag.set(slot, item);
            }
        }
    }
}
